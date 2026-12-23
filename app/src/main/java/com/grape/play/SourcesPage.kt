@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.grape.play

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Found(val type: String, val label: String, val host: String = "", val name: String = "", val url: String = "")
private fun typeLabel(t: String) = when (t) { "smb" -> "SMB"; "ftp" -> "FTP/FTPS"; "gdrive" -> "Google Drive"; "gdlink" -> "Drive (link công khai)"; "onedrive" -> "OneDrive"; else -> "UPnP/DLNA" }

private class SrcType(val id: String, val icon: ImageVector, val title: String, val subtitle: String)

private fun srcTypes() = listOf(
    SrcType("local", Icons.Outlined.Usb, if (Device.tv) "Bộ nhớ TV & USB" else "Bộ nhớ máy & USB", "Tự động thêm"),
    SrcType("smb", Icons.Outlined.Dns, "NAS · SMB", "Synology, QNAP, thư mục chia sẻ Windows"),
    SrcType("ftp", Icons.Outlined.Dns, "NAS · FTP / FTPS", "Synology, QNAP và NAS có bật dịch vụ FTP (không phải SFTP)"),
    SrcType("dlna", Icons.Outlined.SettingsInputAntenna, "Máy chủ UPnP / DLNA", "Minimserver, Plex, Jellyfin…"),
    SrcType("gdrive", Icons.Outlined.CloudQueue, "Google Drive", "Cá nhân hoặc Workspace"),
    SrcType("gdlink", Icons.Outlined.Language, "Link Google Drive công khai", "Dán link thư mục chia sẻ, không cần đăng nhập"),
    SrcType("onedrive", Icons.Outlined.Cloud, "OneDrive", "Cá nhân hoặc Microsoft 365"),
)

@Composable
internal fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, password: Boolean = false) {
    var f by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T(label, 14, C.Muted)
        Box(Modifier.fillMaxWidth().border(if (f) 2.dp else 1.dp, if (f) C.Gold else C.Dim, RoundedCornerShape(10.dp)).background(C.Inset, RoundedCornerShape(10.dp)).padding(horizontal = 16.dp, vertical = 12.dp)) {
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = TextStyle(color = C.Text, fontSize = 19.sp), cursorBrush = SolidColor(C.Gold),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier.fillMaxWidth().onFocusChanged { f = it.isFocused },
            )
        }
    }
}

/** Trang "Thêm nguồn nhạc": trái = các loại nguồn (thẻ), phải = bảng chi tiết của loại đang chọn. */
@Composable
fun SourcesPage(onNav: (Screen) -> Unit) {
    val compact = LocalCompact.current
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val sources by SourceStore.list.collectAsState()
    val all by Library.tracks.collectAsState()
    val status by Library.status.collectAsState()
    var type by remember { mutableStateOf("smb") }
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var share by remember { mutableStateOf("") }
    var root by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var ftpPort by remember { mutableStateOf("21") }
    var ftps by remember { mutableStateOf(false) }
    var passive by remember { mutableStateOf(true) }
    var found by remember { mutableStateOf<List<Found>>(emptyList()) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!compact) runCatching { first.requestFocus() } }
    BackHandler { onNav(Screen.LIB) }

    fun discover() {
        if (busy) return
        scope.launch {
            busy = true; msg = "Đang tìm thiết bị trên mạng…"
            val smb = async { runCatching { Remote.discoverSmb() }.getOrDefault(emptyList()) }
            val dl = async { runCatching { Upnp.discover(ctx) }.getOrDefault(emptyList()) }
            found = smb.await().map { Found("smb", "SMB · $it", host = it, name = it) } + dl.await().map { Found("dlna", "DLNA · ${it.name}", name = it.name, url = it.ctrl) }
            msg = if (found.isEmpty()) "Không tìm thấy thiết bị nào." else "Tìm thấy ${found.size} thiết bị — chọn một thiết bị để điền sẵn."
            busy = false
        }
    }

    fun newSource(): Source {
        val id = "s" + java.util.UUID.randomUUID().toString().replace("-", "").take(8)
        if (type == "ftp") {
            val p = ftpPort.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: 21
            return Source(id, "ftp", name.ifBlank { host.trim() }.ifBlank { "FTP" }, host.trim().let { if (p == 21) it else "$it:$p" },
                share = if (ftps) "ftps" else "ftp", root = root.trim().ifEmpty { "/" }, url = if (passive) "" else "active", user = user.trim(), pass = pass)
        }
        return Source(id, type, name.ifBlank { when (type) { "smb" -> host; else -> url }.ifBlank { typeLabel(type) } },
            host.trim(), share.trim().trim('/'), root.trim(), url.trim(), user.trim(), pass)
    }

    fun connect(save: Boolean = true) {
        if (busy) return
        scope.launch {
            busy = true; msg = "Đang kết nối…"
            val s = newSource()
            val err = withContext(Dispatchers.IO) { runCatching { Remote.test(s) }.exceptionOrNull() }
            if (err != null) { msg = "Không kết nối được: ${err.message ?: err.javaClass.simpleName}"; busy = false }
            else if (!save) { msg = "Kết nối thành công — bấm “Kết nối & quét nhạc” để lưu nguồn."; busy = false }
            else { SourceStore.add(s); Library.scanSourceAsync(ctx, s); busy = false; onNav(Screen.LIB) }
        }
    }

    @Composable
    fun TypeList(m: Modifier) = Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        srcTypes().forEachIndexed { i, o ->
            val added = o.id == "local" || sources.any { it.type == o.id }
            OptionCard(o.icon, o.title, o.subtitle, type == o.id, tag = if (type == o.id) "ĐANG CHỌN" else if (added) "ĐÃ THÊM" else "",
                requester = if (i == 0) first else null) { type = o.id; msg = "" }
        }
        if (status.isNotEmpty()) T(status, 14, C.Muted, Modifier.padding(top = 4.dp), lines = 2)
    }

    @Composable
    fun Detail(m: Modifier) = DetailPanel(m, scroll = !compact) {
        var picking by remember { mutableStateOf<Source?>(null) }
        var confirmFull by remember { mutableStateOf<String?>(null) }
        var confirmOffLazy by remember { mutableStateOf<String?>(null) }   // nguồn đám mây đang chờ xác nhận tắt Quét lười (sẽ quét đầy đủ)
        val meta = srcTypes().first { it.id == type }
        val mine = if (type == "local") emptyList() else sources.filter { it.type == type }
        if (!Cloud.isCloud(type)) {
            T(if (type == "local") meta.title else "Kết nối ${meta.title}", if (compact) 24 else 30, serif = true, lines = 2)
        }
        if (type == "local" && SourceStore.unsupportedCount > 0)
            T("Bản Music Edition không còn hỗ trợ WebDAV: ${SourceStore.unsupportedCount} nguồn WebDAV cũ được ẩn (thông tin vẫn được giữ, không bị xoá).", 14, C.Gold, lines = 3)
        // Nguồn đã thêm thuộc loại này: quét lại / xoá
        if (mine.isNotEmpty()) {
            SectionLabel("ĐÃ THÊM")
            mine.forEach { s ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { T(s.name, 19, lines = 1); T("${typeLabel(s.type)}${if (s.lazyScan) " · Quét lười" else ""} · ${all.count { it.src == s.id }} bài${if (s.lazyScan) " đã tải" else ""}" + (if (s.type != "local") SourceState.map.collectAsState().value[s.id].let { st -> " · " + ScanState.label(st ?: ScanState.State.IDLE, all.count { it.src == s.id }) } else "") + (if (s.id in SourceStore.undecryptable.collectAsState().value) " · ⚠ cần nhập lại mật khẩu (khoá bảo mật đã mất)" else ""), 14, C.Muted, lines = 2) }
                    if (Cloud.isCloud(s.type)) Focusable({ picking = if (picking?.id == s.id) null else s }) { T(if (picking?.id == s.id) "Đóng" else "Sửa", 16, C.Gold, Modifier.padding(12.dp, 8.dp)) }
                    Focusable({ Library.scanSourceAsync(ctx, s) }) { T("Quét lại", 16, C.Gold, Modifier.padding(12.dp, 8.dp)) }
                    if (s.type == "ftp") Focusable({ confirmFull = if (confirmFull == s.id) null else s.id }) { T(if (confirmFull == s.id) "Đóng" else "Làm mới toàn bộ", 16, C.Gold, Modifier.padding(12.dp, 8.dp)) }
                    Focusable({ Library.removeSource(ctx, s.id) }) { T("Xoá", 16, C.Text, Modifier.padding(12.dp, 8.dp)) }
                }
                if (s.lazyScan) {
                    Library.folderBusy.collectAsState().value   // vẽ lại khi việc liệt kê xong
                    LazyCloud.hint(true, all.count { it.src == s.id }, Library.folderStore(ctx).get(s.id)[""]?.dirs ?: 0, Lang.en.value)
                        ?.let { T(it, 15, C.Gold, Modifier.padding(horizontal = 12.dp), lines = 3) }
                }
                // Đổi chế độ quét NGAY khi đang đăng nhập: chỉ ghi lại chế độ, giữ token / thư mục gốc / cache — không phải đăng xuất hay đăng nhập lại
                if (Cloud.isCloud(s.type)) Focusable({
                    if (s.lazyScan) confirmOffLazy = if (confirmOffLazy == s.id) null else s.id
                    else { val u = LazyCloud.withMode(s, true); SourceStore.update(u); confirmOffLazy = null; Library.scanSourceAsync(ctx, u) }
                }) { T(if (s.lazyScan) "☑ Quét lười đang bật (bấm để tắt)" else "☐ Quét lười đang tắt (bấm để bật)", 15, C.Gold, Modifier.padding(12.dp, 6.dp), lines = 2) }
            }
            // FTP/FTPS: "Quét lại" chỉ liệt kê thư mục gốc. Duyệt cả cây NAS chỉ khi người dùng xác nhận ở đây (không bao giờ tự chạy).
            mine.firstOrNull { it.id == confirmFull && it.type == "ftp" }?.let { f ->
                NoteBox {
                    T("Làm mới toàn bộ “${f.name}”?", 18, C.Text, bold = true, lines = 2)
                    T("Sẽ duyệt MỌI thư mục trên NAS để lấy lại toàn bộ danh sách và đọc thẻ nhạc của mọi file. Với thư viện lớn việc này có thể mất rất lâu và gây tải cho NAS. Thường chỉ cần mở thư mục cần nghe, hoặc bấm “↻ Làm mới” trong thư mục đó.", 14, C.Muted, lines = 6)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Focusable({ confirmFull = null; Library.scanSourceAsync(ctx, f, fullFtp = true) }) { T("Làm mới toàn bộ", 16, C.Gold, Modifier.padding(12.dp, 8.dp)) }
                        Focusable({ confirmFull = null }) { T("Huỷ", 16, C.Text, Modifier.padding(12.dp, 8.dp)) }
                    }
                }
            }
            mine.firstOrNull { it.id == confirmOffLazy && it.lazyScan }?.let { c ->
                NoteBox {
                    T("Tắt Quét lười của “${c.name}”?", 18, C.Text, bold = true, lines = 2)
                    T("Sẽ quay lại Quét đầy đủ: duyệt toàn bộ thư mục (kể cả “Được chia sẻ với tôi”) để lấy lại danh sách. Drive lớn có thể mất nhiều thời gian. Đăng nhập, thư mục đã chọn và dữ liệu đã tải được giữ nguyên.", 14, C.Muted, lines = 6)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Focusable({ confirmOffLazy = null; val u = LazyCloud.withMode(c, false); SourceStore.update(u); Library.scanSourceAsync(ctx, u) }) { T("Tắt và quét đầy đủ", 16, C.Gold, Modifier.padding(12.dp, 8.dp)) }
                        Focusable({ confirmOffLazy = null }) { T("Huỷ", 16, C.Text, Modifier.padding(12.dp, 8.dp)) }
                    }
                }
            }
            // Đổi thư mục của nguồn đám mây đã đăng nhập: dùng token đã có, không phải đăng nhập lại hay xoá nguồn
            picking?.takeIf { p -> mine.any { it.id == p.id } }?.let { p ->
                NoteBox {
                    T("Đổi thư mục của “${p.name}”", 18, C.Text, bold = true, lines = 2)
                    FolderPick(p, sharedOk = MsScope.shared(p.id)) { id, path, scan ->
                        // Đổi chế độ / thư mục: giữ nguyên token và cache. Chuyển sang Quét lười không khởi động quét toàn bộ; đổi thư mục gốc của nguồn lười thì làm lại cache lười.
                        val u = p.copy(root = id, url = path, scan = scan)
                        SourceStore.update(u); Library.scanSourceAsync(ctx, u, resetLazy = u.lazyScan && p.lazyScan && p.root != u.root); picking = null
                    }
                }
            }
            if (type == "smb") {
                // Tuỳ chọn quét NAS: mặc định giữ như cũ (1 thư mục/lần, sâu 12). Chưa đo trên NAS thật nên không tự tăng; tăng có thể nhanh hơn trên NAS khoẻ, hoặc làm NAS yếu bị nghẽn.
                var par by remember { mutableStateOf(ScanConfig.parallel()) }
                var dep by remember { mutableStateOf(ScanConfig.depth()) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Focusable({ par = if (par >= ScanFilter.MAX_PARALLEL) 1 else par + 1; ScanConfig.setParallel(par) }) { T("Liệt kê song song: $par thư mục", 15, C.Gold, Modifier.padding(12.dp, 8.dp)) }
                    Focusable({ dep = if (dep >= 20) 6 else dep + 2; ScanConfig.setDepth(dep) }) { T("Độ sâu tối đa: $dep", 15, C.Gold, Modifier.padding(12.dp, 8.dp)) }
                }
                T("Mặc định 1 thư mục và độ sâu 12. Tăng số thư mục chỉ nên thử khi NAS khoẻ; áp dụng từ lần quét sau.", 13, C.Muted, lines = 2)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
        }
        when {
            type == "local" -> {
                T(if (Device.tv) "Nhạc trong bộ nhớ TV và USB được quét tự động mỗi khi mở app. Cắm USB vào là phát được ngay." else "Nhạc trong bộ nhớ máy và USB được quét tự động mỗi khi mở app.", 17, C.Muted, lines = 4)
                NoteBox { T("${all.count { it.src == "local" }} bài trong thư viện", 18, C.Text, bold = true) }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) { GhostButton("Quét lại") { Library.rescanAllAsync(ctx) } }
            }
            Cloud.isCloud(type) -> CloudLoginPanel(type) { onNav(Screen.LIB) }
            Cloud.isLink(type) -> {
                // Dán link thư mục Google Drive công khai: không đăng nhập, không lưu mật khẩu/token
                val ids = DriveLink.folderIds(url)
                T("Dán link thư mục Google Drive đã được chia sẻ công khai (“Bất kỳ ai có đường liên kết”). Có thể dán nhiều link, cách nhau bằng dấu cách hoặc xuống dòng. Không cần đăng nhập.", 16, C.Muted, lines = 5)
                Field("Link thư mục Drive", url, { url = it; msg = "" })
                PhoneTextInput("Dán link thư mục Google Drive", "Dán link thư mục Drive đã chia sẻ công khai (có thể nhiều link, cách nhau bằng dấu cách hoặc xuống dòng).") { t -> url = (url.trim() + "\n" + t).trim(); msg = "" }
                Field("Tên hiển thị (tuỳ chọn)", name, { name = it })
                T(if (ids.isEmpty()) "Chưa nhận được link thư mục nào." else "Nhận được ${ids.size} thư mục.", 14, C.Muted)
                T("Lưu ý: app đọc danh sách file qua trang xem công khai của Google và tải file qua đường tải công khai; Google có thể giới hạn số lượt tải của file công khai. Thư mục chỉ-xem do người khác chia sẻ có thể bị chủ sở hữu thu hồi bất cứ lúc nào.", 13, C.Muted, lines = 5)
                if (msg.isNotEmpty()) T(msg, 16, C.Gold, lines = 4)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Huỷ") { onNav(Screen.LIB) }
                    PrimaryButton(if (busy) "Đang kiểm tra…" else "Kiểm tra & quét nhạc") {
                        if (busy) return@PrimaryButton
                        if (ids.isEmpty()) { msg = if (DriveLink.hasFileLink(url)) "Đây là link của một FILE. Hãy dán link của THƯ MỤC chứa nhạc." else "Không thấy link thư mục Google Drive. Link có dạng drive.google.com/drive/folders/…"; return@PrimaryButton }
                        scope.launch {
                            busy = true; msg = "Đang kiểm tra link…"
                            val s = Source("s" + java.util.UUID.randomUUID().toString().replace("-", "").take(8), "gdlink", name.ifBlank { "Drive công khai" }.trim(), root = DriveRules.joinRoots(ids), url = ids.joinToString("\n") { DriveLink.url(it) })
                            val err = withContext(Dispatchers.IO) { runCatching { ids.forEach { PublicDrive.list(it) } }.exceptionOrNull() }
                            if (err != null) { msg = "Không đọc được: ${err.message ?: err.javaClass.simpleName}"; busy = false }
                            else { SourceStore.add(s); Library.scanSourceAsync(ctx, s); busy = false; onNav(Screen.LIB) }
                        }
                    }
                }
            }
            else -> {
                if (type != "ftp") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GhostButton(if (busy) "Đang tìm…" else "Tìm thiết bị trên mạng", color = C.Gold) { discover() }
                    }
                    found.filter { it.type == type }.forEach { f ->
                        Focusable({ type = f.type; name = f.name; host = f.host; url = f.url; msg = "" }, Modifier.fillMaxWidth()) { T(f.label, 18, C.Text, Modifier.padding(16.dp, 10.dp)) }
                    }
                }
                Field("Tên hiển thị", name, { name = it })
                when (type) {
                    "smb" -> {
                        Field("Địa chỉ máy chủ (IP hoặc tên)", host, { host = it })
                        FieldPair({ m2 -> Field("Thư mục chia sẻ (share)", share, { share = it }, m2) }, { m2 -> Field("Thư mục con (tuỳ chọn)", root, { root = it }, m2) })
                        FieldPair({ m2 -> Field("Tài khoản (trống = khách)", user, { user = it }, m2) }, { m2 -> Field("Mật khẩu", pass, { pass = it }, m2, password = true) })
                    }
                    "ftp" -> {
                        FieldPair({ m2 -> Field("Địa chỉ máy chủ (IP hoặc tên)", host, { host = it }, m2) }, { m2 -> Field("Cổng (mặc định 21)", ftpPort, { ftpPort = it.filter { c -> c.isDigit() }.take(5) }, m2) })
                        FieldPair({ m2 -> Field("Tài khoản (trống = ẩn danh)", user, { user = it }, m2) }, { m2 -> Field("Mật khẩu", pass, { pass = it }, m2, password = true) })
                        Field("Thư mục gốc (mặc định /)", root, { root = it })
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Focusable({ ftps = !ftps }) { T(if (ftps) "Chế độ: FTPS (TLS tường minh)" else "Chế độ: FTP thường (không mã hoá)", 15, C.Gold, Modifier.padding(12.dp, 8.dp)) }
                            Focusable({ passive = !passive }) { T(if (passive) "Passive: bật" else "Passive: tắt (active)", 15, C.Gold, Modifier.padding(12.dp, 8.dp)) }
                        }
                        T(if (ftps) "FTPS xác minh chứng chỉ của NAS theo kho chứng chỉ của hệ thống; NAS dùng chứng chỉ tự ký sẽ bị từ chối, và app không tự chuyển về FTP thường. FTPS CHƯA được kiểm thử với NAS thật." else "FTP thường gửi mật khẩu và nhạc không mã hoá trong mạng nội bộ; chỉ nên dùng ở mạng tin cậy.", 13, C.Muted, lines = 4)
                    }
                    else -> T(if (url.isEmpty()) "Bấm “Tìm thiết bị trên mạng” rồi chọn một máy chủ DLNA." else "Máy chủ: $url", 16, C.Muted, lines = 2)
                }
                if (msg.isNotEmpty()) T(msg, 16, C.Gold, lines = 3)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Huỷ") { onNav(Screen.LIB) }
                    if (type == "ftp") GhostButton("Kiểm tra kết nối", color = C.Gold) { connect(save = false) }
                    PrimaryButton(if (busy) "Đang xử lý…" else "Kết nối & quét nhạc") { connect() }
                }
            }
        }
    }

    if (compact) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Thêm nguồn nhạc", "Chọn nơi chứa nhạc của bạn")
        TypeList(Modifier.fillMaxWidth())
        Detail(Modifier.fillMaxWidth())
    } else Row(Modifier.fillMaxSize().pageBg()) {
        Rail(Screen.SOURCES, onNav)
        Row(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 36.dp, vertical = 28.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(0.9f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PageHeader("Thêm nguồn nhạc", "Chọn nơi chứa nhạc của bạn")
                TypeList(Modifier.fillMaxWidth())
                ScrollTail()
            }
            Detail(Modifier.weight(1.1f).fillMaxHeight())
        }
    }
}
