@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.grape.play

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun QrCode(text: String, side: Dp) {
    val m = remember(text) { runCatching { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0)) }.getOrNull() }
    Box(Modifier.size(side).clip(RoundedCornerShape(8.dp)).background(Color(0xFFF1EBDD)).padding(12.dp)) {
        if (m != null) Canvas(Modifier.fillMaxSize()) {
            val n = m.width
            val cell = size.minDimension / n
            for (y in 0 until n) for (x in 0 until n) if (m.get(x, y)) drawRect(Color(0xFF0A0908), Offset(x * cell, y * cell), Size(cell + 0.6f, cell + 0.6f))
        }
    }
}

private fun openCopy(ctx: android.content.Context, code: String) {
    runCatching { (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("code", code)) }
}

private class Holder { var job: Job? = null; var ses: LoginSession? = null }

/** Đăng nhập Google Drive / OneDrive → chọn thư mục nhạc → thêm nguồn và quét. */
@Composable
fun CloudLoginPanel(type: String, onAdded: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val title = if (type == "gdrive") "Google Drive" else "OneDrive"
    val sid = remember(type) { "s" + java.util.UUID.randomUUID().toString().replace("-", "").take(8) }
    val h = remember(type) { Holder() }
    var phase by remember(type) { mutableStateOf("idle") }
    var msg by remember(type) { mutableStateOf("") }
    var session by remember(type) { mutableStateOf<LoginSession?>(null) }
    var tokens by remember(type) { mutableStateOf<Tokens?>(null) }
    var account by remember(type) { mutableStateOf("" to "") }
    var usedCustom by remember(type) { mutableStateOf(false) }
    var sharedAccess by remember(type) { mutableStateOf(false) }   // OneDrive: xin thêm quyền đọc thư mục được chia sẻ
    var sharedUsed by remember(type) { mutableStateOf(false) }
    DisposableEffect(type) { onDispose { h.job?.cancel(); h.ses?.cancel(); Cloud.forget(sid) } }

    /** Điện thoại / máy tính bảng: mở thẳng trang đăng nhập trong trình duyệt của máy này; OneDrive: tự sao chép mã để dán. */
    fun openHere(ses: LoginSession) {
        if (ses.code.isNotEmpty()) runCatching {
            (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("code", ses.code))
        }
        val u = ses.directUrl
        if (u.isNotEmpty()) runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { msg = "Không mở được trình duyệt: ${it.message}. Dùng mục “thiết bị khác” bên dưới." }
    }

    fun begin() {
        phase = "wait"; msg = ""; session = null
        h.job?.cancel(); h.ses?.cancel()
        h.job = scope.launch {
            try {
                usedCustom = type == "gdrive" && GoogleClient.hasCustom()
                sharedUsed = type == "onedrive" && sharedAccess
                val ses = CloudAuth.start(type, sharedUsed); h.ses = ses; session = ses
                if (!Device.tv) openHere(ses)
                val tk = ses.await()
                Cloud.prime(sid, tk.access, tk.expiresIn)
                val acc = withContext(Dispatchers.IO) { Cloud.profile(type, tk.access) }
                tokens = tk; account = acc; phase = "pick"
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { msg = e.message ?: e.javaClass.simpleName; phase = "error"
            } finally { h.ses?.cancel() }
        }
    }

    val compact = LocalCompact.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Các bước: 1 đăng nhập → 2 chọn thư mục → 3 quét thư viện
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StepChip("1 ĐĂNG NHẬP", phase != "pick")
            StepChip("2 CHỌN THƯ MỤC", phase == "pick")
            StepChip("3 QUÉT THƯ VIỆN", false)
        }
        when (phase) {
            "idle", "error" -> {
                T("Đăng nhập $title", if (compact) 24 else 30, serif = true, lines = 2)
                if (!Device.tv) T(if (type == "gdrive") "Dùng được cả Gmail cá nhân và Google Workspace. Bấm nút bên dưới: trình duyệt mở ra, chọn tài khoản và bấm Cho phép. Mật khẩu chỉ nhập trên trang của Google, app không thấy."
                  else "Dùng được cả OneDrive cá nhân và Microsoft 365. Bấm nút bên dưới: trình duyệt mở ra, dán mã (app đã sao chép sẵn) rồi đăng nhập và bấm Cho phép. Mật khẩu chỉ nhập trên trang của Microsoft.", 16, C.Muted, lines = 6)
                else T(if (type == "gdrive") "Dùng được cả tài khoản Gmail cá nhân và Google Workspace. Việc đăng nhập thực hiện trên điện thoại, mật khẩu không nhập trên TV."
                  else "Dùng được cả OneDrive cá nhân và OneDrive doanh nghiệp / trường học (Microsoft 365). Việc đăng nhập thực hiện trên điện thoại, mật khẩu không nhập trên TV.", 16, C.Muted, lines = 4)
                T("Có thể thêm nhiều tài khoản — mỗi lần đăng nhập là một nguồn riêng.", 15, C.Gold, lines = 2)
                if (!Cloud.configured(type)) T("⚠ Chưa cấu hình Client ID cho $title. Mở OAuthConfig.kt và làm theo README (mục “Đăng nhập đám mây”).", 16, C.Gold, lines = 3)
                if (msg.isNotEmpty()) T(msg, 16, C.Gold, lines = 4)
                if (type == "gdrive") GoogleClientBox()
                if (type == "onedrive") {
                    GhostButton((if (sharedAccess) "☑ " else "☐ ") + "Đọc cả thư mục được chia sẻ") { sharedAccess = !sharedAccess }
                    T("Bật nếu muốn dùng thư mục người khác chia sẻ cho bạn. Microsoft sẽ hỏi thêm quyền “đọc mọi tệp bạn truy cập được”; một số tài khoản cơ quan/trường học cần quản trị viên cho phép. Để tắt thì chỉ đọc OneDrive của chính bạn, như trước.", 14, C.Muted, lines = 5)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    PrimaryButton(if (phase == "error") "Thử lại" else if (!Device.tv) (if (type == "gdrive") "Đăng nhập Google" else "Đăng nhập Microsoft") else "Bắt đầu đăng nhập bằng điện thoại") { begin() }
                }
            }
            "wait" -> {
                T("Đăng nhập $title", if (compact) 24 else 30, serif = true, lines = 2)
                val s = session
                var other by remember(type) { mutableStateOf(false) }
                if (s == null) T("Đang chuẩn bị đăng nhập…", 20, C.Muted)
                else if (!Device.tv) {
                    // Điện thoại / máy tính bảng: đăng nhập ngay trong trình duyệt của máy, không cần QR
                    if (s.code.isNotEmpty()) {
                        T("Mã của bạn (đã sao chép — dán vào trang Microsoft):", 15, C.Muted, lines = 2)
                        androidx.compose.material3.Text(s.code, color = C.Gold, fontSize = 36.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 4.sp, maxLines = 1, softWrap = false)
                        GhostButton("Sao chép mã lại") { openCopy(ctx, s.code) }
                    } else T("Trong trình duyệt: chọn tài khoản Google rồi bấm Cho phép. Xong sẽ tự nhận, quay lại app này.", 16, C.Text, lines = 4)
                    PrimaryButton("Mở lại trang đăng nhập") { openHere(s) }
                    GhostButton(if (other) "▾ Đăng nhập bằng thiết bị khác (quét QR)" else "▸ Đăng nhập bằng thiết bị khác (quét QR)") { other = !other }
                    if (other) {
                        QrCode(s.url, 180.dp)
                        s.steps.forEach { T(it, 15, C.Muted, lines = 5) }
                        T(s.url, 14, C.Muted, lines = 2)
                    }
                } else {
                    @Composable fun Steps(m: Modifier) = Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.steps.forEach { T(it, 16, C.Text, lines = 5) }
                        if (s.code.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            T("Mã ghép nối", 14, C.Muted)
                            // Mã đăng nhập: chữ lớn, giãn chữ, không cắt (không dùng "…")
                            androidx.compose.material3.Text(s.code, color = C.Gold, fontSize = (if (compact) 34 else 44).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                letterSpacing = 4.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Clip)
                        }
                    }
                    if (compact) Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { QrCode(s.url, 200.dp); Steps(Modifier.fillMaxWidth()) }
                    else Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) { QrCode(s.url, 210.dp); Steps(Modifier.weight(1f)) }
                    T(s.url, 14, C.Muted, lines = 2)
                }
                if (msg.isNotEmpty()) T(msg, 15, C.Gold, lines = 3)
                NoteBox {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Dot(); T(if (Device.tv) "Đang chờ xác nhận trên điện thoại…" else "Đang chờ bạn đăng nhập xong…", 17, C.Text)
                    }
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Huỷ") { h.job?.cancel(); h.ses?.cancel(); phase = "idle" }
                    PrimaryButton("Tạo mã mới") { begin() }
                }
            }
            "pick" -> {
                val tk = tokens
                if (tk != null) {
                    val tmp = Source(sid, type, "", user = account.first, pass = tk.refresh)
                    val kind = if (account.second == "personal") "cá nhân" else "doanh nghiệp / khác"
                    T("✓ Đã đăng nhập: ${account.first}", 22, C.Gold, lines = 2)
                    T("Loại tài khoản: $kind", 15, C.Muted)
                    FolderPick(tmp, sharedOk = sharedUsed) { id, path, scan ->
                        // Cùng một tài khoản đăng nhập lại: cập nhật nguồn cũ thay vì tạo bản sao
                        val old = SourceStore.list.value.firstOrNull { it.type == type && it.user.equals(account.first, ignoreCase = true) }
                        val s = Source(old?.id ?: sid, type, "$title · ${account.first}", host = account.second, root = id, url = path, user = account.first, pass = tk.refresh, scan = scan)
                        if (old != null) { Cloud.forget(old.id); SourceStore.update(s) } else SourceStore.add(s)
                        if (type == "gdrive") GoogleClient.mark(s.id, usedCustom)
                        if (type == "onedrive") MsScope.mark(s.id, sharedUsed)
                        if (old != null) Cloud.prime(s.id, tk.access, tk.expiresIn)
                        Library.scanSourceAsync(ctx, s, resetLazy = s.lazyScan && old != null && (old.root != s.root || !old.lazyScan)); onAdded()
                    }
                }
            }
        }
    }
}

/** Mặc định: toàn bộ nhạc truy cập được. OneDrive "được chia sẻ" chỉ khi đã cấp quyền Files.Read.All. */
internal fun defaultRoots(s: Source, sharedOk: Boolean): List<Pair<String, String>> =
    if (s.type == "gdrive") listOf("root" to "Drive của tôi", DriveRules.SHARED_WITH_ME to "Được chia sẻ với tôi", DriveRules.SHARED_DRIVES to "Ổ đĩa dùng chung")
    else listOf("" to "OneDrive của tôi") + (if (sharedOk) listOf(DriveRules.SHARED_WITH_ME to "Được chia sẻ với tôi") else emptyList())

@Composable
internal fun FolderPick(s: Source, sharedOk: Boolean = true, onChoose: (ids: String, paths: String, scan: String) -> Unit) {
    var lazy by remember { mutableStateOf(s.lazyScan) }   // mặc định Quét đầy đủ; nguồn đã có thì giữ chế độ đang dùng
    // Chọn được NHIỀU thư mục (vd. thư mục nhạc trong Drive của tôi + thư mục được chia sẻ): danh sách đã chọn, mỗi mục (id, đường dẫn)
    var picked by remember { mutableStateOf(DriveRules.splitRoots(s.root).zip(s.url.split("\n")).filter { s.root.isNotEmpty() || s.url.isNotEmpty() }) }
    var stack by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var folders by remember { mutableStateOf<List<CloudItem>?>(null) }
    var err by remember { mutableStateOf("") }
    val rootId = if (s.type == "gdrive") "root" else ""
    val curId = stack.lastOrNull()?.first ?: rootId
    val path = if (stack.isEmpty()) "" else stack.joinToString("/") { it.second }
    LaunchedEffect(curId) {
        folders = null; err = ""
        try { folders = withContext(Dispatchers.IO) { Cloud.list(s, curId).filter { it.folder } } }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { err = e.message ?: e.javaClass.simpleName; folders = emptyList() }
    }
    ScanModePicker(lazy) { lazy = it }
    T("Chọn thư mục chứa nhạc", 20, C.Text)
    T("Vị trí: " + if (stack.isEmpty()) "Toàn bộ ${if (s.type == "gdrive") "Drive của tôi" else "OneDrive"}" else path, 16, C.Muted, lines = 2)
    val here = curId to path.ifEmpty { "/" }
    val isPicked = picked.any { it.first == curId }
    val virtualHere = curId == DriveRules.SHARED_WITH_ME || curId == DriveRules.SHARED_DRIVES   // mục ảo, không phải một thư mục thật để quét
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!virtualHere) GhostButton(if (isPicked) "✓ Đã chọn (bấm để bỏ)" else "＋ Chọn thư mục này") { picked = if (isPicked) picked.filter { it.first != curId } else picked + here }
        // Mặc định (chưa chọn gì, đang ở gốc): quét TẤT CẢ — Drive/OneDrive của tôi + được chia sẻ (+ ổ dùng chung của Google), người dùng không phải chọn thư mục
        val all = picked.isEmpty() && stack.isEmpty()
        PrimaryButton(if (lazy) (if (all) "✓ Thêm nguồn (quét lười)" else if (picked.isEmpty()) "✓ Dùng thư mục này (quét lười)" else "✓ Thêm nguồn (${picked.size} thư mục)") else if (all) "✓ Quét tất cả nhạc (mặc định)" else if (picked.isEmpty()) "✓ Dùng thư mục này & quét nhạc" else "✓ Quét nhạc (${picked.size} thư mục)") {
            val sel = if (all) defaultRoots(s, sharedOk) else if (picked.isEmpty()) listOf(here) else picked
            onChoose(DriveRules.joinRoots(sel.map { it.first }), sel.joinToString("\n") { it.second }, if (lazy) LazyCloud.MODE else "")
        }
        if (stack.isNotEmpty()) GhostButton("◂ Lên một cấp") { stack = stack.dropLast(1) }
    }
    if (picked.isNotEmpty()) T("Đã chọn: " + picked.joinToString(" · ") { it.second }, 15, C.Gold, lines = 3)
    if (!virtualHere && picked.isEmpty()) T("Mẹo: bấm “Chọn thư mục này” ở nhiều nơi (vd. Drive của tôi và Được chia sẻ với tôi) rồi bấm Quét nhạc để dùng cả hai.", 14, C.Muted, lines = 3)
    if (err.isNotEmpty()) T(err, 16, C.Gold, lines = 3)
    val list = folders
    if (list == null) T("Đang tải thư mục…", 18, C.Muted)
    else LazyColumn(Modifier.height(190.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Google Drive: ngoài "Drive của tôi", còn có thư mục người khác chia sẻ (không cần thêm shortcut vào Drive của tôi) và ổ đĩa dùng chung (Workspace)
        if (s.type == "onedrive" && stack.isEmpty()) {
            item(key = "v:shared") { Focusable({ stack = stack + (DriveRules.SHARED_WITH_ME to "Được chia sẻ với tôi") }, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { T("▸", 20, C.Gold); T("Được chia sẻ với tôi", 20, C.Text) } } }
        }
        if (s.type == "gdrive" && stack.isEmpty()) {
            item(key = "v:shared") { Focusable({ stack = stack + (DriveRules.SHARED_WITH_ME to "Được chia sẻ với tôi") }, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { T("▸", 20, C.Gold); T("Được chia sẻ với tôi", 20, C.Text) } } }
            item(key = "v:drives") { Focusable({ stack = stack + (DriveRules.SHARED_DRIVES to "Ổ đĩa dùng chung") }, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { T("▸", 20, C.Gold); T("Ổ đĩa dùng chung", 20, C.Text) } } }
        }
        items(list, key = { it.id }) { f ->
            Focusable({ stack = stack + (f.id to f.name) }, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { T("▸", 20, C.Gold); T(f.name, 20, C.Text) }
            }
        }
    }
}

/** Tuỳ chọn nâng cao: Client ID/Secret Google riêng (Google Cloud Console ▸ Credentials ▸ OAuth client ID, loại "Desktop app", bật Google Drive API). */
@Composable
private fun GoogleClientBox() {
    var open by remember { mutableStateOf(GoogleClient.hasCustom()) }
    var id by remember { mutableStateOf(GoogleClient.customId()) }
    var secret by remember { mutableStateOf(GoogleClient.customSecret()) }
    var saved by remember { mutableStateOf(GoogleClient.hasCustom()) }
    var note by remember { mutableStateOf("") }
    GhostButton(if (open) "▾ Nâng cao: Client ID riêng" else "▸ Nâng cao: Client ID riêng") { open = !open }
    if (open) NoteBox {
        T("Dùng khi app báo hết hạn mức 100 người dùng của Google. Tạo OAuth client loại “Desktop app” trong dự án Google Cloud của bạn (bật Google Drive API) rồi dán vào đây. Chỉ áp dụng cho các lần đăng nhập mới; nguồn Drive đã thêm vẫn dùng client cũ.", 15, C.Muted, lines = 6)
        Field("Client ID", id, { id = it; saved = false })
        Field("Client Secret", secret, { secret = it; saved = false }, password = true)
        if (note.isNotEmpty()) T(note, 15, C.Gold, lines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryButton(if (saved) "Đã lưu" else "Lưu") {
                note = when {
                    id.isBlank() && secret.isBlank() -> { GoogleClient.clear(); saved = false; "Đã xoá client riêng — dùng client có sẵn." }
                    id.isBlank() || secret.isBlank() -> "Cần nhập cả Client ID và Client Secret."
                    !id.trim().endsWith(".apps.googleusercontent.com") -> "Client ID phải có dạng …apps.googleusercontent.com."
                    GoogleClient.save(id, secret) -> { saved = true; "Đã lưu. Bấm đăng nhập để dùng client này." }
                    else -> "Không lưu được (không mã hoá được Client Secret trên máy này)."
                }
            }
            if (GoogleClient.hasCustom()) GhostButton("Xoá client riêng") { GoogleClient.clear(); id = ""; secret = ""; saved = false; note = "Đã xoá client riêng — dùng client có sẵn." }
        }
    }
}


/** Chế độ quét thư viện của nguồn đám mây. Mặc định "Quét đầy đủ" (cách quét hiện tại); "Quét lười" chỉ khi người dùng chủ động chọn. */
@Composable
internal fun ScanModePicker(lazy: Boolean, onChange: (Boolean) -> Unit) {
    @Composable fun opt(sel: Boolean, title: String, desc: String, on: () -> Unit) {
        val sh = RoundedCornerShape(14.dp)
        Focusable(on, Modifier.fillMaxWidth().border(1.dp, if (sel) C.Gold else C.Line, sh), sh, selected = sel) {
            Column(Modifier.padding(14.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                T((if (sel) "◉ " else "○ ") + title, 17, if (sel) C.Gold else C.Text, bold = true, lines = 2)
                T(desc, 14, C.Muted, lines = 5)
            }
        }
    }
    T("Chế độ quét thư viện", 20, C.Text)
    opt(!lazy, "Quét đầy đủ (mặc định)", "Quét thư viện theo cơ chế thông thường, thu thập danh sách bài hát và thông tin thư viện.") { onChange(false) }
    opt(lazy, "Quét lười (nâng cao)", "Chỉ tải cây thư mục ban đầu. Nội dung và danh sách bài hát được truy vấn khi bạn mở từng thư mục. Thêm nguồn nhanh hơn, ít yêu cầu tới Drive hơn, phù hợp Drive có hàng nghìn file. Album / Nghệ sĩ / Thể loại chỉ gồm các thư mục đã mở.") { onChange(true) }
}
