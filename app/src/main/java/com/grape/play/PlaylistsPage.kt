package com.grape.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import kotlinx.coroutines.withContext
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
                Focusable({ picker = "genre" }, selected = genre.isNotEmpty(), shape = RoundedCornerShape(20.dp)) { T(if (genre.isEmpty()) "Thể loại ▾" else "Thể loại: $genre ▾", 16, if (genre.isEmpty()) C.Text else C.Gold, Modifier.padding(14.dp, 7.dp), lines = 1) }
                Focusable({ picker = "artist" }, selected = artist.isNotEmpty(), shape = RoundedCornerShape(20.dp)) { T(if (artist.isEmpty()) "Ca sĩ ▾" else "Ca sĩ: $artist ▾", 16, if (artist.isEmpty()) C.Text else C.Gold, Modifier.padding(14.dp, 7.dp), lines = 1) }
                Focusable({ dsd = !dsd }, selected = dsd, shape = RoundedCornerShape(20.dp)) { T(if (dsd) "☑ DSD" else "☐ DSD", 16, if (dsd) C.Gold else C.Text, Modifier.padding(14.dp, 7.dp)) }
                Focusable({ hires = !hires }, selected = hires, shape = RoundedCornerShape(20.dp)) { T(if (hires) "☑ Hi-res" else "☐ Hi-res", 16, if (hires) C.Gold else C.Text, Modifier.padding(14.dp, 7.dp)) }
                if (!filter.isEmpty()) Focusable({ genre = ""; artist = ""; dsd = false; hires = false }, shape = RoundedCornerShape(20.dp)) { T("✕ Xoá tất cả lọc", 16, C.Gold, Modifier.padding(14.dp, 7.dp), bold = true) }
            }
            val active = listOfNotNull(genre.ifEmpty { null }?.let { "thể loại $it" }, artist.ifEmpty { null }?.let { "ca sĩ $it" }, if (dsd) "DSD" else null, if (hires) "Hi-res" else null)
            T(if (active.isEmpty()) "Lọc theo thể loại, ca sĩ, DSD, Hi-res (Hi-res = từ 24-bit, trên 48 kHz hoặc DSD)." else "Đang lọc: ${active.joinToString(" + ")}. Chỉ để xem; không thay đổi playlist. Bộ lọc tự tắt khi rời trang này.", 13, if (active.isEmpty()) C.Muted else C.Gold, lines = 2)
            Box(Modifier.weight(1f).fillMaxWidth()) { PlaylistsView(all, cur, 4.dp, onNav, filter, smart = true) }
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

/**
 * Chọn bài trong TOÀN thư viện để thêm vào một playlist. Không cắt kết quả: danh sách cuộn lười qua mọi bài khớp,
 * "Chọn hết N kết quả" chọn đúng N bài khớp (không chỉ những bài đang hiện), lựa chọn được giữ khi đổi từ khoá,
 * có chế độ "Đã chọn" để xem lại toàn bộ và bỏ từng bài trước khi thêm. Bài đã có trong playlist hiện "✓ đã có" và không chọn lại được.
 * Logic chọn: [PickerSel] (có test).
 */
@Composable
fun TrackPickerDialog(all: List<Track>, already: Set<String>, playlistName: String, onAdd: (List<Track>) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var review by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val sel = remember(already) { PickerSel(already) }
    var rev by remember { mutableStateOf(0) }                      // tăng mỗi khi tập chọn đổi (PickerSel không phải state của Compose)
    val byPath = remember(all) { HashMap<String, Track>(all.size * 2).also { m -> for (t in all) m.putIfAbsent(t.path, t) } }
    var sGenre by remember { mutableStateOf("") }
    var sArtist by remember { mutableStateOf("") }
    var scopePick by remember { mutableStateOf<String?>(null) }
    val scoped = remember(all, sGenre, sArtist) {
        if (sGenre.isEmpty() && sArtist.isEmpty()) all
        else all.filter { PlaylistFilter.trackMatches(PlaylistFilter.Q(sGenre, sArtist, false, false), it.genre, it.artist, it.ext, it.bits, it.sr) }
    }
    val base = remember(scoped) { scoped.sortedBy { it.title.lowercase() } }
    val results by produceState<List<Track>?>(base, base, q, scoped) {
        if (q.isBlank()) value = base
        else { value = null; kotlinx.coroutines.delay(200); value = withContext(kotlinx.coroutines.Dispatchers.Default) { SongSearch.searchAll(scoped, q) } }
    }
    val res = results
    val resPaths = remember(res) { res?.map { it.path } ?: emptyList() }
    val resSet = remember(resPaths) { resPaths.toHashSet() }
    val hidden = remember(rev, resSet) { sel.hiddenCount(resSet) }
    val selectable = remember(rev, resPaths) { sel.selectable(resPaths) }
    val pickedTracks = remember(rev) { sel.list().mapNotNull { byPath[it] } }
    fun change() { rev++; confirm = false }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.dlgFrac(0.82f).dlgHFrac(0.94f).clip(RoundedCornerShape(14.dp)).background(C.Dlg).border(1.dp, C.Line, RoundedCornerShape(14.dp)).padding(14.dp, 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            T("THÊM BÀI VÀO “${playlistName.uppercase()}”", 10, C.Muted, spaced = true, lines = 1)
            DevField("Tìm bài, nghệ sĩ, album, thể loại", q) { q = it; review = false; confirm = false }
            T(
                when {
                    review -> "Đã chọn ${sel.size()} bài — bấm một bài để bỏ chọn."
                    res == null -> "Đang tìm…"
                    q.isBlank() -> "${res.size} bài trong thư viện" + (if (already.isNotEmpty()) " (${already.size} đã có trong playlist)" else "")
                    else -> "${res.size} kết quả cho “${q.trim()}”"
                } + if (!review && sel.size() > 0) " · đã chọn ${sel.size()}" + (if (hidden > 0) " ($hidden nằm ngoài kết quả này)" else "") else "",
                11, C.Muted, lines = 2,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Focusable({ scopePick = "genre" }, selected = sGenre.isNotEmpty()) { T(if (sGenre.isEmpty()) "Thể loại ▾" else "Thể loại: $sGenre ▾", 12, if (sGenre.isEmpty()) C.Text else C.Gold, Modifier.padding(10.dp, 4.dp), lines = 1) }
                Focusable({ scopePick = "artist" }, selected = sArtist.isNotEmpty()) { T(if (sArtist.isEmpty()) "Nghệ sĩ ▾" else "Nghệ sĩ: $sArtist ▾", 12, if (sArtist.isEmpty()) C.Text else C.Gold, Modifier.padding(10.dp, 4.dp), lines = 1) }
                if (sGenre.isNotEmpty() || sArtist.isNotEmpty()) Focusable({ sGenre = ""; sArtist = "" }) { T("✕ Bỏ lọc", 12, C.Gold, Modifier.padding(10.dp, 4.dp)) }
                Spacer(Modifier.width(8.dp))
                Focusable({ review = false }, selected = !review) { T("Kết quả", 12, if (review) C.Text else C.Gold, Modifier.padding(10.dp, 4.dp)) }
                Focusable({ review = true }, selected = review) { T("Đã chọn (${sel.size()})", 12, if (review) C.Gold else C.Text, Modifier.padding(10.dp, 4.dp)) }
                if (!review) {
                    Focusable({ sel.addAll(resPaths); change() }) { T(if (selectable > 0) "☑ Chọn hết ${selectable} bài" else "☑ Đã chọn hết", 12, C.Gold, Modifier.padding(10.dp, 4.dp)) }
                    Focusable({ sel.removeAll(resPaths); change() }) { T("☐ Bỏ chọn kết quả", 12, C.Gold, Modifier.padding(10.dp, 4.dp)) }
                }
                Focusable({ sel.clear(); change() }) { T("Bỏ chọn tất cả", 12, C.Gold, Modifier.padding(10.dp, 4.dp)) }
            }
            if (review) {
                if (pickedTracks.isEmpty()) T("Chưa chọn bài nào.", 14, C.Muted)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    items(pickedTracks, key = { it.path }) { t ->
                        Focusable({ sel.remove(t.path); change() }, Modifier.fillMaxWidth(), RoundedCornerShape(8.dp), selected = true) {
                            Row(Modifier.padding(10.dp, 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                T("☑", 15, C.Gold)
                                Column(Modifier.weight(1f)) { T(t.title, 13, C.Text, lines = 1); T("${t.artist} · ${t.album}", 10, C.Muted, lines = 1) }
                                T("bỏ chọn", 10, C.Muted)
                            }
                        }
                    }
                }
            } else if (res != null && res.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { T(if (all.isEmpty()) "Thư viện đang trống." else "Không có bài nào khớp “${q.trim()}”.", 15, C.Muted) }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    items(res ?: emptyList(), key = { it.path }) { t ->
                        val has = t.path in already
                        val on = sel.contains(t.path).also { rev }
                        Focusable({ if (!has) { sel.toggle(t.path); change() } }, Modifier.fillMaxWidth(), RoundedCornerShape(8.dp), selected = on) {
                            Row(Modifier.padding(10.dp, 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                T(if (has) "✓" else if (on) "☑" else "☐", 15, if (has) C.Muted else if (on) C.Gold else C.Muted)
                                Column(Modifier.weight(1f)) { T(t.title, 13, if (has) C.Muted else C.Text, lines = 1); T("${t.artist} · ${t.album}", 10, C.Muted, lines = 1) }
                                if (has) T("đã có", 10, C.Muted)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                val n = sel.size()
                // Thêm nhiều bài một lúc cần bấm lần nữa để xác nhận, tránh lỡ tay thêm cả thư viện.
                Focusable({
                    if (n == 0) onClose()
                    else if (n >= 200 && !confirm) confirm = true
                    else { onAdd(sel.list().mapNotNull { byPath[it] }); onClose() }
                }) { T(if (n == 0) "Đóng" else if (confirm) "Bấm lần nữa để thêm $n bài" else "＋ Thêm $n bài", 13, C.Gold, Modifier.padding(16.dp, 5.dp), bold = true) }
                if (n > 0) Focusable(onClose) { T("Huỷ", 13, C.Muted, Modifier.padding(16.dp, 5.dp)) }
            }
        }
    }
    when (scopePick) {
        "genre" -> ValuePickDialog("Chỉ hiện thể loại", remember(all) { PlaylistFilter.distinctSorted(all.map { it.genre }) }, sGenre, { sGenre = it; scopePick = null }) { scopePick = null }
        "artist" -> ValuePickDialog("Chỉ hiện nghệ sĩ", remember(all) { PlaylistFilter.distinctSorted(all.map { it.artist }) }, sArtist, { sArtist = it; scopePick = null }) { scopePick = null }
    }
}
