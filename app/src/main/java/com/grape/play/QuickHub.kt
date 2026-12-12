package com.grape.play

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.view.WindowManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import android.os.Looper
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLDecoder

private fun s(vi: String, en: String) = if (Lang.en.value) en else vi
private val quickTyping = mutableStateOf(false)   // TV: hiện ô gõ chữ ở cuối hộp thoại (mặc định ẩn)

/** Hộp thoại "Tìm nhanh" + "Playlist đã lưu" (cục bộ, không dùng mạng). */
@Composable
fun QuickHubDialog(onClose: () -> Unit, onPlayed: () -> Unit) {
    val rawTracks by Library.tracks.collectAsState()
    val hidden by SourceVisibility.hidden
    val lib = remember(rawTracks, hidden) { if (hidden.isEmpty()) rawTracks else rawTracks.filter { it.src !in hidden } }
    var page by remember { mutableStateOf(Overlay.quickStart) }
    fun close() { Overlay.quickStart = "quick"; onClose() }
    fun play(l: List<Track>) { if (l.isNotEmpty()) { Playback.play(l, 0, false); onPlayed(); close() } }
    fun playAt(l: List<Track>, i: Int) { if (l.isNotEmpty()) { Playback.play(l, i.coerceIn(0, l.lastIndex), false); onPlayed(); close() } }
    when (page) {
        "plist" -> DialogFrame(s("Playlist đã lưu", "Saved playlists"), s("Tìm nhanh", "Quick search"), { page = "quick" }, ::close) { SavedListsPage(lib, ::play) }
        else -> DialogFrame(s("Tìm nhanh", "Quick search"), null, { page = "quick" }, ::close) {
            QuickPage(rawTracks, ::playAt)
            Btn(s("📂 Playlist đã lưu (${UserPlaylists.list.size})", "📂 Saved playlists (${UserPlaylists.list.size})")) { page = "plist" }
        }
    }
}

/**
 * Ô nhập chung. Điện thoại/máy tính bảng: có ô gõ chữ. TV: KHÔNG có ô gõ (gõ trên TV không khả thi) — chỉ có 🎤 nói và 📱 nhập bằng điện thoại.
 * [onSubmit] được gọi khi người dùng bấm Tìm (nếu [showSubmit]) hoặc khi giọng nói / điện thoại gửi chữ tới.
 */
@Composable
private fun QuickInput(q: String, onQ: (String) -> Unit, hint: String, showSubmit: Boolean, onSubmit: (String) -> Unit) {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }
    var url by remember { mutableStateOf<String?>(null) }
    val listening by Voice.listening
    val partial by Voice.partial
    fun got(t: String) { onQ(t); onSubmit(t) }
    fun listen() {
        if (Voice.listening.value) { Voice.stop(); return }
        if (!Voice.available(ctx)) { msg = "Thiết bị này chưa có dịch vụ nhận giọng nói (cần app Google / Google Assistant). Dùng nút 📱 để nói bằng điện thoại."; return }
        msg = "🎙 Đang nghe… hãy nói"
        Voice.start(ctx, { t -> ui.post { msg = ""; got(t) } }, { e -> ui.post { msg = e } })
    }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else msg = "Bạn chưa cho phép micro. Vào Cài đặt hệ thống → Ứng dụng → GRAPE2Play → Quyền để bật, hoặc dùng điện thoại để nhập."
    }
    fun startMic() { if (Voice.hasPermission(ctx)) listen() else micPerm.launch(android.Manifest.permission.RECORD_AUDIO) }
    DisposableEffect(Unit) { onDispose { Voice.stop() } }
    val link = remember { PhoneTextLink("Tìm nhanh", "Tên bài, ca sĩ, album hoặc thư mục", onText = { s -> ui.post { got(s) } }) }
    DisposableEffect(Unit) { onDispose { link.stop() } }
    if (!Device.tv) OutlinedTextField(q, onQ, singleLine = true, textStyle = TextStyle(color = C.Text, fontSize = 18.sp), modifier = Modifier.fillMaxWidth(), placeholder = { T(hint, 16, C.Muted) })
    else if (q.isNotBlank()) T("“$q”", 18, C.Gold, lines = 3)
    val typing by quickTyping
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!Device.tv && showSubmit) Focusable({ onSubmit(q) }) { T("Tìm", 17, C.Gold, Modifier.padding(18.dp, 9.dp), bold = true) }
        Focusable({ startMic() }) { T(if (listening) "■ Dừng nghe" else "🎤 Nói", 17, C.Gold, Modifier.padding(18.dp, 9.dp)) }
        if (Device.tv) Focusable({ if (link.start()) url = link.url else msg = "Không lấy được địa chỉ mạng." }) { T("📱 Nhập bằng điện thoại", 17, C.Gold, Modifier.padding(18.dp, 9.dp)) }
        if (Device.tv) Focusable({ quickTyping.value = !typing }, selected = typing) { T(if (typing) "⌨ Ẩn ô gõ" else "⌨ Hiện ô gõ", 17, C.Gold, Modifier.padding(18.dp, 9.dp)) }
    }
    val u = url
    if (u != null) Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        QrCode(u, 140.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            T("Quét mã bằng điện thoại, gõ hoặc nói rồi bấm Gửi — kết quả hiện ở đây.", 14, lines = 3)
            T(u, 12, C.Muted, lines = 2)
        }
    }
    if (listening && partial.isNotEmpty()) T("“$partial”", 17, lines = 3)
    if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 4)
}

/** TV: ô gõ chữ đặt ở cuối hộp thoại, chỉ hiện khi bật bằng nút ⌨ để không vướng khi di chuyển bằng điều khiển. */
@Composable
private fun QuickTyping(q: String, onQ: (String) -> Unit, hint: String, showSubmit: Boolean, onSubmit: (String) -> Unit) {
    val typing by quickTyping
    if (!Device.tv || !typing) return
    OutlinedTextField(q, onQ, singleLine = true, textStyle = TextStyle(color = C.Text, fontSize = 18.sp), modifier = Modifier.fillMaxWidth(), placeholder = { T(hint, 16, C.Muted) })
    if (showSubmit) Focusable({ onSubmit(q) }) { T("Tìm", 17, C.Gold, Modifier.padding(18.dp, 9.dp), bold = true) }
}

/** Tìm nhanh bài hát và thư mục trong MỌI nguồn đã quét (bộ nhớ, USB, NAS/DLNA, đám mây). Chạy cục bộ, kết quả hiện ngay khi gõ/nói; không cần khóa AI. */
@Composable
private fun QuickPage(all: List<Track>, playAt: (List<Track>, Int) -> Unit) {
    var q by remember { mutableStateOf("") }
    val snap by produceState<LibIndex.Snap?>(null, all) {
        value = try { LibIndex.get(all) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
    }
    var hits by remember { mutableStateOf<LibIndex.Hits?>(null) }
    LaunchedEffect(q, snap) {
        val s = snap
        if (s == null || q.isBlank()) { hits = null; return@LaunchedEffect }
        delay(150)
        hits = try { libHeavy { LibIndex.search(s, q) } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
    }
    val s = snap
    T(if (s == null) "Đang lập chỉ mục thư viện…" else "Đã lập chỉ mục ${s.entries.size} bài · ${s.folders.size} thư mục · " + s.srcCounts.take(4).joinToString(" · ") { "${it.first} ${it.second}" }, 13, C.Muted, lines = 2)
    QuickInput(q, { q = it }, "Tên bài, ca sĩ, album hoặc thư mục…", showSubmit = false) { }
    val h = hits
    if (q.isBlank()) T(if (Device.tv) "Bấm 🎤 Nói hoặc 📱 để nhập tên bài, ca sĩ, album hay thư mục cần tìm." else "Gõ tên bài, ca sĩ, album hoặc thư mục — kết quả hiện ngay.", 14, C.Muted, lines = 2)
    else if (h != null) {
        if (h.folders.isEmpty() && h.tracks.isEmpty()) T("Không thấy — thử bớt chữ.", 15, C.Gold)
        if (h.folders.isNotEmpty()) {
            T("Thư mục (${h.totalFolders})", 15, C.Gold, bold = true)
            h.folders.take(8).forEach { f ->
                Focusable({ playAt(f.tracks.sortedWith(compareBy({ it.dir }, { it.no })), 0) }, Modifier.fillMaxWidth(), RoundedCornerShape(8.dp)) { foc ->
                    Column(Modifier.padding(12.dp, 6.dp)) {
                        TM("📁 " + f.name, 16, C.Text, Modifier.fillMaxWidth(), run = foc)
                        T("${f.tracks.size} bài · ${f.src}" + if (f.where.isNotBlank()) " · " + f.where else "", 12, C.Muted)
                    }
                }
            }
            if (h.totalFolders > 8) T("… và ${h.totalFolders - 8} thư mục nữa — gõ thêm chữ để thu hẹp", 12, C.Muted)
        }
        if (h.tracks.isNotEmpty()) {
            T("Bài hát (${h.totalTracks}) — bấm để phát, tiếp tục các bài khớp", 15, C.Gold, bold = true)
            h.tracks.take(20).forEachIndexed { i, t ->
                Focusable({ playAt(h.tracks, i) }, Modifier.fillMaxWidth(), RoundedCornerShape(8.dp)) { foc ->
                    Column(Modifier.padding(12.dp, 6.dp)) {
                        TM("♪ " + t.title, 16, C.Text, Modifier.fillMaxWidth(), run = foc)
                        TM(listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" · ") + " · " + t.sourceName, 12, C.Muted, Modifier.fillMaxWidth(), run = foc)
                    }
                }
            }
            if (h.totalTracks > 20) T("… và ${h.totalTracks - 20} bài nữa", 12, C.Muted)
            Btn("▶ Phát tất cả bài khớp (${h.tracks.size})") { playAt(h.tracks, 0) }
        }
    }
    QuickTyping(q, { q = it }, "Tên bài, ca sĩ, album hoặc thư mục…", false) { }
}

private fun fmtTotal(l: List<Track>): String { val m = l.sumOf { it.durationMs } / 60000; return if (m >= 60) "${m / 60}g ${m % 60}p" else "${m}p" }

@Composable
private fun SavedListsPage(lib: List<Track>, play: (List<Track>) -> Unit) {
    val items = UserPlaylists.list
    if (items.isEmpty()) T("Chưa có playlist nào. Tạo playlist trong mục Quản lý.", 15, C.Muted, lines = 3)
    items.toList().forEach { p ->
        val tr = UserPlaylists.tracks(p, lib)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Focusable({ play(tr) }, Modifier.weight(1f), RoundedCornerShape(10.dp)) {
                Column(Modifier.padding(14.dp, 8.dp)) {
                    T("▶ ${p.name}", 17, C.Gold, bold = true)
                    T("${tr.size} bài · ${fmtTotal(tr)}", 13, C.Muted)
                }
            }
            Focusable({ UserPlaylists.remove(p) }) { T("✕ Xóa", 14, C.Muted, Modifier.padding(12.dp, 8.dp)) }
        }
    }
}
