package com.grape.play

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Lời bài hát chia trang: TV (cửa sổ rộng) hiện hai cột chữ lớn, điện thoại một cột. Dùng cho hộp "Thông tin". */
@Composable
fun LyricsPaged(text: String, resetKey: Any) {
    val tv = Device.tv
    val lines = remember(text) { text.lines() }
    val perCol = if (tv) 10 else 12
    val per = if (tv) perCol * 2 else perCol
    var pageNo by remember(resetKey, text) { mutableStateOf(0) }
    val pages = ((lines.size + per - 1) / per).coerceAtLeast(1)
    val pg = pageNo.coerceIn(0, pages - 1)
    val chunk = lines.drop(pg * per).take(per)
    val fs = if (tv) 22 else 17
    if (tv) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        for (c in 0 until 2) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            chunk.drop(c * perCol).take(perCol).forEach { T(it.ifBlank { " " }, fs, lines = 2) }
        }
    } else chunk.forEach { T(it.ifBlank { " " }, fs, lines = 2) }
    if (pages > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Focusable({ pageNo = (pg - 1).coerceAtLeast(0) }) { T("▲ Trước", 14, C.Gold, Modifier.padding(12.dp, 7.dp)) }
        T("${pg + 1}/$pages", 13, C.Muted)
        Focusable({ pageNo = (pg + 1).coerceAtMost(pages - 1) }) { T("Sau ▼", 14, C.Gold, Modifier.padding(12.dp, 7.dp)) }
    }
}

@Composable
private fun InfoRow(vi: String, en: String, v: String) {
    if (v.isBlank()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        T(if (Lang.en.value) en else vi, 13, C.Muted, Modifier.weight(0.38f), lines = 1)
        T(v, 14, C.Text, Modifier.weight(0.62f), lines = 3)
    }
}

private fun mmss(ms: Long): String = if (ms <= 0) "" else "%d:%02d".format(ms / 60000, ms / 1000 % 60)

/** Thông tin file nhạc đang phát + lời bài hát (không dùng AI). Mở từ nút "Thông tin" ở màn Đang phát. */
@Composable
fun TrackInfoDialog(onClose: () -> Unit) {
    val queue by Playback.queue.collectAsState()
    val idx by Playback.index.collectAsState()
    val live by Playback.info.collectAsState()
    val t = queue.getOrNull(idx)
    DialogFrame("Thông tin bài hát", null, {}, onClose, wide = true) {
        if (t == null) { T("Chưa có bài nào đang phát.", 16, C.Muted); return@DialogFrame }
        var ly by remember(t.path) { mutableStateOf<String?>(null) }
        var loaded by remember(t.path) { mutableStateOf(false) }
        LaunchedEffect(t.path) { ly = withContext(Dispatchers.IO) { Lyrics.load(t) }; loaded = true }
        T(t.title, 20, C.Text, bold = true, lines = 2)
        // Phổ tần và ảnh bìa nằm ngay trong mục thông tin bài hát
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Focusable({ Overlay.spectrum.value = true; onClose() }) { T("📊 Phổ tần", 16, C.Gold, Modifier.padding(14.dp, 7.dp), bold = true) }
            Focusable({ Overlay.mediaStart = "now"; Overlay.media.value = true; onClose() }) { T("🔍 Tìm ảnh bìa", 16, C.Gold, Modifier.padding(14.dp, 7.dp), bold = true) }
        }
        val sr = (live?.sampleRate ?: 0).takeIf { it > 0 } ?: t.sr
        val bits = (live?.bits ?: 0).takeIf { it > 0 } ?: t.bits
        val ch = (live?.channels ?: 0).takeIf { it > 0 } ?: t.ch
        val kbps = (live?.bitrateKbps ?: 0).takeIf { it > 0 } ?: t.kbps
        val info: @Composable ColumnScope.() -> Unit = {
            T("THÔNG TIN FILE", 12, C.Muted, spaced = true)
            InfoRow("Nghệ sĩ", "Artist", t.artist.takeIf { !MediaQuery.unknown(it) }.orEmpty())
            InfoRow("Album", "Album", t.album.takeIf { !MediaQuery.unknown(it) }.orEmpty())
            InfoRow("Nghệ sĩ album", "Album artist", t.albumArtist)
            InfoRow("Soạn nhạc", "Composer", t.composer)
            InfoRow("Thể loại", "Genre", t.genre.takeIf { !MediaQuery.unknown(it) }.orEmpty())
            InfoRow("Năm", "Year", if (t.year > 0) t.year.toString() else "")
            InfoRow("Số bài", "Track no.", (if (t.no > 0) t.no.toString() else "") + (if (t.disc > 0) "  ·  Disc ${t.disc}" else ""))
            InfoRow("Định dạng", "Format", t.ext.uppercase())
            InfoRow("Tần số lấy mẫu", "Sample rate", if (sr > 0) "%.1f kHz".format(Locale.US, sr / 1000.0) else "")
            InfoRow("Độ sâu bit", "Bit depth", if (bits == 1) "1-bit (DSD)" else if (bits > 0) "$bits-bit" else "")
            InfoRow("Số kênh", "Channels", when (ch) { 0 -> ""; 1 -> "Mono"; 2 -> "Stereo"; else -> if (Lang.en.value) "$ch channels" else "$ch kênh" })
            InfoRow("Tốc độ bit", "Bitrate", if (kbps > 0) "$kbps kbps" else "")
            InfoRow("Thời lượng", "Duration", mmss(t.durationMs))
            InfoRow("Dung lượng", "File size", if (t.size > 0) "%.1f MB".format(Locale.US, t.size / 1048576.0) else "")
            InfoRow("Ngày sửa", "Modified", if (t.mtime > 0) SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(t.mtime)) else "")
            InfoRow("Nguồn", "Source", t.sourceName)
            InfoRow("Tên file", "File name", t.path.substringAfterLast('/').substringBefore('?'))
            InfoRow("Đường dẫn", "Path", AppLog.safe(t.path.substringBeforeLast('/', "")))
        }
        val lyr: @Composable ColumnScope.() -> Unit = {
            T("LỜI BÀI HÁT", 12, C.Muted, spaced = true)
            val l = ly
            when {
                !loaded -> T("Đang tìm lời…", 15, C.Gold)
                l == null -> {
                    T("Không tìm thấy lời bài hát. Hãy đặt file .lrc hoặc .txt cùng tên với bài nhạc (vd. bai.flac → bai.lrc) hoặc nhúng lời vào tag (MP3/FLAC).", 15, C.Muted, lines = 5)
                }
                else -> LyricsPaged(l, t.path)
            }
        }
        if (Device.tv) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
            Column(Modifier.weight(0.38f), verticalArrangement = Arrangement.spacedBy(4.dp), content = info)
            Column(Modifier.weight(0.62f), verticalArrangement = Arrangement.spacedBy(6.dp), content = lyr)
        } else { Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = lyr); Spacer(Modifier.height(10.dp)); Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = info) }
    }
}
