package com.grape.play

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun LibraryScreen(hasPerm: Boolean, askPerm: () -> Unit, onNav: (Screen) -> Unit, onAdd: () -> Unit, onOut: () -> Unit) {
    val rawTracks by Library.tracks.collectAsState()
    val hidden by SourceVisibility.hidden
    // Nguồn nào được tick (không nằm trong tập "ẩn") thì hiện trong thư viện; có thể chọn một hoặc nhiều nguồn.
    val all = remember(rawTracks, hidden) { if (hidden.isEmpty()) rawTracks else rawTracks.filter { it.src !in hidden } }
    val scanning by Library.scanning.collectAsState()
    val status by Library.status.collectAsState()
    val pendingMeta by Library.pendingMeta.collectAsState()
    val incompleteNote = if (pendingMeta > 0) "$pendingMeta bài FTP chưa đọc thẻ nhạc — mở thư mục để cập nhật" else ""
    val sources by SourceStore.list.collectAsState()
    val queue by Playback.queue.collectAsState()
    val idx by Playback.index.collectAsState()
    val playing by Playback.playing.collectAsState()
    val ctx = LocalContext.current.applicationContext
    var tab by LibNav.tab
    var sel by remember { mutableStateOf<Group?>(null) }
    var grid by LibNav.grid
    var folderScope by remember { mutableStateOf<List<Track>?>(null) }
    DisposableEffect(Unit) { onDispose { LibNav.persist() } }
    var showVis by remember { mutableStateOf(false) }
    // Tab đã gỡ khỏi Thư viện TV (Nghệ sĩ album, Năm, Mới thêm, Playlist) → về Album.
    LaunchedEffect(tab) { if (tab !in Tab.tv) { tab = Tab.ALBUM; sel = null } }
    val baseIds = remember(sources) { listOf("local") + sources.map { it.id } }
    val visibleIds = baseIds.filter { it !in hidden }
    val onlySource = visibleIds.singleOrNull()?.let { SourceStore.get(it) }
    val srcLabel = when {
        visibleIds.size == baseIds.size -> "Tất cả"
        visibleIds.isEmpty() -> "Chưa chọn nguồn"
        visibleIds.size == 1 -> if (visibleIds[0] == "local") (if (Device.tv) "Bộ nhớ TV & USB" else "Bộ nhớ máy & thẻ nhớ") else (onlySource?.name ?: "1 nguồn")
        else -> "${visibleIds.size}/${baseIds.size} nguồn"
    }
    val groups = remember(all, tab) { Library.groups(tab, all) }
    val cur = queue.getOrNull(idx)
    val favPaths by Favorites.paths
    val hist by PlayHistory.entries.collectAsState()
    // Phạm vi của hàng nút: đang xem một nhóm → nhóm đó; Thư mục → thư mục hiện tại; Yêu thích/Lịch sử → danh sách đó; còn lại → toàn bộ nguồn đang tick.
    val scope: List<Track> = when {
        sel != null -> sel!!.tracks
        tab == Tab.FOLDER -> folderScope ?: all
        tab == Tab.FAV -> remember(all, favPaths) { Favorites.tracks(all) }
        tab == Tab.HISTORY -> remember(all, hist) { PlayHistory.resolve(all).map { it.first } }
        tab == Tab.HABIT || tab == Tab.SEARCH -> emptyList()
        else -> all
    }
    val groupTab = tab == Tab.ALBUM || tab == Tab.ARTIST || tab == Tab.GENRE || tab == Tab.FOLDER

    BackHandler { if (sel != null) sel = null else onNav(Screen.NOW) }

    // Điều hướng D-pad theo HÀNG, không theo hình học: Nguồn → Tab → Hàng nút → nội dung. Lên/xuống đi sang hàng liền kề
    // (từ hàng nút lên = tab đang chọn, từ tab lên = nút Nguồn), không nhảy cóc qua hàng.
    val srcReq = remember { FocusRequester() }
    val tabReqs = remember { Tab.tv.associateWith { FocusRequester() } }
    val actReq = remember { FocusRequester() }
    val tabNow = tabReqs[tab] ?: tabReqs.values.first()
    val hasActions = scope.isNotEmpty()

    Row(Modifier.fillMaxSize().pageBg()) {
        Rail(Screen.LIB, onNav, onAdd, onOut)
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 40.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // ---- đầu trang: một hộp chọn nguồn (tick một hoặc nhiều nguồn); thêm nguồn ở menu "Nguồn nhạc"
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Focusable({ showVis = true }, Modifier.focusProperties { down = tabNow }, shape = RoundedCornerShape(20.dp), requester = srcReq) { T("Nguồn: $srcLabel  ▾", 17, C.Gold, Modifier.padding(16.dp, 8.dp), bold = true) }
                if (scanning) Focusable({ Library.cancelScan() }) { T("Dừng quét", 16, C.Gold, Modifier.padding(12.dp, 7.dp)) }
                T(listOf("${all.size} bài", status, incompleteNote).filter { it.isNotEmpty() }.joinToString(" · "), 15, C.Muted, Modifier.weight(1f).widthIn(max = 760.dp), lines = 2)
            }
            // ---- tab
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                items(Tab.tv) { tb ->
                    Focusable({ tab = tb; sel = null }, Modifier.focusProperties { up = srcReq; if (hasActions) down = actReq }, selected = tb == tab, requester = tabReqs[tb]) { T(tb.label, 22, if (tb == tab) C.Gold else C.Muted, Modifier.padding(14.dp, 8.dp), serif = true, bold = tb == tab) }
                }
                item { Focusable({ Overlay.quickStart = "quick"; Overlay.quick.value = true }, Modifier.focusProperties { up = srcReq; if (hasActions) down = actReq }) { T("🔎 Tìm nhanh", 15, C.Gold, Modifier.padding(12.dp, 7.dp), bold = true) } }
            }
            // ---- hàng nút: phát tất cả, xáo trộn, thêm vào hàng đợi / danh sách, kiểu xem
            if (scope.isNotEmpty() || groupTab) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (scope.isNotEmpty()) {
                    Focusable({ Playback.play(scope, 0, false); onNav(Screen.NOW) }, Modifier.focusProperties { up = tabNow }, requester = actReq) { T("▶ Phát tất cả", 16, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                    Focusable({ Playback.playShuffled(scope); onNav(Screen.NOW) }, Modifier.focusProperties { up = tabNow }) { T("⤮ Xáo trộn", 16, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                    Focusable({ if (queue.isEmpty()) Playback.play(scope, 0, false) else Playback.append(scope) }, Modifier.focusProperties { up = tabNow }) { T("＋ Hàng đợi", 16, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                    Focusable({ TrackMenu.pickPlaylist.value = scope }, Modifier.focusProperties { up = tabNow }) { T("＋ Danh sách", 16, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                    T("${scope.size} bài", 14, C.Muted)
                }
                Spacer(Modifier.weight(1f))
                if (groupTab && sel == null) Focusable({ grid = !grid }, Modifier.focusProperties { up = tabNow; if (!hasActions) down = FocusRequester.Default }) { T(if (grid) "▦ Lưới  |  ☰ Danh sách" else "☰ Danh sách  |  ▦ Lưới", 16, C.Gold, Modifier.padding(12.dp, 6.dp)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    !hasPerm && rawTracks.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        T(if (Device.tv) "GRAPE2Play cần quyền đọc bộ nhớ để tìm nhạc trên TV/USB." else "GRAPE2Play cần quyền đọc bộ nhớ để tìm nhạc trong máy và thẻ nhớ.", 26)
                        Focusable(askPerm, Modifier.width(300.dp)) { T("Cấp quyền", 22, C.Gold, Modifier.padding(18.dp, 12.dp)) }
                        T("Hoặc thêm nguồn NAS ở menu “Nguồn nhạc”.", 18, C.Muted)
                    }
                    tab == Tab.FAV -> FavoritesView(all, cur, onNav)
                    tab == Tab.HABIT -> HabitView(all, onNav)
                    tab == Tab.HISTORY -> HistoryView(all, cur, 4.dp, onNav)
                    tab == Tab.SEARCH -> SearchView(all, cur, 4.dp, onNav)
                    visibleIds.isEmpty() -> T("Chưa chọn nguồn nào. Bấm “Nguồn” ở đầu trang để tick nguồn muốn hiện.", 24, C.Muted, lines = 2)
                    tab == Tab.FOLDER && all.isEmpty() && visibleIds.any { SourceStore.get(it)?.type == "ftp" } ->
                        FolderBrowser(all, onNav, onScope = { folderScope = it }, grid = grid, wanted = visibleIds.filter { it != "local" })
                    all.isEmpty() -> T(if (scanning) "Đang quét nhạc…" else if (Device.tv) "Không tìm thấy nhạc trong các nguồn đã chọn. Cắm USB rồi quét lại (trong hộp “Nguồn”), hoặc thêm nguồn ở menu “Nguồn nhạc”." else "Không tìm thấy nhạc trong các nguồn đã chọn. Lắp thẻ nhớ rồi quét lại (trong hộp “Nguồn”), hoặc thêm nguồn ở menu “Nguồn nhạc”.", 24, C.Muted, lines = 3)
                    tab == Tab.FOLDER -> FolderBrowser(all, onNav, onScope = { folderScope = it }, grid = grid, wanted = visibleIds.filter { it != "local" })
                    sel != null -> Detail(sel!!, onNav)
                    tab == Tab.SONG -> SongList(all, cur, 4.dp, onNav)
                    grid -> LazyVerticalGrid(GridCells.Fixed(6), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        items(groups, key = { it.key }) { g -> AlbumTile(g) { sel = g } }
                    }
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(groups, key = { it.key }) { g -> GroupRow(g) { sel = g } }
                    }
                }
            }
            if (showVis) SourcePickerDialog(sources, scanning, { Library.rescanAllAsync(ctx) }) { showVis = false }
            if (cur != null) Focusable({ onNav(Screen.NOW) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp)) {
                Row(Modifier.background(C.Panel).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    CoverImage(cur, Modifier.size(56.dp), 4)
                    Column(Modifier.weight(1f)) { T(cur.title, 21); T("${cur.artist} · ${formatBadge(cur)}", 15, C.Muted) }
                    T(if (playing) "Đang phát" else "Tạm dừng", 16, C.Muted)
                    T("Mở màn hình Đang phát ▸", 16, C.Gold)
                }
            }
        }
    }
}

/** Một bài hát dạng ô có ảnh bìa (Thư mục, kiểu Lưới). Giữ nút OK để mở menu bài hát như ở danh sách. */
@Composable
fun TrackTile(t: Track, current: Boolean, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), selected = current, onLong = { TrackMenu.open(t, TrackMenu.Ctx.Library) }) {
        Column(Modifier.padding(8.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) { CoverImage(t, Modifier.fillMaxSize(), 8) }
            Spacer(Modifier.height(8.dp))
            T(t.title, 17, bold = true, lines = 2); T(t.artist, 13, C.Muted, lines = 1)
        }
    }
}

/** Một nhóm (album / nghệ sĩ / thể loại) dạng dòng, dùng cho kiểu xem "Danh sách". */
@Composable
fun GroupRow(g: Group, onClick: () -> Unit) {
    val first = g.tracks.first()
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp)) {
        Row(Modifier.padding(10.dp, 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CoverImage(first, Modifier.size(44.dp), 4)
            Column(Modifier.weight(1f)) { T(g.title, 19, bold = true, lines = 1); T(g.subtitle, 14, C.Muted, lines = 1) }
            T(formatBadge(first), 13, C.Gold, bold = true)
        }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) =
    Focusable(onClick, selected = selected, shape = RoundedCornerShape(20.dp)) {
        T(text, 16, if (selected) C.Gold else C.Text, Modifier.padding(14.dp, 7.dp))
    }

@Composable
fun AlbumTile(g: Group, onClick: () -> Unit) {
    val first = g.tracks.first()
    val dsd = first.ext == "dsf" || first.ext == "dff"
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(if (GlassTheme.on) 22.dp else 12.dp)) {
        Column(Modifier.padding(8.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                CoverImage(first, Modifier.fillMaxSize(), if (GlassTheme.on) 18 else 8)
                Box(Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(4.dp)).background(C.Bg.copy(alpha = 0.8f)).border(1.dp, if (dsd) C.PlumSoft else C.Gold, RoundedCornerShape(4.dp)).padding(6.dp, 2.dp)) {
                    T(formatBadge(first), 12, if (dsd) C.PlumSoft else C.Gold, bold = true)
                }
            }
            Spacer(Modifier.height(8.dp))
            T(g.title, 19, bold = true); T(g.subtitle, 14, C.Muted)
        }
    }
}

@Composable
private fun Detail(g: Group, onNav: (Screen) -> Unit) {
    val cur = Playback.queue.collectAsState().value.getOrNull(Playback.index.collectAsState().value)
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(g.tracks.first(), Modifier.size(180.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T(g.title, 44, serif = true); T(g.subtitle, 20, C.Gold)
                T("${g.tracks.size} bài · dùng hàng nút phía trên để phát, xáo trộn, thêm vào hàng đợi hoặc danh sách", 14, C.Muted, lines = 2)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(g.tracks) { i, t -> TrackRow(i, t, t.path == cur?.path) { Playback.play(g.tracks, i, false); onNav(Screen.NOW) } }
        }
    }
}

@Composable
private fun FavoritesView(all: List<Track>, cur: Track?, onNav: (Screen) -> Unit) {
    val paths = Favorites.paths.value
    val favs = remember(all, paths) { Favorites.tracks(all) }
    if (favs.isEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T("Chưa có bài hát yêu thích", 26)
            T("Giữ nút OK trên một bài hát (hoặc bấm ♥ ở màn Đang phát) để thêm vào danh sách yêu thích.", 18, C.Muted, lines = 2)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Focusable({ Playback.play(favs, 0, false); onNav(Screen.NOW) }) { T("▶ Phát tuần tự", 20, C.Gold, Modifier.padding(18.dp, 10.dp)) }
            Focusable({ Playback.playShuffled(favs); onNav(Screen.NOW) }) { T("⤮ Phát ngẫu nhiên", 20, C.Gold, Modifier.padding(18.dp, 10.dp)) }
            T("${favs.size} bài yêu thích · giữ OK để bỏ yêu thích", 15, C.Muted)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(favs) { i, t -> TrackRow(i, t, t.path == cur?.path) { Playback.play(favs, i, false); onNav(Screen.NOW) } }
        }
    }
}
