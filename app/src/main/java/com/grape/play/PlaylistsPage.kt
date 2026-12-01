package com.grape.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Trang "Danh sách phát" (TV): tạo, mở, đổi tên, xoá playlist và lọc theo thể loại, ca sĩ, DSD, Hi-res.
 * Logic lọc: [PlaylistFilter] (có test). Playlist hiện khi chứa ít nhất một bài khớp; bên trong playlist chỉ hiện bài khớp.
 */
@Composable
fun PlaylistsScreen(onNav: (Screen) -> Unit, onOut: () -> Unit = {}) {
    val rawTracks by Library.tracks.collectAsState()
    val hidden by SourceVisibility.hidden
    val all = remember(rawTracks, hidden) { if (hidden.isEmpty()) rawTracks else rawTracks.filter { it.src !in hidden } }
    val queue by Playback.queue.collectAsState()
    val idx by Playback.index.collectAsState()
    val cur = queue.getOrNull(idx)
    var genre by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var dsd by remember { mutableStateOf(false) }
    var hires by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<String?>(null) }   // "genre" | "artist"
    val filter = PlaylistFilter.Q(genre, artist, dsd, hires)
    val pls = UserPlaylists.list
    // Giá trị để chọn: chỉ thể loại / ca sĩ của các bài thật sự nằm trong playlist (chọn gì cũng có kết quả).
    val pool = remember(pls.toList(), all) {
        val byPath = HashMap<String, Track>(all.size * 2).also { m -> for (t in all) m.putIfAbsent(t.path, t) }
        pls.flatMap { p -> p.paths.mapNotNull { byPath[it] } }
    }
    val genres = remember(pool) { PlaylistFilter.distinctSorted(pool.map { it.genre }) }
    val artists = remember(pool) { PlaylistFilter.distinctSorted(pool.map { it.artist }) }

    Row(Modifier.fillMaxSize().pageBg()) {
        Rail(Screen.PLAYLISTS, onNav, { onNav(Screen.SOURCES) }, onOut)
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 40.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            T("DANH SÁCH PHÁT", 14, C.Muted, spaced = true)
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T("Lọc:", 16, C.Muted, Modifier.padding(vertical = 8.dp))
                Focusable({ genre = ""; artist = ""; dsd = false; hires = false }, selected = filter.isEmpty(), shape = RoundedCornerShape(20.dp)) { T("Tất cả", 16, if (filter.isEmpty()) C.Gold else C.Text, Modifier.padding(14.dp, 7.dp)) }
                Focusable({ picker = "genre" }, selected = genre.isNotEmpty(), shape = RoundedCornerShape(20.dp)) { T(if (genre.isEmpty()) "Thể loại ▾" else "Thể loại: $genre ▾", 16, if (genre.isEmpty()) C.Text else C.Gold, Modifier.padding(14.dp, 7.dp), lines = 1) }
                Focusable({ picker = "artist" }, selected = artist.isNotEmpty(), shape = RoundedCornerShape(20.dp)) { T(if (artist.isEmpty()) "Ca sĩ ▾" else "Ca sĩ: $artist ▾", 16, if (artist.isEmpty()) C.Text else C.Gold, Modifier.padding(14.dp, 7.dp), lines = 1) }
                Focusable({ dsd = !dsd }, selected = dsd, shape = RoundedCornerShape(20.dp)) { T(if (dsd) "☑ DSD" else "☐ DSD", 16, if (dsd) C.Gold else C.Text, Modifier.padding(14.dp, 7.dp)) }
                Focusable({ hires = !hires }, selected = hires, shape = RoundedCornerShape(20.dp)) { T(if (hires) "☑ Hi-res" else "☐ Hi-res", 16, if (hires) C.Gold else C.Text, Modifier.padding(14.dp, 7.dp)) }
            }
            T("Hi-res = trên 16-bit hoặc trên 48 kHz (gồm cả DSD). Playlist hiện khi có ít nhất một bài khớp.", 13, C.Muted, lines = 2)
            Box(Modifier.weight(1f).fillMaxWidth()) { PlaylistsView(all, cur, 4.dp, onNav, filter) }
            if (cur != null) Focusable({ onNav(Screen.NOW) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp)) {
                Row(Modifier.background(C.Panel).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    CoverImage(cur, Modifier.size(48.dp), 4)
                    Column(Modifier.weight(1f)) { T(cur.title, 19, lines = 1); T("${cur.artist} · ${formatBadge(cur)}", 14, C.Muted, lines = 1) }
                    T("Mở màn hình Đang phát ▸", 15, C.Gold)
                }
            }
        }
    }
    when (picker) {
        "genre" -> ValuePickDialog("Lọc theo thể loại", genres, genre, { genre = it; picker = null }) { picker = null }
        "artist" -> ValuePickDialog("Lọc theo ca sĩ", artists, artist, { artist = it; picker = null }) { picker = null }
    }
}

/** Hộp chọn một giá trị trong danh sách (thể loại / ca sĩ). "Bỏ lọc" trả về chuỗi rỗng. */
@Composable
private fun ValuePickDialog(title: String, values: List<String>, current: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.dlgFrac(0.4f).clip(RoundedCornerShape(14.dp)).background(C.Dlg).border(1.dp, C.Line, RoundedCornerShape(14.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            T(title.uppercase(), 11, C.Muted, spaced = true)
            if (values.isEmpty()) T("Chưa có giá trị nào: hãy thêm bài vào playlist trước.", 15, C.Muted, lines = 3)
            LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item { Focusable({ onPick("") }, Modifier.fillMaxWidth(), RoundedCornerShape(8.dp), selected = current.isEmpty(), requester = first) { T("Bỏ lọc (hiện tất cả)", 15, C.Gold, Modifier.padding(14.dp, 8.dp), bold = true) } }
                items(values) { v ->
                    Focusable({ onPick(v) }, Modifier.fillMaxWidth(), RoundedCornerShape(8.dp), selected = v.equals(current, ignoreCase = true)) { T(v, 15, C.Text, Modifier.padding(14.dp, 8.dp), lines = 1) }
                }
            }
            Focusable(onClose, Modifier.align(Alignment.CenterHorizontally)) { T("Đóng", 14, C.Gold, Modifier.padding(18.dp, 6.dp)) }
        }
    }
}
