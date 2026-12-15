package com.grape.play

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.net.URLEncoder

/** Lời bài hát người dùng đã lưu từ các bản trước (filesDir/userlyrics): chỉ ĐỌC; bản Music Edition không còn tìm lời trên mạng. Dùng được cả cho bài trên NAS/đám mây. */
object UserLyrics {
    private lateinit var dir: File
    fun init(ctx: Context) { if (!::dir.isInitialized) dir = File(ctx.applicationContext.filesDir, "userlyrics").apply { mkdirs() } }
    private fun file(t: Track): File { val k = t.path; return File(dir, "%08x%08x.txt".format(k.hashCode(), k.reversed().hashCode())) }
    fun get(t: Track): String? = if (!::dir.isInitialized) null else runCatching { file(t).takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
}

class CoverGroup(val key: String, val label: String, val artist: String, val rep: Track, val count: Int, val isFolder: Boolean)

object CoverTargets {
    fun groups(lib: List<Track>): List<CoverGroup> {
        val by = LinkedHashMap<String, MutableList<Track>>()
        for (t in lib) by.getOrPut(Covers.groupKey(t)) { ArrayList() }.add(t)
        return by.map { (k, l) ->
            val rep = l.first(); val folder = MediaQuery.unknown(rep.album) || rep.album.isBlank()
            val label = if (folder) (rep.dir.ifEmpty { rep.folder }.substringAfterLast('/').ifEmpty { rep.sourceName }) else rep.album
            CoverGroup(k, label, rep.albumArtist.ifBlank { rep.artist }, rep, l.size, folder)
        }
    }

    /** Nhóm CHƯA có ảnh bìa (không có ảnh người dùng, nhúng trong file, hay cover.jpg trong thư mục). Kiểm tra song song nhẹ, báo tiến độ, huỷ được. */
    suspend fun missing(lib: List<Track>, onProgress: (done: Int, total: Int, found: Int) -> Unit): List<CoverGroup> = withContext(Dispatchers.IO) {
        val gs = groups(lib)
        val sem = Semaphore(3); var done = 0; var found = 0
        val res = coroutineScope {
            gs.map { g ->
                async {
                    sem.withPermit {
                        val has = runCatching { Covers.get(g.rep) != null }.getOrDefault(true)   // lỗi đọc: coi như đã có, không đề xuất bừa
                        synchronized(this@CoverTargets) { done++; if (!has) found++; if (done % 10 == 0 || done == gs.size) onProgress(done, gs.size, found) }
                        if (has) null else g
                    }
                }
            }.awaitAll()
        }
        res.filterNotNull().sortedBy { TextFold.fold(it.label) }
    }
}

private fun s(vi: String, en: String) = if (Lang.en.value) en else vi

private fun thumb(bytes: ByteArray, target: Int): Bitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var sm = 1; while (o.outWidth / (sm * 2) >= target && o.outHeight / (sm * 2) >= target) sm *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sm })
}.getOrNull()

@Composable
private fun SearchField(q: String, onQ: (String) -> Unit, onGo: () -> Unit) {
    if (!Device.tv) {
        OutlinedTextField(q, onQ, singleLine = true, textStyle = TextStyle(color = C.Text, fontSize = 16.sp), modifier = Modifier.fillMaxWidth(),
            placeholder = { T(s("Sửa nội dung tìm (có dấu hoặc không dấu)", "Edit the search (with or without diacritics)"), 14, C.Muted) })
    } else if (q.isNotBlank()) T("“$q”", 15, C.Gold, lines = 2)
    Btn(s("🔍 Tìm lại", "🔍 Search again")) { onGo() }
}

/** Tìm và chọn ảnh bìa cho [rep] (đại diện của album/thư mục). Tự tìm khi mở; ảnh chỉ lưu sau khi người dùng bấm xác nhận. */
@Composable
private fun CoverPanel(g: CoverGroup, onSaved: () -> Unit) {
    val rep = g.rep; val label = g.label
    val scope = rememberCoroutineScope()
    val fileName = rep.path.substringAfterLast('/')
    val want = remember(rep.path) { CoverSearch.Want(rep.title, rep.artist, rep.album, fileName) }
    val alts = remember(rep.path) { MediaQuery.queries(rep.title, rep.artist, rep.album, fileName, true, 6) }
    var q by remember(rep.path) { mutableStateOf(alts.firstOrNull().orEmpty()) }
    var busy by remember(rep.path) { mutableStateOf(false) }
    var step by remember(rep.path) { mutableStateOf("") }
    var cands by remember(rep.path) { mutableStateOf<List<CoverSearch.Cand>?>(null) }
    var sel by remember(rep.path) { mutableStateOf<CoverSearch.Cand?>(null) }
    var msg by remember(rep.path) { mutableStateOf("") }
    var hasUser by remember(rep.path) { mutableStateOf(Covers.hasUser(rep)) }
    var savedAt by remember(rep.path) { mutableStateOf(0L) }   // >0: đang hiện kết quả đã lưu từ lần tìm trước (không cần mạng)
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(rep.path) { onDispose { job?.cancel() } }

    fun go() {
        if (busy) return
        busy = true; msg = ""; sel = null; cands = null; savedAt = 0L
        job = scope.launch {
            try {
                // Câu người dùng sửa được ưu tiên, rồi các câu dựng sẵn (có dấu + không dấu)
                val qs = (listOf(q.trim()) + alts + MediaQuery.queries("", "", "", q, true, 2)).filter { it.length >= 2 }.distinct().take(6)
                val r = CoverSearch.search(want, qs) { step = it }
                cands = r
                withContext(Dispatchers.IO) { CoverCache.saveSearch(g, q.trim(), r) }
                if (r.isEmpty()) msg = s("Không tìm thấy ảnh phù hợp ở 3 nguồn. Thử sửa nội dung tìm (bỏ dấu, chỉ tên album…).", "No suitable image in the 3 sources. Try editing the search (no diacritics, album name only…).")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { msg = "✗ " + errText(e) }
            finally { busy = false }
        }
    }
    LaunchedEffect(rep.path) {
        val e = withContext(Dispatchers.IO) { CoverCache.get(g.key) }
        if (e != null && e.cands.isNotEmpty()) { cands = e.cands; savedAt = e.at; if (e.query.isNotBlank()) q = e.query } else go()
    }
    fun pick(c: CoverSearch.Cand) {
        if (!c.cached) { sel = c; return }
        if (busy) return
        busy = true; msg = ""; step = s("Đang tải ảnh đầy đủ…", "Downloading the full image…")
        job = scope.launch {
            try {
                val f = withContext(Dispatchers.IO) { CoverCache.fetchFull(c) }
                if (f != null) sel = f else msg = s("Không tải được ảnh (cần mạng). Thử lại hoặc bấm “Tìm lại”.", "Could not download the image (network needed). Try again or press “Search again”.")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { msg = "✗ " + errText(e) } finally { busy = false }
        }
    }

    T(label, 18, C.Text, bold = true, lines = 2)
    T(listOf(rep.artist, rep.album).filter { !MediaQuery.unknown(it) }.joinToString(" · "), 13, C.Muted, lines = 2)
    T(s("Tên bài/nghệ sĩ/album được gửi tới Deezer, iTunes và MusicBrainz để tìm ảnh (không dùng AI, không gửi thư viện). Ảnh chỉ được lưu trong app khi bạn xác nhận, không ghi vào file nhạc.",
        "Title/artist/album names are sent to Deezer, iTunes and MusicBrainz to find images (no AI, no library upload). An image is saved inside the app only after you confirm; music files are never changed."), 12, C.Muted, lines = 6)
    SearchField(q, { q = it }) { go() }
    if (savedAt > 0 && !busy) T(s("💾 Kết quả đã lưu lúc ", "💾 Saved results from ") + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(savedAt)) + s(" — không cần tìm lại. Bấm “Tìm lại” để tìm mới.", " — no need to search again. Press “Search again” for a fresh search."), 13, C.Gold, lines = 3)
    if (busy) T(step.ifEmpty { s("Đang tìm…", "Searching…") }, 14, C.Gold, lines = 2)
    if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 4)

    val chosen = sel
    if (chosen != null) {
        val bmp = remember(chosen.url) { Covers.preview(chosen.bytes) }
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.size(230.dp).clip(RoundedCornerShape(8.dp)))
        T("${chosen.label} · ${chosen.w}×${chosen.h} px · ${chosen.kb} KB" + (if (chosen.square) s(" · vuông", " · square") else ""), 14, bold = true, lines = 3)
        if (chosen.title.isNotBlank()) T(s("Nguồn ghi: ", "Source lists: ") + chosen.title, 13, C.Muted, lines = 3)
        Btn(s("✓ Dùng ảnh này", "✓ Use this image")) {
            msg = if (Covers.setUser(rep, chosen.bytes)) { hasUser = true; sel = null; cands = null; CoverCache.done(g.key); onSaved(); s("Đã lưu ✓ — ảnh hiện khi bài/album được vẽ lại.", "Saved ✓ — shown when the track/album is redrawn.") } else s("✗ Không lưu được ảnh.", "✗ Could not save the image.")
        }
        Btn(s("✕ Không dùng ảnh này", "✕ Not this one")) { sel = null }
    }
    cands?.takeIf { it.isNotEmpty() }?.let { list ->
        T(s("Chọn một ảnh để xem trước (${list.size} ảnh, xếp theo độ khớp rồi độ phân giải):", "Pick an image to preview (${list.size}, ordered by match then resolution):"), 13, C.Muted, lines = 2)
        list.forEach { c ->
            Focusable({ pick(c) }, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp), selected = sel === c) {
                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val tb = remember(c.url) { thumb(c.bytes, 160) }
                    if (tb != null) Image(tb.asImageBitmap(), null, Modifier.size(72.dp).clip(RoundedCornerShape(6.dp)))
                    Column(Modifier.weight(1f)) {
                        T("${c.label}", 14, C.Gold, bold = true, lines = 1)
                        T("${c.w}×${c.h} px · ${c.kb} KB · " + s("khớp ${c.score}%", "match ${c.score}%"), 13, C.Text, lines = 1)
                        T(c.title.ifBlank { "—" }, 12, C.Muted, lines = 2)
                    }
                }
            }
        }
    }
    if (!busy && cands != null && savedAt > 0) Btn(s("🗑 Xoá kết quả đã lưu của mục này", "🗑 Delete the saved results for this item")) { CoverCache.forget(g.key); cands = null; sel = null; savedAt = 0L; msg = s("Đã xoá kết quả đã lưu.", "Saved results deleted.") }
    if (hasUser && !busy) Btn(s("↩ Bỏ ảnh đã chọn, quay về ảnh gốc", "↩ Remove chosen image, back to original")) { Covers.clearUser(rep); hasUser = false; msg = s("Đã bỏ ảnh đã chọn.", "Chosen image removed.") }
}

@Composable
private fun MissingPage(lib: List<Track>, groups: androidx.compose.runtime.snapshots.SnapshotStateList<CoverGroup>, scanned: MutableState<Boolean>, open: (CoverGroup) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var prog by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    LaunchedEffect(Unit) {
        if (!scanned.value && groups.isEmpty() && CoverCache.hasMissing()) {
            val r = withContext(Dispatchers.IO) { CoverCache.restoreMissing(lib) }
            if (r.isNotEmpty()) {
                groups.addAll(r); scanned.value = true
                prog = s("Kết quả quét lần trước (", "Result of the previous scan (") + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(CoverCache.scannedAt())) +
                    s("): ${r.size} album/thư mục chưa có ảnh bìa. Bấm “Quét lại” để cập nhật.", "): ${r.size} albums/folders without a cover. Press “Scan again” to refresh.")
            }
        }
    }
    T(s("App kiểm tra từng album (hoặc thư mục không có album) xem đã có ảnh bìa chưa: ảnh người dùng chọn, ảnh nhúng trong file, hoặc cover/folder/front.jpg cùng thư mục. Bài trên NAS/đám mây có thể mất một lúc.",
        "The app checks each album (or folder without an album) for a cover: your chosen image, an embedded picture, or cover/folder/front.jpg beside the files. NAS/cloud tracks can take a while."), 13, C.Muted, lines = 6)
    if (!busy) Btn(if (scanned.value) s("🔄 Quét lại album thiếu ảnh bìa", "🔄 Scan again for missing covers") else s("🔎 Quét album/thư mục chưa có ảnh bìa", "🔎 Scan for albums/folders without a cover")) {
        busy = true; prog = ""; groups.clear()
        job = scope.launch {
            try {
                val r = CoverTargets.missing(lib) { d, n, f -> prog = s("Đã kiểm tra $d/$n · thiếu ảnh: $f", "Checked $d/$n · missing: $f") }
                groups.addAll(r); scanned.value = true
                withContext(Dispatchers.IO) { CoverCache.saveMissing(r) }
                prog = if (r.isEmpty()) s("Mọi album/thư mục đều đã có ảnh bìa ✓", "Every album/folder already has a cover ✓") else s("Có ${r.size} album/thư mục chưa có ảnh bìa.", "${r.size} albums/folders have no cover.")
            } catch (e: CancellationException) { prog = s("Đã dừng", "Stopped") }
            catch (e: Exception) { prog = "✗ " + errText(e) }
            finally { busy = false }
        }
    } else Btn(s("■ Dừng", "■ Stop")) { job?.cancel() }
    val todo = groups.count { !CoverCache.searched(it.key) }
    if (!busy && todo > 0) Btn(s("⏩ Tìm trước ảnh cho $todo mục chưa tìm (xem lại sau)", "⏩ Pre-search covers for $todo items not searched yet (review later)")) {
        busy = true
        job = scope.launch {
            var n = 0; var withImg = 0
            try {
                for (g in groups.toList()) {
                    if (CoverCache.searched(g.key)) continue
                    n++
                    prog = s("Đang tìm $n/$todo: ${g.label}", "Searching $n/$todo: ${g.label}")
                    val rep = g.rep
                    val fn = rep.path.substringAfterLast('/')
                    val alts = MediaQuery.queries(rep.title, rep.artist, rep.album, fn, true, 6)
                    val r = runCatching { CoverSearch.search(CoverSearch.Want(rep.title, rep.artist, rep.album, fn), alts.filter { it.length >= 2 }.take(6)) }.getOrNull() ?: continue
                    withContext(Dispatchers.IO) { CoverCache.saveSearch(g, alts.firstOrNull().orEmpty(), r) }
                    if (r.isNotEmpty()) withImg++
                }
                prog = s("Xong: $withImg/$n mục có ảnh đề xuất. Xem ở “Đã tìm, chưa cập nhật ảnh bìa”.", "Done: $withImg/$n items have suggested covers. See “Searched, cover not applied”.")
            } catch (e: CancellationException) { prog = s("Đã dừng sau $n mục (kết quả đã tìm vẫn được lưu).", "Stopped after $n items (results found so far are kept).") }
            finally { busy = false }
        }
    }
    if (prog.isNotEmpty()) T(prog, 14, C.Gold, lines = 2)
    groups.toList().forEach { g ->
        Btn("🖼 ${g.label}" + (if (g.artist.isNotBlank() && !MediaQuery.unknown(g.artist)) " — ${g.artist}" else "") + s(" · ${g.count} bài", " · ${g.count} tracks") + (if (g.isFolder) s(" · thư mục", " · folder") else "") +
            CoverCache.savedCount(g.key).let { n -> if (n > 0) s(" · 💾 $n ảnh đã lưu", " · 💾 $n saved") else if (CoverCache.searched(g.key) && CoverCache.get(g.key)?.at.let { it != null && it > 0 }) s(" · đã tìm, chưa thấy ảnh", " · searched, nothing found") else "" }) { open(g) }
    }
}

/** Các album/thư mục đã tìm ảnh bìa (kết quả được lưu) nhưng chưa cập nhật: chọn ảnh bất cứ lúc nào mà không phải tìm lại. */
@Composable
private fun PendingPage(lib: List<Track>, open: (CoverGroup) -> Unit) {
    var rev by remember { mutableStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    val list = remember(rev) { CoverCache.pending() }
    T(s("Mỗi lần tìm ảnh bìa, kết quả (nguồn, kích thước, độ khớp và ảnh xem trước) được lưu trong app. Chọn một mục để xem lại và bấm “Dùng ảnh này” — không phải tìm lại. Ảnh đầy đủ chỉ được tải khi bạn chọn.",
        "Every cover search keeps its results (source, size, match and a preview) inside the app. Pick an item to review it and press “Use this image” — no new search needed. The full image is downloaded only when you choose it."), 13, C.Muted, lines = 6)
    if (list.isEmpty()) { T(s("Chưa có kết quả tìm nào được lưu (hoặc tất cả đã được cập nhật).", "No saved search results (or all of them have been applied)."), 15, C.Gold, lines = 3); return }
    list.forEach { e ->
        val g = CoverCache.group(e, lib) ?: return@forEach
        Btn("🖼 ${g.label}" + (if (g.artist.isNotBlank() && !MediaQuery.unknown(g.artist)) " — ${g.artist}" else "") + s(" · ${e.cands.size} ảnh đã lưu", " · ${e.cands.size} saved") +
            " · " + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(e.at))) { open(g) }
    }
    Btn(if (confirm) s("Bấm lần nữa để xoá tất cả kết quả đã lưu", "Press again to delete all saved results") else s("🗑 Xoá tất cả kết quả đã lưu", "🗑 Delete all saved results")) {
        if (confirm) { CoverCache.clearSearches(); confirm = false; rev++ } else confirm = true
    }
}

/** Hộp thoại "Ảnh bìa" — không dùng AI. */
/** Thẻ menu: bấm/chọn ở bất kỳ chỗ nào trên thẻ (không còn nút "Mở" riêng). */
@Composable
private fun MenuCard(onOpen: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Focusable(onOpen, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().then(Modifier.background(C.Inset)).padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }

@Composable
fun MediaToolsDialog(onClose: () -> Unit) {
    val rawTracks by Library.tracks.collectAsState()
    val hidden by SourceVisibility.hidden
    val lib = remember(rawTracks, hidden) { if (hidden.isEmpty()) rawTracks else rawTracks.filter { it.src !in hidden } }
    val queue by Playback.queue.collectAsState()
    val idx by Playback.index.collectAsState()
    val cur = queue.getOrNull(idx)
    var page by remember { mutableStateOf(Overlay.mediaStart) }
    var group by remember { mutableStateOf<CoverGroup?>(null) }
    var groupFrom by remember { mutableStateOf("missing") }
    val missing = remember { mutableStateListOf<CoverGroup>() }
    val scanned = remember { mutableStateOf(false) }
    fun close() { Overlay.mediaStart = "menu"; onClose() }
    val goMenu = { page = "menu" }
    when (page) {
        "now" -> DialogFrame(s("Ảnh bìa bài đang phát", "Cover for the current track"), s("Menu", "Menu"), goMenu, ::close) {
            if (cur == null) T(s("Chưa có bài nào đang phát.", "Nothing is playing."), 15, C.Muted)
            else CoverPanel(CoverTargets.groups(listOf(cur)).first()) { missing.removeAll { it.key == Covers.groupKey(cur) } }
        }
        "missing" -> DialogFrame(s("Album chưa có ảnh bìa", "Albums without a cover"), s("Menu", "Menu"), goMenu, ::close) { MissingPage(lib, missing, scanned) { group = it; groupFrom = "missing"; page = "group" } }
        "pending" -> DialogFrame(s("Đã tìm, chưa cập nhật ảnh bìa", "Searched, cover not applied"), s("Menu", "Menu"), goMenu, ::close) { PendingPage(lib) { group = it; groupFrom = "pending"; page = "group" } }
        "group" -> DialogFrame(s("Chọn ảnh bìa", "Pick a cover"), s("Danh sách", "List"), { page = groupFrom }, ::close) {
            val g = group
            if (g != null) CoverPanel(g) { missing.removeAll { it.key == g.key } }
        }
        else -> DialogFrame(s("Ảnh bìa", "Cover art"), null, goMenu, ::close) {
            T(s("Các công cụ này KHÔNG dùng AI và không cần khoá. Mọi thay đổi chỉ lưu trong app, không ghi vào file nhạc, và chỉ xảy ra sau khi bạn xác nhận.", "These tools do NOT use AI and need no key. Changes are stored inside the app only, never in your music files, and only after you confirm."), 13, C.Muted, lines = 4)
            MenuCard({ page = "now" }) {
                T(s("🖼 Ảnh bìa bài đang phát", "🖼 Cover of the current track"), 16, C.Text, bold = true, lines = 2)
                T(s("Tìm ảnh ở Deezer, iTunes, MusicBrainz — hiện nguồn và kích cỡ để bạn chọn.", "Searches Deezer, iTunes, MusicBrainz — shows source and size so you can choose."), 13, lines = 3)
            }
            MenuCard({ page = "missing" }) {
                T(s("🔎 Album/thư mục chưa có ảnh bìa", "🔎 Albums/folders without a cover"), 16, C.Text, bold = true, lines = 2)
                T(s("Tự lọc những album chưa có ảnh rồi đề xuất ảnh theo tên bài, nghệ sĩ, album, tên file (có dấu và không dấu).", "Finds albums without a cover and suggests images from title, artist, album and file name (with and without diacritics)."), 13, lines = 4)
            }
            MenuCard({ page = "pending" }) {
                val pn = CoverCache.pendingCount()
                T(s("💾 Đã tìm, chưa cập nhật ảnh bìa ($pn)", "💾 Searched, cover not applied ($pn)"), 16, C.Text, bold = true, lines = 2)
                T(s("Xem lại kết quả các lần tìm trước và chọn ảnh bổ sung về sau, không cần tìm lại.", "Review the results of earlier searches and pick covers later, without searching again."), 13, lines = 3)
            }
        }
    }
}

/** Thẻ trong Cài đặt. */
@Composable
fun MediaCard() {
    Card {
        T(Lang.tr("ẢNH BÌA"), 13, C.Muted, spaced = true)
        T(s("Tìm ảnh bìa (có nguồn và kích cỡ) và lọc album chưa có ảnh.", "Find cover art (with source and size), and list albums without a cover."), 15, C.Muted, lines = 3)
        Focusable({ Overlay.mediaStart = "menu"; Overlay.media.value = true }) { T(s("🖼 Mở công cụ", "🖼 Open tools"), 16, C.Gold, Modifier.padding(14.dp, 7.dp), bold = true) }
    }
}
