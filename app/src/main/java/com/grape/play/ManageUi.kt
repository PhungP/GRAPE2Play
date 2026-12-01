package com.grape.play

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Menu hành động cho một bài (giữ nút OK / nhấn giữ): yêu thích, phát tiếp theo, thêm vào hàng đợi/playlist; trong hàng đợi: chuyển lên/xuống, xoá một hoặc nhiều bài;
 * trong playlist: chuyển lên/xuống, xoá khỏi playlist. Logic chỉ số: [QueueOps]/[PlaylistOps] (có test).
 */
object TrackMenu {
    sealed class Ctx {
        object Library : Ctx()
        class Queue(val index: Int) : Ctx()
        /** [at] = mã playlist (thời điểm tạo), [index] = vị trí trong danh sách đường dẫn của playlist. */
        class InPlaylist(val at: Long, val index: Int) : Ctx()
    }
    class Target(val t: Track, val ctx: Ctx)
    val target = mutableStateOf<Target?>(null)
    /** Các bài cần thêm vào playlist (một bài từ menu bài hát, hoặc cả nhóm từ nút "＋ Danh sách"). */
    val pickPlaylist = mutableStateOf<List<Track>?>(null)
    fun open(t: Track, ctx: Ctx = Ctx.Library) { target.value = Target(t, ctx) }
}

@Composable
private fun MenuItem(label: String, requester: FocusRequester? = null, color: Color = C.Text, onClick: () -> Unit) =
    Focusable(onClick, Modifier.fillMaxWidth(), requester = requester) { T(label, 17, color, Modifier.padding(16.dp, 10.dp), lines = 2) }

@Composable
fun TrackMenuHost() {
    val tg by TrackMenu.target
    val pick by TrackMenu.pickPlaylist
    tg?.let { TrackMenuDialog(it) }
    pick?.let { PlaylistPickDialog(it) }
}

@Composable
private fun TrackMenuDialog(tg: TrackMenu.Target) {
    val t = tg.t
    val first = remember(tg) { FocusRequester() }
    LaunchedEffect(tg) { delay(150); runCatching { first.requestFocus() } }   // chờ cửa sổ hộp thoại dựng xong rồi mới đặt tiêu điểm D-pad
    val fav = t.path in Favorites.paths.value
    val queue by Playback.queue.collectAsState()
    val cur by Playback.index.collectAsState()
    fun close() { TrackMenu.target.value = null }
    Frame(onDismiss = ::close) {
        T(t.title, 20, serif = true, lines = 2)
        T(t.artist, 14, C.Muted, lines = 1)
        MenuItem(if (fav) "♥  Bỏ yêu thích" else "♡  Yêu thích", first) { Favorites.toggle(t); close() }
        when (val c = tg.ctx) {
            is TrackMenu.Ctx.Queue -> {
                val i = c.index; val n = queue.size
                if (i != cur && i != cur + 1 && i in 0 until n) MenuItem("⏭  Phát tiếp theo") { Playback.moveToNext(i); close() }
                if (i > 0) MenuItem("⬆  Chuyển lên") { Playback.moveInQueue(i, i - 1); close() }
                if (i < n - 1) MenuItem("⬇  Chuyển xuống") { Playback.moveInQueue(i, i + 1); close() }
                MenuItem("✕  Xoá bài này khỏi danh sách phát", color = C.Gold) { Playback.removeFromQueue(intArrayOf(i)); close() }
                if (i > 0) MenuItem("✕  Xoá các bài phía trên (${i} bài)", color = C.Gold) { Playback.removeFromQueue(QueueOps.above(i)); close() }
                if (i < n - 1) MenuItem("✕  Xoá các bài phía dưới (${n - 1 - i} bài)", color = C.Gold) { Playback.removeFromQueue(QueueOps.below(n, i)); close() }
                if (n > 1) MenuItem("✕  Xoá tất cả, trừ bài đang phát", color = C.Gold) { Playback.removeFromQueue(QueueOps.allExcept(n, cur)); close() }
            }
            else -> {
                MenuItem("⏭  Phát tiếp theo") { Playback.playNext(listOf(t)); close() }
                MenuItem("➕  Thêm vào cuối danh sách phát") { if (queue.isEmpty()) Playback.play(listOf(t), 0) else Playback.append(listOf(t)); close() }
                if (c is TrackMenu.Ctx.InPlaylist) {
                    val p = UserPlaylists.list.firstOrNull { it.at == c.at }
                    if (p != null) {
                        if (c.index > 0) MenuItem("⬆  Chuyển lên trong playlist") { UserPlaylists.moveTrack(p, c.index, c.index - 1); close() }
                        if (c.index < p.paths.size - 1) MenuItem("⬇  Chuyển xuống trong playlist") { UserPlaylists.moveTrack(p, c.index, c.index + 1); close() }
                        MenuItem("✕  Xoá khỏi playlist “${p.name}”", color = C.Gold) { UserPlaylists.removeAt(p, c.index); close() }
                    }
                }
            }
        }
        MenuItem("📂  Thêm vào playlist…") { close(); TrackMenu.pickPlaylist.value = listOf(t) }
        MenuItem("Đóng", color = C.Muted) { close() }
    }
}

@Composable
private fun PlaylistPickDialog(ts: List<Track>) {
    val first = remember(ts) { FocusRequester() }
    LaunchedEffect(ts) { delay(150); runCatching { first.requestFocus() } }
    var name by remember(ts) { mutableStateOf("") }
    var msg by remember(ts) { mutableStateOf("") }
    val lists = UserPlaylists.list
    fun close() { TrackMenu.pickPlaylist.value = null }
    Frame(onDismiss = ::close) {
        T("Thêm vào playlist", 20, serif = true)
        T(if (ts.size == 1) ts[0].title else "${ts.size} bài", 14, C.Muted, lines = 1)
        lists.forEachIndexed { i, p ->
            MenuItem("${p.name}  ·  ${p.paths.size} bài", if (i == 0) first else null) { UserPlaylists.addTracks(p, ts); close() }
        }
        fun createNew() {
            val n = name.trim()
            if (n.isEmpty()) msg = "Hãy nhập tên playlist mới."
            else if (PlaylistOps.nameTaken(lists.map { it.name }, n, null)) msg = "Đã có playlist tên “$n” — hãy chọn nó ở trên hoặc đặt tên khác."
            else { UserPlaylists.create(n, ts); close() }
        }
        DevField("Playlist mới — tên", name, startOpen = lists.isEmpty(), onDone = { createNew() }) { name = it; msg = "" }
        if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 3)
        MenuItem("＋  Tạo playlist “${name.trim()}” và thêm ${if (ts.size == 1) "bài" else "${ts.size} bài"}", if (lists.isEmpty()) first else null, C.Gold) { createNew() }
        MenuItem("Đóng", color = C.Muted) { close() }
    }
}

// ------------------------------------------------------------------ Mới thêm
/** Bài mới thêm: theo ngày sửa file (chỉ có với nguồn cục bộ/USB; nguồn từ xa không có ngày). 300 bài mới nhất; tính ở luồng nền. */
@Composable
fun RecentView(all: List<Track>, cur: Track?, spacing: Dp, onNav: (Screen) -> Unit) {
    val list by produceState(emptyList<Track>(), all) { value = withContext(Dispatchers.Default) { all.filter { it.mtime > 0 }.sortedByDescending { it.mtime }.take(300) } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T("Mới thêm vào thư viện (theo ngày sửa file; không áp dụng cho nguồn từ xa) · ${list.size} bài", 14, C.Muted, lines = 2)
        if (list.isEmpty()) T("Chưa có bài nào có ngày sửa file.", 16, C.Muted)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(spacing)) {
            itemsIndexed(list) { i, t -> TrackRow(i, t, t.path == cur?.path) { Playback.play(list, i); onNav(Screen.NOW) } }
        }
    }
}

// ------------------------------------------------------------------ Lịch sử
private fun dayLabel(at: Long): String {
    val now = java.util.Calendar.getInstance(); val c = java.util.Calendar.getInstance().apply { timeInMillis = at }
    return if (now.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR) && now.get(java.util.Calendar.DAY_OF_YEAR) == c.get(java.util.Calendar.DAY_OF_YEAR))
        "%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
    else "%02d/%02d".format(c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.MONTH) + 1)
}

@Composable
fun HistoryView(all: List<Track>, cur: Track?, spacing: Dp, onNav: (Screen) -> Unit) {
    val h by PlayHistory.entries.collectAsState()
    val rows by produceState(emptyList<Pair<Track, Long>>(), all, h) { value = withContext(Dispatchers.Default) { PlayHistory.resolve(all).take(500) } }
    var confirm by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            T("Lịch sử nghe · ${h.size} lần (hiện ${rows.size} gần nhất còn trong thư viện)", 14, C.Muted, Modifier.weight(1f), lines = 2)
            if (h.isNotEmpty()) Focusable({ if (confirm) { PlayHistory.clear(); confirm = false } else confirm = true }) {
                T(if (confirm) "Bấm lần nữa để xoá lịch sử" else "Xoá lịch sử", 14, C.Gold, Modifier.padding(12.dp, 6.dp))
            }
        }
        if (rows.isEmpty()) T("Chưa có lịch sử nghe.", 16, C.Muted)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(spacing)) {
            itemsIndexed(rows) { i, (t, at) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(dayLabel(at), 12, C.Muted, Modifier.width(52.dp))
                    Box(Modifier.weight(1f)) { TrackRow(i, t, t.path == cur?.path, compact = true) { Playback.play(rows.map { it.first }, i); onNav(Screen.NOW) } }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Playlist
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PlaylistsView(all: List<Track>, cur: Track?, spacing: Dp, onNav: (Screen) -> Unit, filter: PlaylistFilter.Q = PlaylistFilter.Q.NONE, smart: Boolean = false) {
    val pls = UserPlaylists.list
    var selAt by remember { mutableStateOf<Long?>(null) }
    var smartId by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    val sel = selAt?.let { a -> pls.firstOrNull { it.at == a } }
    // Tiêu điểm D-pad: mở playlist/smart list → vào nút đầu của màn mới; quay lại → về đúng mục vừa mở (không rơi về cột menu).
    var lastAt by remember { mutableStateOf<Long?>(null) }
    var lastSmart by remember { mutableStateOf<String?>(null) }
    val listReq = remember { FocusRequester() }
    val cardReq = remember { FocusRequester() }
    LaunchedEffect(selAt, smartId) { if (selAt != null) lastAt = selAt; if (smartId != null) lastSmart = smartId; if (selAt == null && smartId == null && (lastAt != null || lastSmart != null)) { delay(150); runCatching { if (lastSmart != null && lastAt == null) cardReq.requestFocus() else listReq.requestFocus() } } }
    BackHandler(enabled = sel != null || smartId != null) { if (smartId != null) smartId = null else selAt = null }
    val byPath = remember(all) { HashMap<String, Track>(all.size * 2).also { m -> for (t in all) m.putIfAbsent(t.path, t) } }
    fun matches(t: Track) = PlaylistFilter.trackMatches(filter, t.genre, t.artist, t.ext, t.bits, t.sr)
    if (smartId != null) {
        SmartListView(smartId!!, all, cur, spacing, onNav) { smartId = null }
    } else if (sel == null) {
        var name by remember { mutableStateOf("") }
        // Tạo playlist: kiểm tên (không rỗng, không trùng), lưu, rồi mở ngay playlist mới để thêm bài. Enter/"Xong" trên bàn phím cũng tạo.
        fun create() {
            val n = name.trim()
            if (n.isEmpty()) { msg = "Hãy nhập tên playlist rồi bấm “Tạo playlist”."; return }
            if (PlaylistOps.nameTaken(pls.map { it.name }, n, null)) { msg = "Đã có playlist tên “$n”. Hãy đặt tên khác."; return }
            val p = UserPlaylists.create(n)
            name = ""; msg = "✓ Đã tạo “${p.name}”. Bấm “＋ Thêm bài từ thư viện” để chọn bài."; selAt = p.at
        }
        // Với mỗi playlist: số bài DSD / Hi-res / khớp bộ lọc (tính ở một lượt; bài không còn trong thư viện bỏ qua).
        class Info(val p: UserPlaylists.P, val dsd: Int, val hires: Int, val match: Int, val show: Boolean)
        val infos = remember(pls.toList(), byPath, filter) {
            pls.toList().map { p ->
                val ts = p.paths.mapNotNull { byPath[it] }
                val m = BooleanArray(ts.size) { matches(ts[it]) }
                Info(p, ts.count { PlaylistFilter.isDsd(it.ext) }, ts.count { PlaylistFilter.isHiRes(it.bits, it.sr, it.ext) }, PlaylistFilter.countMatches(filter, m), PlaylistFilter.playlistMatches(filter, m))
            }
        }
        val shownInfos = infos.filter { it.show }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (smart) {
                // Smart list: do app tính, không chỉnh sửa/xoá được; mỗi thẻ ghi mục đích, số bài (động) và hành động.
                val counts by produceState<Map<String, Int>>(emptyMap(), all, UsageStats.rev.value / 4, FirstSeen.rev.value) {
                    val plays = IntArray(all.size) { UsageStats.plays(all[it].path) }
                    value = withContext(Dispatchers.Default) {
                        val arr = Array(all.size) { i -> val t = all[i]; SmartLists.T(t.artist, t.album, t.no, t.path, t.ext, t.bits, t.sr, AddedDate.effective(FirstSeen.get(t.path), t.mtime), plays[i]) }
                        SMART_LISTS.associate { (id, _, _) -> id to SmartLists.compute(id, arr, 1L).size }
                    }
                }
                T("DANH SÁCH THÔNG MINH · tự động, không chỉnh sửa", 13, C.Muted, spaced = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SMART_LISTS.forEach { (id, title, desc) ->
                        Focusable({ smartId = id; lastAt = null }, Modifier.width(250.dp), shape = RoundedCornerShape(12.dp), requester = if (id == lastSmart) cardReq else null) {
                            Column(Modifier.padding(14.dp, 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                T(title, 17, C.Gold, bold = true, lines = 1)
                                T(desc.substringBefore(";").substringBefore(" (").take(70), 12, C.Muted, lines = 2)
                                T((counts[id]?.let { "$it bài" } ?: "…") + " · cập nhật tự động", 12, C.Text, lines = 1)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                T("PLAYLIST CỦA BẠN · ${pls.size}", 13, C.Muted, spaced = true)
            }
            DevField("Tạo playlist mới — tên", name, onDone = { create() }) { name = it; msg = "" }
            Focusable({ create() }) { T("＋ Tạo playlist", 16, C.Gold, Modifier.padding(14.dp, 8.dp), bold = true) }
            if (msg.isNotEmpty()) T(msg, 15, C.Gold, lines = 3)
            if (pls.isEmpty()) T("Chưa có playlist. Đặt tên rồi bấm “Tạo playlist”, hoặc giữ nút OK trên một bài → “Thêm vào playlist…”.", 15, C.Muted, lines = 3)
            if (!filter.isEmpty() && pls.isNotEmpty()) T("Đang lọc: hiện ${shownInfos.size}/${pls.size} playlist có bài khớp.", 14, C.Muted, lines = 2)
            if (!filter.isEmpty() && shownInfos.isEmpty() && pls.isNotEmpty()) T("Không có playlist nào có bài khớp bộ lọc này.", 16, C.Muted, lines = 2)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(spacing)) {
                itemsIndexed(shownInfos) { _, f ->
                    val p = f.p
                    Focusable({ selAt = p.at; lastSmart = null; msg = "" }, Modifier.fillMaxWidth(), requester = if (p.at == lastAt) listReq else null) {
                        Row(Modifier.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f)) {
                                T(p.name, 20, lines = 1)
                                T("${p.paths.size} bài" + (if (f.match >= 0) " · ${f.match} bài khớp" else ""), 14, C.Muted)
                            }
                            if (f.dsd > 0) T("DSD ${f.dsd}", 13, C.PlumSoft, bold = true)
                            if (f.hires > 0) T("Hi-res ${f.hires}", 13, C.Gold, bold = true)
                        }
                    }
                }
            }
        }
    } else {
        var rename by remember(sel.at) { mutableStateOf(false) }
        var newName by remember(sel.at) { mutableStateOf(sel.name) }
        var confirmDel by remember(sel.at) { mutableStateOf(false) }
        var confirmClear by remember(sel.at) { mutableStateOf(false) }
        val firstBtn = remember(sel.at) { FocusRequester() }
        LaunchedEffect(sel.at) { delay(150); runCatching { firstBtn.requestFocus() } }
        val allRows = remember(sel, byPath) { sel.paths.mapIndexedNotNull { i, p -> byPath[p]?.let { i to it } } }
        val rows = remember(allRows, filter) { if (filter.isEmpty()) allRows else allRows.filter { matches(it.second) } }
        val missing = sel.paths.size - allRows.size
        fun doRename() {
            val n = newName.trim()
            if (n.isEmpty()) { msg = "Tên không được để trống."; return }
            if (PlaylistOps.nameTaken(pls.map { it.name }, n, sel.name)) { msg = "Đã có playlist tên “$n”. Hãy đặt tên khác."; return }
            UserPlaylists.rename(sel, n); rename = false; msg = "✓ Đã đổi tên."
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T(sel.name, 24, serif = true, lines = 1)
            T("${sel.paths.size} bài" + (if (missing > 0) " · $missing bài hiện không có trong thư viện (được giữ lại)" else "") + (if (!filter.isEmpty()) " · đang xem ${rows.size}/${sel.paths.size} bài khớp bộ lọc (lọc chỉ để xem, playlist không đổi)" else ""), 14, C.Muted, lines = 2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Focusable({ selAt = null; msg = "" }) { T("◀ Danh sách", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                Focusable({ picking = true }, requester = if (rows.isEmpty()) firstBtn else null) { T("＋ Thêm bài từ thư viện", 15, C.Gold, Modifier.padding(12.dp, 6.dp), bold = true) }
                if (rows.isNotEmpty()) {
                    Focusable({ Playback.play(rows.map { it.second }, 0, false); onNav(Screen.NOW) }, requester = firstBtn) { T("▶ Phát", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                    Focusable({ Playback.playMixed(rows.map { it.second }); onNav(Screen.NOW) }) { T("⤮ Trộn", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                    Focusable({ val q = Playback.queue.value; val ts = rows.map { it.second }; if (q.isEmpty()) Playback.play(ts, 0, false) else Playback.append(ts) }) { T("➕ Vào hàng đợi", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                }
                Focusable({ rename = !rename }) { T("Đổi tên", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                Focusable({ val np = UserPlaylists.duplicate(sel); selAt = np.at; msg = "✓ Đã nhân đôi thành “${np.name}”." }) { T("Nhân đôi", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                if (sel.paths.isNotEmpty()) Focusable({ if (confirmClear) { UserPlaylists.clear(sel); confirmClear = false; msg = "✓ Đã xoá sạch bài (playlist vẫn còn)." } else confirmClear = true }) {
                    T(if (confirmClear) "Bấm lần nữa để xoá sạch ${sel.paths.size} bài" else "Xoá sạch bài", 15, C.Gold, Modifier.padding(12.dp, 6.dp))
                }
                Focusable({ if (confirmDel) { UserPlaylists.remove(sel); selAt = null } else confirmDel = true }) {
                    T(if (confirmDel) "Bấm lần nữa để xoá" else "Xoá playlist", 15, C.Gold, Modifier.padding(12.dp, 6.dp))
                }
            }
            if (msg.isNotEmpty()) T(msg, 15, C.Gold, lines = 3)
            if (rename) {
                DevField("Tên playlist", newName, startOpen = true, onDone = { doRename() }) { newName = it }
                Focusable({ doRename() }) { T("Lưu tên", 15, C.Gold, Modifier.padding(14.dp, 6.dp), bold = true) }
            }
            if (rows.isEmpty()) T("Playlist đang trống. Bấm “＋ Thêm bài từ thư viện”, hoặc giữ nút OK trên một bài → “Thêm vào playlist…”.", 15, C.Muted, lines = 3)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(spacing)) {
                itemsIndexed(rows) { n, (pi, t) ->
                    TrackRow(n, t, t.path == cur?.path, menu = TrackMenu.Ctx.InPlaylist(sel.at, pi)) { Playback.play(rows.map { it.second }, n, false); onNav(Screen.NOW) }
                }
            }
        }
        if (picking) TrackPickerDialog(all, sel.paths.toSet(), sel.name, { list -> UserPlaylists.addTracks(sel, list); msg = "✓ Đã thêm ${list.size} bài vào “${sel.name}”." }) { picking = false }
    }
}

/** (mã, tên, mô tả) của các danh sách thông minh, đúng thứ tự hiển thị. */
val SMART_LISTS = listOf(
    Triple(SmartLists.ADDED, "Mới thêm", "100 bài mới nhất theo ngày app thấy bài lần đầu (kể cả NAS/đám mây); bài có từ trước khi nâng cấp dùng ngày sửa file, nguồn từ xa cũ chưa có ngày"),
    Triple(SmartLists.TOP, "Nghe nhiều", "100 bài nghe nhiều nhất; một lượt nghe = phát ít nhất 30 giây (hoặc nửa bài ngắn)"),
    Triple(SmartLists.UNPLAYED, "Chưa nghe bao giờ", "Mọi bài chưa phát lần nào"),
    Triple(SmartLists.HIRES, "Hi-res", "Từ 24-bit trở lên, trên 48 kHz, hoặc DSD"),
    Triple(SmartLists.DSD, "DSD", "File DSF và DFF"),
    Triple(SmartLists.RANDOM, "Ngẫu nhiên", "50 bài ngẫu nhiên, đổi mỗi lần mở (hoặc bấm “Bốc lại”)"),
)

/** Một danh sách thông minh: tính tại chỗ từ các nguồn đang hiện, có Phát tất cả / Xáo trộn / ＋ Hàng đợi / ＋ Danh sách như danh sách thường. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SmartListView(id: String, all: List<Track>, cur: Track?, spacing: Dp, onNav: (Screen) -> Unit, onBack: () -> Unit) {
    val info = SMART_LISTS.first { it.first == id }
    var seed by remember(id) { mutableStateOf(System.nanoTime()) }
    val rev by UsageStats.rev
    // Số lần nghe đọc ở luồng chính (bản đồ của UsageStats không an toàn đa luồng); việc lọc/sắp xếp chạy nền.
    val seenRev by FirstSeen.rev
    val plays = remember(all, rev / 4, id) { IntArray(all.size) { UsageStats.plays(all[it].path) } }
    val list by produceState<List<Track>?>(null, all, id, seed, plays, seenRev) {
        value = null
        value = withContext(Dispatchers.Default) {
            val arr = Array(all.size) { i -> val t = all[i]; SmartLists.T(t.artist, t.album, t.no, t.path, t.ext, t.bits, t.sr, AddedDate.effective(FirstSeen.get(t.path), t.mtime), plays[i]) }
            SmartLists.compute(id, arr, seed).map { all[it] }
        }
    }
    val l = list
    val playReq = remember(id) { FocusRequester() }
    LaunchedEffect(id, l != null) { if (l != null) { delay(150); runCatching { playReq.requestFocus() } } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T(info.second, 24, serif = true, lines = 1)
        T(info.third + (if (l != null) " · ${l.size} bài" else ""), 14, C.Muted, lines = 2)
        if (id == SmartLists.ADDED) {
            val undated = remember(all, seenRev) { all.count { AddedDate.effective(FirstSeen.get(it.path), it.mtime) <= 0 } }
            if (undated > 0) T("$undated bài chưa có ngày thêm (nguồn từ xa có sẵn từ trước) nên không nằm trong danh sách này; vẫn có ở Thư viện.", 13, C.Muted, lines = 2)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Focusable({ onBack() }) { T("◀ Danh sách", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
            if (!l.isNullOrEmpty()) {
                Focusable({ Playback.play(l, 0, false); onNav(Screen.NOW) }, requester = playReq) { T("▶ Phát tất cả", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                Focusable({ Playback.playShuffled(l); onNav(Screen.NOW) }) { T("⤮ Xáo trộn", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                Focusable({ if (Playback.queue.value.isEmpty()) Playback.play(l, 0, false) else Playback.append(l) }) { T("＋ Hàng đợi", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
                Focusable({ TrackMenu.pickPlaylist.value = l }) { T("＋ Danh sách", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
            }
            if (id == SmartLists.RANDOM) Focusable({ seed = System.nanoTime() }) { T("🎲 Bốc lại", 15, C.Gold, Modifier.padding(12.dp, 6.dp)) }
        }
        when {
            l == null -> T("Đang tính…", 15, C.Muted)
            l.isEmpty() -> T(when (id) {
                SmartLists.ADDED -> "Chưa có bài nào có ngày thêm. Bài thêm vào thư viện từ giờ sẽ được xếp ở đây."
                SmartLists.TOP -> "Chưa có bài nào đã nghe. Nghe vài bài rồi quay lại."
                SmartLists.UNPLAYED -> "Bạn đã nghe hết mọi bài trong các nguồn đang hiện."
                SmartLists.DSD -> "Không có file DSD (DSF/DFF) trong các nguồn đang hiện."
                SmartLists.HIRES -> "Không có bài Hi-res trong các nguồn đang hiện."
                else -> "Chưa có bài nào."
            }, 16, C.Muted, lines = 2)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(spacing)) {
                itemsIndexed(l) { n, t -> TrackRow(n, t, t.path == cur?.path) { Playback.play(l, n, false); onNav(Screen.NOW) } }
            }
        }
    }
}
