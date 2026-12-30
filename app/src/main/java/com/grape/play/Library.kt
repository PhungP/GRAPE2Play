package com.grape.play

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadataRetriever as MMR
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

object Library {
    /** Tăng khi thêm trường metadata mới → bản ghi trong cache cũ được đọc lại một lần (nếu đọc lỗi vẫn giữ thẻ cũ). */
    const val META_VER = 3   // 3: đọc thẻ WAV
    val tracks = MutableStateFlow<List<Track>>(emptyList())
    val scanning = MutableStateFlow(false)
    /** true khi cache của mọi nguồn đã được nạp (trước khi quét lại) — để khôi phục hàng đợi đã lưu. */
    val cacheLoaded = MutableStateFlow(false)
    val status = MutableStateFlow("")
    /** Số bài FTP/FTPS đã biết (tên/size) nhưng chưa đọc thẻ nhạc: Album/Nghệ sĩ/Thể loại/Tìm kiếm chưa đầy đủ cho tới khi mở thư mục chứa chúng. */
    val pendingMeta = MutableStateFlow(0)
    /** Tác vụ nền của thư viện (quét, mở thư mục, đọc thẻ) lỗi bất ngờ thì GHI LOG chứ không làm sập app (trước đây một ngoại lệ lọt ra khỏi launch là app đóng đột ngột). */
    private val bgFail = CoroutineExceptionHandler { _, e -> runCatching { AppLog.e("Library", "tác vụ nền lỗi, bỏ qua: ${e.javaClass.simpleName}: ${e.message}", e) } }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + bgFail)
    private val lists = HashMap<String, List<Track>>()
    private val active = AtomicInteger(0)
    private val localBusy = AtomicBoolean(false)
    /** Điều phối quét: một lần quét/nguồn, hủy theo thế hệ, khoá xác nhận kết quả/xoá nguồn (xem [ScanGuard]). */
    private val guard = ScanGuard()
    /** Dừng lần quét NAS/DLNA/đám mây đang chạy (giữ lại những gì đã tìm được). */
    fun cancelScan() { guard.cancelAll() }

    private fun begin() { active.incrementAndGet(); scanning.value = true }
    private fun end() { if (active.decrementAndGet() <= 0) scanning.value = false }
    /** Gộp các nguồn thành một danh sách (một lần cấp phát đúng kích thước) rồi áp sửa tag. Gọi trong khoá. */
    private fun rebuild() {
        var n = 0; for (v in lists.values) n += v.size
        val all = ArrayList<Track>(n); for (v in lists.values) all.addAll(v)
        everything = all
        tracks.value = TagFix.apply(withoutOfflineVolumes(all))
        pendingMeta.value = FolderReconcile.pendingFtp(all, META_VER)
        if (cacheLoaded.value) FirstSeen.observe(all)
    }
    /** Toàn bộ bài đã biết kể cả bài của ổ USB đang rút ra (để ghi nhận ngày thêm và giữ cache; không hiện trong thư viện). */
    @Volatile private var everything: List<Track> = emptyList()

    /**
     * Bài nằm trên ổ ngoài (USB/thẻ nhớ) hiện KHÔNG có mặt thì không hiện trong thư viện: bấm vào cũng không phát được ("ổ ảo").
     * Bài vẫn được giữ trong cache nên cắm lại ổ là hiện lại ngay, không mất dữ liệu. Bộ nhớ trong, NAS, DLNA, đám mây luôn hiện.
     */
    private fun withoutOfflineVolumes(all: List<Track>): List<Track> {
        val online = HashMap<String, Boolean>()
        var any = false
        for (t in all) if (isRemovablePath(t.path)) { any = true; break }
        if (!any) return all
        val out = ArrayList<Track>(all.size)
        for (t in all) {
            if (!isRemovablePath(t.path)) { out.add(t); continue }
            val root = localRoot(t.path) ?: run { out.add(t); null } ?: continue
            if (online.getOrPut(root) { File(root).list() != null }) out.add(t)
        }
        return out
    }
    private fun isRemovablePath(p: String) = p.startsWith("/storage/") && !p.startsWith("/storage/emulated/")

    private var storageWatch = false
    /** Cắm/rút USB khi app đang chạy: cắm → quét lại bộ nhớ; rút → ẩn ngay bài của ổ đó (xem [withoutOfflineVolumes]). */
    @Synchronized fun watchStorage(ctx: Context) {
        if (storageWatch) return; storageWatch = true
        val app = ctx.applicationContext
        val f = IntentFilter().apply {
            listOf(Intent.ACTION_MEDIA_MOUNTED, Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_EJECT, Intent.ACTION_MEDIA_REMOVED, Intent.ACTION_MEDIA_BAD_REMOVAL).forEach { addAction(it) }
            addDataScheme("file")
        }
        runCatching {
            app.registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    val mounted = i.action == Intent.ACTION_MEDIA_MOUNTED
                    scope.launch { delay(1500); StorageVolumes.refresh(app); if (mounted) rescanLocal(app) else reapply() }   // chờ hệ thống gỡ thư mục của ổ rồi mới lọc lại
                }
            }, f)
        }
    }
    @Synchronized private fun publish(id: String, l: List<Track>) { if (lists[id] === l) return; lists[id] = l; rebuild() }
    @Synchronized private fun drop(id: String) { lists.remove(id); rebuild() }
    /** Áp lại các sửa tên nghệ sĩ/album (hoặc hoàn tác) lên toàn thư viện. */
    @Synchronized fun reapply() { rebuild() }
    @Synchronized private fun cached(id: String): List<Track> = lists[id].orEmpty()
    private fun cacheFile(ctx: Context, id: String) = File(ctx.filesDir, if (id == "local") "library_v4.json" else "src_$id.json")
    private fun bakFile(f: File) = File(f.path + ".bak")

    /** Đọc cache; nếu file chính hỏng/thiếu thì thử bản sao lưu .bak. Trả null nếu không có gì dùng được. */
    private fun readCache(ctx: Context, id: String): List<Track>? {
        val f = cacheFile(ctx, id)
        for (c in listOf(f, bakFile(f))) {
            if (!c.exists()) continue
            val r = runCatching { fromJson(c.readText()) }
            if (r.isSuccess) { if (c !== f) AppLog.i("Library", "cache $id: dùng bản sao lưu"); return r.getOrNull() }
            AppLog.i("Library", "cache $id (${c.name}) không đọc được: ${r.exceptionOrNull()?.message}")
        }
        return null
    }

    /** Ghi cache an toàn: ghi file tạm → sao lưu bản cũ (.bak) → đổi tên. Không bao giờ làm hỏng bản cũ nếu ghi dở. */
    private fun writeCache(ctx: Context, id: String, l: List<Track>) {
        val f = cacheFile(ctx, id); val tmp = File(f.path + ".tmp")
        try {
            tmp.writeText(toJson(l))
            if (f.exists()) runCatching { f.copyTo(bakFile(f), overwrite = true) }
            if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            AppLog.i("Library", "không ghi được cache $id: ${e.message}")
        }
    }


    /**
     * File bị di chuyển/đổi tên: bài cũ biến mất và đúng một bài mới xuất hiện với cùng kích thước, thời lượng, tên, nghệ sĩ, album
     * → chuyển Yêu thích / Gần đây / thống kê nghe sang đường dẫn mới. Mơ hồ (nhiều ứng viên) thì không làm gì. Không xóa gì cả.
     */
    private fun relink(old: Collection<Track>, fresh: List<Track>) {
        val newPaths = fresh.mapTo(HashSet()) { it.path }; val oldPaths = old.mapTo(HashSet()) { it.path }
        val gone = old.filter { it.path !in newPaths && it.size > 0 }
        val added = fresh.filter { it.path !in oldPaths && it.size > 0 }
        if (gone.isEmpty() || added.isEmpty()) return
        fun key(t: Track) = "${t.size}|${t.durationMs / 1000}|${t.title.lowercase()}|${t.artist.lowercase()}|${t.album.lowercase()}"
        val g = gone.groupBy(::key); val a = added.groupBy(::key)
        val map = HashMap<String, String>()
        for ((k, gl) in g) { val al = a[k] ?: continue; if (gl.size == 1 && al.size == 1) map[gl[0].path] = al[0].path }
        if (map.isEmpty()) return
        Favorites.remap(map); Recents.remap(map); UsageStats.remap(map); UserPlaylists.remap(map); PlayHistory.remap(map)
        AppLog.i("Library", "đã nối lại ${map.size} bài bị di chuyển/đổi tên")
    }

    /** Báo cáo nhóm bài có vẻ trùng (cùng tên + nghệ sĩ + album + thời lượng làm tròn giây). Chỉ để xem — không xóa, không gộp. */
    fun duplicateGroups(): List<List<Track>> =
        tracks.value.filter { it.durationMs > 0 }
            .groupBy { "${it.title.trim().lowercase()}|${it.artist.trim().lowercase()}|${it.album.trim().lowercase()}|${it.durationMs / 1000}" }
            .values.filter { g -> g.size > 1 && g.map { it.path }.distinct().size > 1 }

    /** Dò mọi ổ đọc được: bộ nhớ trong, thư mục app trên từng ổ (cách chuẩn để thấy USB), và thư mục gốc của từng ổ trong thư mục storage. */
    private fun roots(ctx: Context): List<File> {
        val r = LinkedHashMap<String, File>()
        fun add(f: File?) { if (f != null) r.putIfAbsent(f.path, f) }
        add(Environment.getExternalStorageDirectory())
        runCatching {
            ctx.getExternalFilesDirs(null).filterNotNull().forEach { d ->
                val i = d.path.indexOf("/Android/"); if (i > 0) add(File(d.path.substring(0, i)))
            }
        }
        File("/storage").listFiles()?.forEach { if (it.name != "self" && it.name != "emulated" && it.isDirectory) add(it) }
        return r.values.toList()
    }
    private fun rootLabel(f: File) = if (f.path.startsWith("/storage/emulated") || f.path.startsWith("/sdcard")) (if (Device.tv) "TV" else "Bộ nhớ máy") else StorageVolumes.label(f.path)

    /** Trạng thái quét từng thư mục của nguồn FTP/FTPS (file phụ, không đổi định dạng cache bài hát). */
    @Volatile private var fstore: FolderStateStore? = null
    fun folderStore(ctx: Context): FolderStateStore = fstore ?: synchronized(this) { fstore ?: FolderStateStore(ctx.applicationContext.filesDir).also { fstore = it } }

    private val cacheMutex = Mutex()
    private val startup = StartupScan()

    /** Nạp cache của mọi nguồn đúng một lần (an toàn khi gọi đồng thời từ LibraryProvider và Activity). */
    private suspend fun ensureCacheLoaded(ctx: Context, includeLocal: Boolean = true) {
        cacheMutex.withLock {
            if (cacheLoaded.value) return
            withContext(Dispatchers.IO) {
                StorageVolumes.refresh(ctx)
                for (id in (if (includeLocal) listOf("local") else emptyList()) + SourceStore.list.value.map { it.id }) {
                    readCache(ctx, id)?.let { publish(id, it) }
                    if (SourceStore.get(id)?.let { it.type == "ftp" || it.lazyScan } == true) folderStore(ctx).load(id)
                }
                cacheLoaded.value = true
                FirstSeen.observe(everything)   // bài trong cache = "có sẵn" lúc nâng cấp; bài quét thêm sau đó mới có ngày thật
            }
        }
    }

    /** Chỉ nạp cache (không quét) — dành cho LibraryProvider khi tiến trình vừa được launcher đánh thức. */
    suspend fun loadCacheOnly(ctx: Context, includeLocal: Boolean = true) = ensureCacheLoaded(ctx, includeLocal)
    /** Nạp cache nguồn từ xa (NAS/đám mây) ngay khi mở app, KHÔNG phụ thuộc quyền bộ nhớ; cache bộ nhớ máy chỉ nạp khi đã có quyền. */
    fun restoreCacheAsync(ctx: Context, hasStoragePermission: Boolean) { val app = ctx.applicationContext; scope.launch { loadCacheOnly(app, hasStoragePermission) } }

    /** Nạp cache (nếu chưa) rồi quét lại bộ nhớ TV/USB. Nguồn NAS chỉ quét khi người dùng bấm. */
    suspend fun load(ctx: Context) {
        ensureCacheLoaded(ctx)
        // Vừa quét xong cách đây ít phút và đã có bài: không quét lại cả bộ nhớ lúc mở app (trước đây chạy lại 17–36 giây mỗi lần mở). "Quét lại"/cắm USB vẫn quét ngay.
        val last = ctx.getSharedPreferences("scanmeta", Context.MODE_PRIVATE).getLong("localDone", 0L)
        val vc = ctx.getSharedPreferences("scanmeta", Context.MODE_PRIVATE).getLong("localDoneApp", 0L)
        if (vc == appVersion(ctx) && !StartupScan.localRescanDue(last, System.currentTimeMillis(), cached("local").size, LOCAL_FRESH_MS)) { AppLog.i("Library", "quét khởi động: bỏ qua — lần quét bộ nhớ đầy đủ gần nhất còn mới"); return }
        rescanLocal(ctx)
    }
    private const val LOCAL_FRESH_MS = 24 * 60 * 60_000L   // thay đổi hằng ngày do [applyLocalChanges] lo; quét cả bộ nhớ chỉ để rà lại

    /**
     * Quét khởi động: gọi mỗi lần Activity khởi tạo; chỉ chạy đúng một lần mỗi tiến trình, KỂ CẢ khi cache đã được nạp trước (xem [StartupScan]).
     * Chạy trên scope của Library (IO, sống lâu hơn Activity) nên không chặn UI và không bị huỷ khi Activity bị tạo lại; lỗi/huỷ giữa chừng cho phép thử lại lần sau.
     */
    fun startupScanAsync(ctx: Context) {
        if (!startup.tryBegin()) return
        val app = ctx.applicationContext
        scope.launch {
            var completed = false
            try { load(app); completed = true } finally { startup.finished(completed) }
        }
    }

    private val localPending = AtomicBoolean(false)

    suspend fun rescanLocal(ctx: Context) = withContext(Dispatchers.IO) {
        if (!localBusy.compareAndSet(false, true)) { localPending.set(true); return@withContext } // yêu cầu quét lại được xếp hàng
        val job = coroutineContext[Job]
        val ep = guard.epoch()      // hủy theo thế hệ: yêu cầu hủy sau thời điểm này dừng cả vòng quét lại đang xếp hàng
        val active = { job?.isActive != false && !guard.cancelledSince(ep) }
        try {
            do { localPending.set(false); scanLocalOnce(ctx, active) } while (localPending.get() && active())
        } finally { localBusy.set(false) }
    }

    private fun appVersion(ctx: Context): Long = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)

    /**
     * Cập nhật bộ nhớ máy/USB theo danh sách nhạc của Android, không duyệt cả bộ nhớ: chỉ đọc file mới/đã đổi, bỏ bài có file đã xoá.
     * Trả false nếu đang quét đầy đủ (người gọi thử lại sau).
     */
    suspend fun applyLocalChanges(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        if (!localBusy.compareAndSet(false, true)) return@withContext false
        try {
            val old = cached("local")
            if (old.isEmpty()) return@withContext true   // chưa có thư viện: để lần quét đầy đủ đầu tiên lo
            val oldBy = old.associateBy { it.path }
            val indexed = HashSet<String>()
            val updates = LinkedHashMap<String, Track>()
            var added = 0
            @Suppress("DEPRECATION") val cols = arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.DATE_MODIFIED)
            val cursor = ctx.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, null, null, null) ?: return@withContext true
            cursor.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    indexed.add(path)
                    val o = oldBy[path]
                    if (!LibraryDelta.maybeChanged(o?.size, o?.mtime ?: 0L, c.getLong(1), c.getLong(2))) continue
                    val f = File(path)
                    if (!LibraryDelta.visible(path) || !isAudioName(f.name) || !f.isFile) continue
                    val size = f.length(); val mt = f.lastModified()
                    if (o != null && o.size == size && o.mtime == mt) continue
                    val disp = Recycle.displayDir(path)
                    val n = readMeta(path, "local", disp).let { if (disp.isNotEmpty()) it.copy(dir = disp) else it }
                    updates[path] = if (o != null && n.durationMs == 0L && o.durationMs > 0L) o.copy(size = size, mtime = mt) else n.copy(size = size, mtime = mt)
                    if (o == null) added++
                }
            }
            val online = HashMap<String, Boolean>()
            val gone = old.filter { t ->
                t.path !in indexed && !File(t.path).exists() &&
                    LibraryDelta.volumeRoot(t.path)?.let { r -> online.getOrPut(r) { File(r).list() != null } } == true
            }.mapTo(HashSet()) { it.path }
            if (updates.isEmpty() && gone.isEmpty()) return@withContext true
            val items = old.filter { it.path !in gone }.map { updates[it.path] ?: it } + updates.values.filter { it.path !in oldBy }
            publish("local", items)
            writeCache(ctx, "local", items)
            runCatching { relink(old, items) }.onFailure { AppLog.i("Library", "relink lỗi: ${it.message}") }
            val note = "thêm $added bài · đổi ${updates.size - added} · bỏ ${gone.size}"
            AppLog.i("Library", "tự cập nhật bộ nhớ: $note")
            status.value = "Đã cập nhật thư viện: $note"
            true
        } finally {
            localBusy.set(false)
            if (localPending.getAndSet(false)) scope.launch { rescanLocal(ctx.applicationContext) }   // yêu cầu quét đến trong lúc này
        }
    }

    private fun storageGranted(ctx: Context): Boolean {
        val p = if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO else android.Manifest.permission.READ_EXTERNAL_STORAGE
        return ctx.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    /** Dừng quét cục bộ giữa chừng (nhánh walk/đọc thẻ) — chỉ để thoát vòng lặp, không phải lỗi. */
    private class ScanCancelled : RuntimeException()

    /** Thông tin quét của MỘT ổ: để đánh giá độ tin cậy riêng từng ổ ([ScanPolicy.judgeRoot]). */
    private class RootScan(val root: File, val readable: Boolean) { var errors = 0; var found = 0 }

    private fun scanLocalOnce(ctx: Context, active: () -> Boolean) {
        begin()
        StorageVolumes.refresh(ctx)
        val rep = ScanResult.Report("local", System.currentTimeMillis())
        val oldList = cached("local")
        val mx = ScanMetrics("local"); val tTotal = System.nanoTime()     // B-0: chỉ ĐO (nhật ký), không đổi hành vi quét
        fun usedMem() = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        try {
            status.value = if (Device.tv) "Đang quét bộ nhớ TV & USB…" else "Đang quét bộ nhớ máy & thẻ nhớ…"
            val old = oldList.associateBy { it.path }
            val view = IncrementalView(oldList, { it.path }, 1000L, System.currentTimeMillis())
            val out = ArrayList<Track>()
            val report = ArrayList<String>()
            val rs = roots(ctx)
            val seen = HashSet<String>()
            val infos = ArrayList<RootScan>()
            var reread = 0; var failedRead = 0
            scan@ for (root in rs) {
                if (!active()) { rep.cancelled = true; break }
                val readable = root.listFiles() != null
                val info = RootScan(root, readable); infos += info
                if (!readable) { info.errors++; rep.unreadable(root.path + "/") }
                val tWalk = System.nanoTime()
                val files = if (!readable) emptyList() else root.walkTopDown()
                    .onEnter { d -> !d.name.startsWith(".") && d.name != "Android" && d.name != "LOST.DIR" }
                    .onFail { f, _ -> info.errors++; rep.unreadable(f.path + "/") }       // thư mục con không đọc được: KHÔNG coi bài trong đó là đã xoá
                    .takeWhile { active() }
                    .filter { isAudioName(it.name) && it.isFile }.toList()
                mx.traversalDiscoveryNs += System.nanoTime() - tWalk; mx.samplePeak(usedMem())
                info.found = files.size; mx.totalFiles += files.size; mx.supportedFiles += files.size
                report += "${rootLabel(root)}: " + if (!readable) "không đọc được" else "${files.size}"
                for (f in files) {
                    if (!active()) { rep.cancelled = true; break@scan }
                    if (!seen.add(f.path)) continue
                    val tStat = System.nanoTime()
                    val size = f.length(); val mt = f.lastModified()
                    val o = old[f.path]
                    mx.cacheCompareNs += System.nanoTime() - tStat
                    val t = when {
                        o != null && o.ver >= META_VER && o.mtime == mt && o.size == size -> { mx.cacheHit++; mx.unchangedFiles++; o }  // không đổi và đã có thẻ đầy đủ: giữ nguyên
                        else -> {
                            reread++; synchronized(mx) { mx.cacheMiss++; if (o == null) mx.newFiles++ else mx.modifiedFiles++ }
                            val disp = Recycle.displayDir(f.path)
                            val tMeta = System.nanoTime()
                            val n = readMeta(f.path, "local", disp).let { if (disp.isNotEmpty()) it.copy(dir = disp) else it }
                            mx.addMetadata(System.nanoTime() - tMeta)
                            // đọc lỗi (không ra thời lượng) mà trước đó đã có thẻ tốt → giữ thẻ cũ, không ghi đè bằng dữ liệu rỗng
                            if (o != null && n.durationMs == 0L && o.durationMs > 0L) { failedRead++; o.copy(size = size, mtime = mt) }
                            else n.copy(size = size, mtime = mt)
                        }
                    }
                    out += t
                    // Bản xem tăng dần = danh sách cũ + bản đã thấy: không bao giờ thu hẹp; chỉ publish khi có thay đổi thật và tối đa ~1 lần/giây
                    view.offer(t)
                    val now = System.currentTimeMillis()
                    if (view.due(now)) { val tPub = System.nanoTime(); publish("local", view.snapshot(now)); mx.publishNs += System.nanoTime() - tPub; mx.publishes++; mx.samplePeak(usedMem()) }
                }
            }
            if (!active()) rep.cancelled = true
            val res = rep.result(out.size, oldList.size, System.currentTimeMillis())
            // Đánh giá TỪNG ổ: ổ không đọc được / có lỗi / rỗng bất thường mà trước đó có bài → giữ bài cũ của ổ đó; ổ khác vẫn áp dụng thay đổi bình thường.
            // Bài thuộc ổ đang không có mặt (USB rút ra) không thuộc ổ nào trong danh sách → luôn giữ.
            val prefixes = infos.map { it.root.path + "/" }
            val oldCounts = IntArray(infos.size)
            for (t in oldList) { val i = ScanMerge.rootIndex(t.path, prefixes); if (i >= 0) oldCounts[i]++ }
            val granted = storageGranted(ctx)
            val states = infos.mapIndexed { i, ri ->
                val mounted = granted && runCatching { Environment.getExternalStorageState(ri.root) == Environment.MEDIA_MOUNTED }.getOrDefault(false)
                val other = ri.readable && runCatching { ri.root.list()?.isNotEmpty() == true }.getOrDefault(false)
                ScanPolicy.judgeRoot(ri.root.path, ri.readable, ri.errors, mounted, other, ri.found, oldCounts[i])
            }
            val tRec = System.nanoTime()
            val rec = ScanMerge.reconcileRoots(oldList, out, { it.path }, res, states) { t -> val f = File(t.path); !f.exists() && f.parentFile?.list() != null }    // chỉ xoá khi file thật sự không còn và thư mục cha đọc được
            mx.reconcileNs = System.nanoTime() - tRec
            val tPub2 = System.nanoTime(); publish("local", rec.items); mx.publishNs += System.nanoTime() - tPub2; mx.publishes++
            val tDb = System.nanoTime()
            // Không ghi lại cache (hàng MB) khi kết quả y hệt cache cũ (xem [ScanPolicy.shouldWriteCache]); chưa đo lợi ích trên thiết bị thật
            val newN = mx.newFiles; val modN = mx.modifiedFiles; val delN = maxOf(0, oldList.size + newN - rec.items.size)
            val doWrite = ScanPolicy.shouldWriteCache(rec.persist, cacheFile(ctx, "local").exists(), newN, modN, delN, oldList.size, rec.items.size, failedRead > 0)
            if (doWrite) writeCache(ctx, "local", rec.items)
            mx.dbWriteNs = System.nanoTime() - tDb; mx.samplePeak(usedMem())
            if (res.outcome == ScanResult.Outcome.COMPLETE || res.outcome == ScanResult.Outcome.PARTIAL)
                runCatching { relink(old.values, rec.items) }.onFailure { AppLog.i("Library", "relink lỗi: ${it.message}") }
            val kept = rec.items.size - out.size
            if (kept > 0) report += "giữ $kept bài chưa xác nhận được"
            mx.deletedFiles = maxOf(0, oldList.size + mx.newFiles - rec.items.size); mx.errors = infos.sumOf { it.errors } + failedRead
            mx.cancellations = if (rep.cancelled) 1 else 0; mx.totalNs = System.nanoTime() - tTotal
            AppLog.i("ScanMetrics", mx.toLine())
            if (reread > 0 || failedRead > 0) AppLog.i("Library", "quét local: đọc lại $reread file, $failedRead file đọc lỗi (giữ thẻ cũ)")
            AppLog.i("Library", "quét local: ${res.outcome} · ${out.size} bài (cache ${res.previous}) · ${res.durationMs} ms · ${res.failures} lỗi/vùng không đọc được" + (if (rec.note.isNotEmpty()) " · ${rec.note}" else ""))
            if (res.outcome == ScanResult.Outcome.COMPLETE) runCatching { ctx.getSharedPreferences("scanmeta", Context.MODE_PRIVATE).edit().putLong("localDone", System.currentTimeMillis()).putLong("localDoneApp", appVersion(ctx)).apply() }
            status.value = (if (res.outcome == ScanResult.Outcome.COMPLETE) "Đã quét: " else "Quét ${when (res.outcome) { ScanResult.Outcome.CANCELLED -> "đã dừng"; else -> "chưa đầy đủ" }}: ") + report.joinToString(" · ") + (if (rec.note.isNotEmpty()) " · ${rec.note}" else "")
        } catch (e: Exception) {
            publish("local", oldList)       // khôi phục bản hợp lệ trước đó (bản xem tăng dần chỉ thêm, nhưng giữ đúng nguyên trạng)
            AppLog.i("Library", "quét local lỗi: ${e.message ?: e.javaClass.simpleName} — giữ nguyên dữ liệu cũ")
            status.value = "Lỗi quét bộ nhớ: ${e.message ?: e.javaClass.simpleName} — giữ nguyên dữ liệu cũ"
        } finally { end() }
    }

    /** Nguồn còn trong danh sách nguồn không (nguồn có thể bị xoá trong lúc đang quét). */
    private fun sourceExists(id: String) = SourceStore.get(id) != null

    /** Publish (+ ghi cache nếu [persist]) CHỈ khi nguồn còn tồn tại; kiểm tra và ghi nằm cùng khoá với [removeSource]. Trả false nếu nguồn đã bị xoá. */
    private fun commitSource(ctx: Context, id: String, items: List<Track>, persist: Boolean): Boolean =
        guard.commitIfPresent(id, { sourceExists(id) }) { publish(id, items); if (persist) writeCache(ctx, id, items) }

    /** Mỗi nguồn chỉ một lần quét tại một thời điểm: yêu cầu quét thứ hai khi lần đầu còn chạy bị BỎ QUA (không chạy song song, không đụng tới trạng thái hủy của lần đầu). */
    suspend fun scanSource(ctx: Context, s: Source, fullFtp: Boolean = false, resetLazy: Boolean = false) = withContext(Dispatchers.IO) {
        if (s.type == "ftp" && !fullFtp) {
            // FTP/FTPS: thêm / sửa / "Quét lại" CHỈ liệt kê thư mục gốc (một lệnh MLSD/LIST): không đệ quy, không đọc thẻ nhạc. Thư mục con liệt kê khi người dùng mở.
            SourceState.set(s.id, ScanState.State.CONNECTING)
            scanFolder(ctx, s.id, "", force = true, listOnly = true)
            if (sourceExists(s.id)) SourceState.set(s.id, if (folderStore(ctx).get(s.id)[""]?.status == FolderStatus.SCAN_ERROR || folderStore(ctx).get(s.id)[""] == null) ScanState.State.FAILED else ScanState.State.READY)
            return@withContext
        }
        if (s.lazyScan) {
            // Quét lười (Drive/OneDrive): thêm / sửa / "Quét lại" CHỈ liệt kê cấp đầu (các thư mục gốc đã chọn). Không đệ quy, không đọc thẻ. Thư mục con liệt kê khi người dùng mở.
            if (resetLazy) { commitSource(ctx, s.id, emptyList(), true); folderStore(ctx).put(s.id, emptyMap()); cloudTree(ctx).remove(s.id) }
            SourceState.set(s.id, ScanState.State.CONNECTING)
            scanCloudFolder(ctx, s.id, "", force = true, listOnly = true)
            if (sourceExists(s.id)) SourceState.set(s.id, if (folderStore(ctx).get(s.id)[""]?.status == FolderStatus.METADATA_COMPLETE || folderStore(ctx).get(s.id)[""]?.status == FolderStatus.TREE_INDEXED) ScanState.State.READY else ScanState.State.FAILED)
            return@withContext
        }
        if (!guard.tryAcquire(s.id)) {
            AppLog.i("Library", "quét ${s.name}: nguồn này đang được quét — bỏ qua yêu cầu quét thêm")
            return@withContext
        }
        try { scanSourceExclusive(ctx, s) } finally { guard.release(s.id) }
    }

    private suspend fun scanSourceExclusive(ctx: Context, s: Source) {
        begin()
        val ep = guard.epoch()
        /** Dừng khi người dùng bấm "Dừng quét" SAU lúc lần quét này bắt đầu, hoặc khi nguồn đã bị xoá. */
        fun stopped() = guard.cancelledSince(ep) || !sourceExists(s.id)
        val oldList = cached(s.id)
        val rep = ScanResult.Report(s.id, System.currentTimeMillis())
        var lastSaved: List<Track>? = null   // điểm lưu gần nhất đã ghi ra đĩa trong lần quét này
        try {
            status.value = "Đang quét ${s.name}…"
            val old = oldList.associateBy { it.path }
            val view = IncrementalView(oldList, { it.path }, 1000L, System.currentTimeMillis())
            var lastCkpt = System.currentTimeMillis(); var sinceCkpt = 0
            val remote = s.type == "smb" || s.type == "ftp"
            SourceState.set(s.id, ScanState.State.CONNECTING)
            fun tick() {
                val n = System.currentTimeMillis()
                if (!remote) { if (view.due(n)) commitSource(ctx, s.id, view.snapshot(n), false); return }
                // SMB/FTP: ngoài publish RAM còn ghi ĐIỂM LƯU định kỳ (snapshot không bao giờ bớt so với bản cũ) để tiến trình bị giết giữa chừng không làm mất công quét
                synchronized(view) {
                    sinceCkpt++
                    if (view.due(n)) {
                        val snap = view.snapshot(n)
                        val ck = ScanPolicy.checkpointDue(n, lastCkpt, sinceCkpt, 50, 30_000L)
                        if (ck) { lastCkpt = n; sinceCkpt = 0; lastSaved = snap }
                        commitSource(ctx, s.id, snap, ck)
                    }
                }
            }
            var note = ""
            val result: List<Track> = if (s.type == "dlna") {
                val acc = ArrayList<Track>()
                note = Upnp.crawl(s, { stopped() }, { f, t, w -> status.value = "Đang quét ${s.name}: $t bài · $f thư mục · $w" }, rep) {
                    acc += it; view.offer(it); tick()
                }
                acc
            } else if (Cloud.isCloud(s.type) || Cloud.isLink(s.type)) {
                val files = ArrayList<CloudFile>()
                val failed = Cloud.walk(s, { stopped() }, { f, n -> status.value = "Đang liệt kê ${s.name}: $n file nhạc · $f thư mục" }, rep) { files += it }
                val acc = Collections.synchronizedList(ArrayList<Track>())
                val sem = Semaphore(4); val done = AtomicInteger(0)
                // Nguồn lớn (hàng nghìn file): chỉ liệt kê, KHÔNG tải đầu từng file để đọc thẻ; thẻ đọc khi người dùng mở thư mục ([openCloudFolder]). Thẻ đã cache còn khớp size/mtime vẫn được giữ.
                val lazyCloud = files.size > LAZY_CLOUD_MIN
                if (lazyCloud) AppLog.i("Library", "quét ${s.name}: ${files.size} file — chỉ liệt kê, thẻ nhạc đọc khi mở thư mục")
                // Cầu dao: Drive liên tục từ chối đọc nội dung (403: hết hạn mức tải/cấm tải/giới hạn tốc độ) thì ngừng đọc thẻ phần còn lại —
                // vẫn liệt kê đủ file (giữ tên), tránh "quét mãi". Thẻ rỗng có ver=0 nên lần quét sau sẽ đọc lại.
                val metaFails = AtomicInteger(0); val breaker = AtomicBoolean(false)
                coroutineScope {
                    files.map { cf ->
                        async {
                            sem.withPermit {
                                if (!stopped()) {
                                    // Dùng lại thẻ đã cache khi size/mtime khớp (hoặc chưa biết — cache cũ/OneDrive); size/mtime mới được ghi vào để lần sau so khớp (xem [DriveRules.reuse])
                                    val o = old[cf.path]
                                    val t = if (o != null && o.ver >= META_VER && DriveRules.reuse(o.size, o.mtime, cf.size, cf.mtime)) { if (o.size == 0L && o.mtime == 0L && (cf.size > 0L || cf.mtime > 0L)) o.copy(size = cf.size, mtime = cf.mtime) else o }
                                    else if (lazyCloud) (o?.copy(ver = 0) ?: Track(cf.path, cf.name.substringBeforeLast('.'), "Không rõ nghệ sĩ", cf.dir.substringAfterLast('/').ifEmpty { s.name }, "Không rõ thể loại", 0L, 0, s.id, dir = cf.dir, format = Cloud.extOf(cf.name), ver = 0)).copy(size = cf.size, mtime = cf.mtime)
                                    else if (breaker.get()) (o ?: Track(cf.path, cf.name.substringBeforeLast('.'), "Không rõ nghệ sĩ", cf.dir.substringAfterLast('/').ifEmpty { s.name }, "Không rõ thể loại", 0L, 0, s.id, dir = cf.dir, format = Cloud.extOf(cf.name), ver = 0)).copy(size = cf.size, mtime = cf.mtime)
                                    else readCloudMeta(cf, s.id).let { n ->
                                        if (n.ver == 0 && n.durationMs == 0L) { if (metaFails.incrementAndGet() >= 8 && breaker.compareAndSet(false, true)) AppLog.i("Library", "quét ${s.name}: ≥8 file liên tiếp không đọc được nội dung — ngừng đọc thẻ nhạc, giữ danh sách file (kiểm tra quyền tải/hạn mức của Google Drive)") } else metaFails.set(0)
                                        (o?.takeIf { n.durationMs == 0L && it.durationMs > 0 } ?: n).copy(size = cf.size, mtime = cf.mtime)
                                    }
                                    val named = t.copy(file = cf.name)
                                    acc.add(named); view.offer(named)
                                    val d = done.incrementAndGet()
                                    if (d % 20 == 0) status.value = "Đọc thẻ nhạc ${s.name}: $d/${files.size}"
                                    tick()
                                }
                            }
                        }
                    }.awaitAll()
                }
                if (stopped()) note = "đã dừng"
                if (failed > 0) note += (if (note.isEmpty()) "" else " · ") + "$failed thư mục lỗi"
                if (breaker.get()) note += (if (note.isEmpty()) "" else " · ") + "Google Drive từ chối đọc nội dung file (quyền tải/hạn mức) — chỉ có danh sách tên"
                synchronized(acc) { acc.toList() }
            } else {
                class RF(val path: String, val size: Long, val mtime: Long)
                val files = Collections.synchronizedList(ArrayList<RF>())
                val mx = ScanMetrics(s.type); val tTotal = System.nanoTime(); val tList = System.nanoTime()
                val listOps = AtomicInteger(0); val metaReads = AtomicInteger(0)
                // FTP: nhóm kết nối dùng lại giữa các file (tạo lười, đóng ở finally) + bộ đếm lệnh; SMB/FTP không dùng
                val ftpStats = FtpStats(); val ftpWorkers = if (s.type == "ftp") ScanConfig.ftpWorkers() else 1
                val ftpSess = FtpScanSession(FtpConfig.from(s), ftpWorkers, ftpStats)
                // Hủy được ngay cả trong lúc liệt kê. Lỗi ở thư mục GỐC/kết nối/xác thực vẫn là ngoại lệ → quét THẤT BẠI, giữ nguyên dữ liệu cũ;
                // lỗi ở một thư mục con chỉ làm lần quét "chưa đầy đủ" (giữ mọi bài cũ), không mất cả lần quét.
                val onFailed = { n: Int -> repeat(n) { rep.error() }; AppLog.i("Library", "quét ${s.name}: $n thư mục con không đọc được — bỏ qua, lần quét ghi nhận là chưa đầy đủ") }
                val onProg = { f: Int, n: Int -> status.value = "Đang liệt kê ${s.name}: $n file nhạc · $f thư mục" }
                if (s.type == "smb") Remote.walkSmb(s, { stopped() }, ScanConfig.parallel(), ScanConfig.depth(), listOps, onProg, onFailed) { p, sz, mt -> files += RF("smb://${s.id}/$p", sz, mt) }
                else if (s.type == "ftp") Remote.walkFtp(s, { stopped() }, ScanConfig.depth(), onProg, onFailed, ftpStats) { p, sz, mt -> files += RF(FtpPaths.uriPath(s.id, p), sz, mt); ftpSess.hint(FtpPaths.join(ftpSess.cfg.root, p), sz) }
                mx.traversalDiscoveryNs = System.nanoTime() - tList; mx.totalFiles = files.size
                SourceState.set(s.id, ScanState.State.SCANNING)
                val acc = Collections.synchronizedList(ArrayList<Track>())
                val sem = Semaphore(if (s.type == "ftp") ftpWorkers else 4); val done = AtomicInteger(0)
                try { coroutineScope {
                    files.toList().map { f ->
                        async {
                            sem.withPermit {
                                if (!stopped()) {
                                    // Dùng lại thẻ đã cache khi size/mtime khớp (0/0 = chưa biết: cache cũ → dùng lại theo đường dẫn như trước và bổ sung size/mtime);
                                    // file ĐỔI size/mtime thì đọc lại thẻ (trước đây không bao giờ phát hiện).
                                    val o = old[f.path]
                                    val ftpPlan = if (s.type == "ftp") FtpCachePolicy.plan(o, f.size, f.mtime, META_VER) else null
                                    val reuse = if (ftpPlan != null) ftpPlan == FtpCachePolicy.Plan.REUSE
                                        else o != null && o.ver >= META_VER && DriveRules.reuse(o.size, o.mtime, f.size, f.mtime)
                                    val t = if (ftpPlan != null && ftpPlan != FtpCachePolicy.Plan.REUSE) {
                                        // FTP = Tree Scan: KHÔNG đọc thẻ nhạc ở đây (thẻ đọc khi mở thư mục). File mới → bản ghi giữ chỗ; file đổi → giữ thẻ cũ, ver=0
                                        synchronized(mx) { mx.cacheMiss++; if (o == null) mx.newFiles++ else mx.modifiedFiles++ }
                                        when (ftpPlan) {
                                            FtpCachePolicy.Plan.NEW -> placeholderTrack(f.path, s.id, f.size, f.mtime)
                                            FtpCachePolicy.Plan.PENDING -> o!!
                                            else -> o!!.copy(ver = 0, size = f.size, mtime = f.mtime)
                                        }
                                    }
                                    else if (reuse) { synchronized(mx) { mx.cacheHit++; mx.unchangedFiles++ }; if (o!!.size == 0L && o.mtime == 0L && (f.size > 0L || f.mtime > 0L)) o.copy(size = f.size, mtime = f.mtime) else o }
                                    else {
                                        mx.cacheMiss++; if (o == null) mx.newFiles++ else mx.modifiedFiles++
                                        val t0 = System.nanoTime(); metaReads.incrementAndGet()
                                        val n = readMeta(f.path, s.id)
                                        synchronized(mx) { mx.addMetadata(System.nanoTime() - t0) }
                                        (o?.takeIf { n.durationMs == 0L && it.durationMs > 0 } ?: n).let { r -> if (f.size > 0L || f.mtime > 0L) r.copy(size = f.size, mtime = f.mtime) else r }
                                    }
                                    acc.add(t); view.offer(t); tick()
                                    val d = done.incrementAndGet()
                                    if (d % 20 == 0) status.value = "Đọc thẻ nhạc ${s.name}: $d/${files.size}"
                                }
                            }
                        }
                    }.awaitAll()
                } } finally { ftpSess.close() }
                mx.totalNs = System.nanoTime() - tTotal; mx.samplePeak(Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() })
                AppLog.i("ScanMetrics", mx.toLine() + " listOps=${listOps.get()} metaReads=${metaReads.get()} parallel=${ScanConfig.parallel()} depth=${ScanConfig.depth()}" + (if (s.type == "ftp") " ftpWorkers=$ftpWorkers peakLeased=${ftpSess.pool.peakLeased.get()} ${ftpStats.toLine()}" else ""))
                synchronized(acc) { acc.toList() }
            }
            if (stopped()) rep.cancelled = true
            // Kết quả RỖNG của nguồn từ xa không bao giờ được tin (thư mục chia sẻ rỗng khi ổ bị tháo, DLNA đang lập chỉ mục, token hết quyền…): giữ nguyên cache cũ
            rep.emptyVerified = ScanPolicy.remoteEmptyVerified(s.type)
            val res = rep.result(result.size, oldList.size, System.currentTimeMillis())
            val rec = ScanMerge.reconcile(oldList, result, { it.path }, res, null, null)
            // Nguồn bị xoá trong lúc quét: không publish, không tạo lại cache, và gỡ mọi bản ghi đã lỡ publish
            val persist = ScanPolicy.persistRemote(res.outcome, rec.persist, result.size)
            val committed = commitSource(ctx, s.id, rec.items, persist)
            if (committed && sourceExists(s.id) && s.type == "ftp" && res.outcome != ScanResult.Outcome.FAILED && res.outcome != ScanResult.Outcome.CANCELLED) runCatching {
                // Tree Scan xong: cập nhật hồ sơ từng thư mục. Quét hoàn chỉnh mới được gỡ thư mục không còn; một phần chỉ cập nhật phần đã thấy
                val pre = "ftp://${s.id}/"
                val entries = rec.items.filter { it.src == s.id && it.path.startsWith(pre) }.map { TreeEntry(it.path.removePrefix(pre), it.size, it.mtime, it.ver >= META_VER) }
                val now = System.currentTimeMillis()
                folderStore(ctx).update(s.id) { FolderIndex.applyTree(it, entries, now, res.outcome == ScanResult.Outcome.COMPLETE) }
            }.onFailure { AppLog.i("Library", "quét ${s.name}: không ghi được trạng thái thư mục: ${it.message}") }
            if (!committed) { dropIfRemoved(s.id); AppLog.i("Library", "quét ${s.name}: nguồn đã bị xoá trong lúc quét — bỏ kết quả") }
            AppLog.i("Library", "quét ${s.name}: ${res.outcome} · ${result.size} bài (cache ${res.previous}) · ${res.durationMs} ms · ${res.failures} lỗi" +
                (if (res.timedOut) " · quá thời gian" else "") + (if (res.limitReached) " · đạt giới hạn" else "") + (if (rec.note.isNotEmpty()) " · ${rec.note}" else ""))
            if (rec.note.isNotEmpty() && note.isNotEmpty() && !rec.note.contains(note)) note += " · ${rec.note}" else if (rec.note.isNotEmpty() && note.isEmpty()) note = rec.note
            status.value = "Đã quét ${s.name}: ${rec.items.size} bài" + (if (note.isNotEmpty()) " · $note" else "")
            SourceState.set(s.id, when (res.outcome) { ScanResult.Outcome.COMPLETE -> ScanState.State.READY; ScanResult.Outcome.PARTIAL -> ScanState.State.PARTIAL; ScanResult.Outcome.CANCELLED -> ScanState.State.IDLE; else -> ScanState.State.FAILED })
        } catch (e: Exception) {
            if (e !is CancellationException) SourceState.set(s.id, ScanState.classifyError(e.javaClass.name, e.message))
            if (!commitSource(ctx, s.id, if (e is CancellationException) oldList else (lastSaved ?: oldList), false)) dropIfRemoved(s.id)      // khôi phục bản hợp lệ gần nhất (điểm lưu hoặc bản cũ); cache không bị đụng tới
            AppLog.i("Library", "quét ${s.name} lỗi: ${e.message ?: e.javaClass.simpleName} — giữ nguyên dữ liệu cũ")
            status.value = "Lỗi quét ${s.name}: ${e.message ?: e.javaClass.simpleName} — giữ nguyên dữ liệu cũ"
            if (e is CancellationException) throw e
        } finally { end() }
    }

    // ---------------- Quét theo yêu cầu: một thư mục FTP/FTPS ----------------
    /** Thư mục đang được quét theo yêu cầu, khoá "nguồn|đường dẫn tương đối" (để giao diện hiện chỉ báo). */
    val folderBusy = MutableStateFlow<Set<String>>(emptySet())
    private val folderInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private const val FOLDER_BATCH = 20
    /** Nguồn Drive/OneDrive/link có nhiều file hơn ngưỡng này: quét chỉ liệt kê, đọc thẻ khi mở thư mục. */
    const val LAZY_CLOUD_MIN = 2000
    /** Thư mục FTP người dùng mở gần nhất của mỗi nguồn: việc đọc thẻ nhạc của thư mục khác tự dừng (còn lại làm tiếp khi mở lại), nhờ đó mở thư mục mới không phải chờ thư mục cũ đọc xong. */
    private val activeFolder = java.util.concurrent.ConcurrentHashMap<String, String>()
    private const val FOLDER_TTL_MS = 6 * 3600_000L

    fun openFolderAsync(ctx: Context, srcId: String, rel: String, force: Boolean = false) { val app = ctx.applicationContext; scope.launch { scanFolder(app, srcId, rel, force) } }

    /** Thay/thêm/bỏ bản ghi của MỘT nguồn trong khoá của nguồn (cùng khoá với [commitSource]): không bao giờ ghi đè kết quả của thư mục khác. */
    private fun commitFolder(ctx: Context, id: String, replace: Map<String, Track>, add: List<Track>, remove: Set<String>, persist: Boolean): Boolean =
        guard.commitIfPresent(id, { sourceExists(id) }) {
            val cur = cached(id); val have = HashSet<String>(cur.size)
            val out = ArrayList<Track>(cur.size + add.size)
            for (t in cur) { have.add(t.path); if (t.path in remove) continue; out.add(replace[t.path] ?: t) }
            for (t in add) if (t.path !in have) out.add(t)
            publish(id, out); if (persist) writeCache(ctx, id, out)
        }

    /**
     * Mở một thư mục của nguồn FTP/FTPS: (1) dữ liệu cache hiện ngay (đã có trong thư viện); (2) nếu thư mục chưa quét / lỗi / cần làm mới / quá hạn / [force]
     * thì liệt kê MỘT thư mục (một lệnh MLSD/LIST) và đối chiếu; (3) chỉ đọc thẻ nhạc các file TRỰC TIẾP chưa có thẻ, theo lô, ghi và cập nhật sau mỗi lô.
     * Không đọc thư mục con. Lỗi/mất kết nối giữ nguyên dữ liệu đã có. Chờ lần quét toàn nguồn đang chạy (cùng khoá nguồn) rồi mới chạy.
     */
    suspend fun scanFolder(ctx: Context, srcId: String, rel: String, force: Boolean = false, listOnly: Boolean = false) = withContext(Dispatchers.IO) {
        val s = SourceStore.get(srcId) ?: return@withContext
        if (s.type != "ftp") return@withContext
        val key = "$srcId|$rel"
        if (!listOnly) activeFolder[srcId] = key
        fun superseded() = !listOnly && activeFolder[srcId] != key
        val store = folderStore(ctx)
        val prefix = "ftp://$srcId/"
        val rec0 = store.get(srcId)[rel]
        val now0 = System.currentTimeMillis()
        val direct0 = FolderReconcile.direct(cached(srcId), prefix, rel)
        val needList = force || rec0 == null || rec0.status == FolderStatus.NEEDS_REFRESH || rec0.status == FolderStatus.SCAN_ERROR || now0 - rec0.treeAt > FOLDER_TTL_MS
        if (!needList && (listOnly || FolderReconcile.pending(direct0, META_VER).isEmpty())) return@withContext     // cache đủ và còn mới: không gửi lệnh nào
        if (!folderInFlight.add(key)) return@withContext
        folderBusy.value = folderBusy.value + key
        var held = false; var counted = false
        var sess: FtpScanSession? = null
        try {
            // chờ lần quét toàn nguồn (hoặc quét thư mục khác của nguồn này) xong; tối đa 60 giây
            var waited = 0
            while (!guard.tryAcquire(srcId)) { if (superseded()) return@withContext; if (waited >= 60_000) { AppLog.i("Library", "mở thư mục $key: nguồn đang bận — bỏ qua lần này"); return@withContext }; delay(250); waited += 250 }
            held = true
            begin(); counted = true
            val ep = guard.epoch()
            fun stopped() = guard.cancelledSince(ep) || !sourceExists(srcId)
            val cfg = FtpConfig.from(s); val stats = FtpStats()
            var files: Int; var sig: String? = null; var listed = false; var error = false; var subdirs: List<String>? = null
            var direct = FolderReconcile.direct(cached(srcId), prefix, rel)
            status.value = "Đang mở thư mục ${s.name}/$rel…"
            if (needList) {
                val res = runCatching {
                    FtpConn(cfg, stats).use { c -> c.connect(); c.list(FtpPaths.join(cfg.root, rel)) }
                }
                val entries = res.getOrNull()
                if (entries == null) {
                    // Không liệt kê được (NAS tắt/mất mạng/thư mục bị xoá): GIỮ nguyên dữ liệu, chỉ đánh dấu lỗi để lần mở sau thử lại
                    AppLog.i("Library", "mở thư mục $key: không liệt kê được: ${res.exceptionOrNull()?.message}")
                    store.update(srcId) { FolderIndex.markError(it, rel) }
                    status.value = "Không liệt kê được thư mục — giữ nguyên dữ liệu đã có"
                    return@withContext
                }
                subdirs = entries.filter { it.dir && !it.symlink && !ScanFilter.excludedName(it.name) }.map { it.name }.sortedWith(String.CASE_INSENSITIVE_ORDER)
                val lst = entries.filter { !it.dir && !ScanFilter.excludedName(it.name) && isAudioName(it.name) && (!it.symlink || isAudioName(it.name)) }.map { Listed(it.name, it.size, it.mtime) }
                val diff = FolderReconcile.apply(prefix, rel, direct, lst, META_VER) { p, sz, mt -> placeholderTrack(p, srcId, sz, mt) }
                val keep = diff.tracks.mapTo(HashSet()) { it.path }
                commitFolder(ctx, srcId, diff.tracks.associateBy { it.path }, diff.tracks, direct.filter { it.path !in keep }.mapTo(HashSet()) { it.path }, true)
                direct = diff.tracks; listed = true
                // Công bố ngay danh sách thư mục con (giao diện hiện thư mục con trước khi đọc xong thẻ nhạc)
                if (sourceExists(srcId)) store.update(srcId) { FolderIndex.settle(it, rel, System.currentTimeMillis(), diff.tracks.size, subdirs?.size, FolderReconcile.pending(diff.tracks, META_VER).size, null, true, false, subdirs) }
                sig = FolderIndex.signatureOf(lst.map { TreeEntry(if (rel.isEmpty()) it.name else "$rel/${it.name}", it.size, it.mtime, true) })
                AppLog.i("Library", "mở thư mục $key: ${lst.size} file · +${diff.added} đổi ${diff.changed} −${diff.removed}")
            }
            files = direct.size
            var todo = if (listOnly) emptyList() else FolderReconcile.pending(direct, META_VER)
            if (todo.isNotEmpty() && !stopped()) {
                store.update(srcId) { FolderIndex.markScanning(it, rel) }
                val workers = minOf(ScanConfig.ftpWorkers(), 2)
                val ss = FtpScanSession(cfg, workers, stats); sess = ss
                todo.forEach { t -> if (t.size > 0) ss.hint(FtpPaths.join(cfg.root, t.path.removePrefix(prefix)), t.size) }
                val sem = Semaphore(workers); val fails = AtomicInteger(0); val consec = AtomicInteger(0); val done = AtomicInteger(0)
                var lastW = System.currentTimeMillis()
                for (batch in todo.chunked(FOLDER_BATCH)) {
                    if (stopped() || superseded() || consec.get() >= 5) break
                    val out = Collections.synchronizedMap(HashMap<String, Track>())
                    coroutineScope {
                        batch.map { o ->
                            async {
                                sem.withPermit {
                                    if (!stopped() && !superseded() && consec.get() < 5) {
                                        val n = ss.within { readMeta(o.path, srcId) }
                                        if (n.ver == 0) { fails.incrementAndGet(); consec.incrementAndGet() }
                                        else { consec.set(0); out[o.path] = (o.takeIf { n.durationMs == 0L && it.durationMs > 0 } ?: n).copy(size = o.size, mtime = o.mtime) }
                                        val d = done.incrementAndGet()
                                        if (d % 10 == 0 || d == todo.size) status.value = "Đọc thẻ nhạc ${s.name}/$rel: $d/${todo.size}"
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                    val nowW = System.currentTimeMillis(); val persist = nowW - lastW >= 3000
                    if (out.isNotEmpty()) { commitFolder(ctx, srcId, out, emptyList(), emptySet(), persist); if (persist) lastW = nowW }
                }
                error = fails.get() > 0 || consec.get() >= 5
                direct = FolderReconcile.direct(cached(srcId), prefix, rel)
                commitFolder(ctx, srcId, emptyMap(), emptyList(), emptySet(), true)    // ghi cache lần cuối (không đổi nội dung, chỉ chốt đĩa)
                if (stopped() || superseded()) error = false
            }
            val pendingLeft = FolderReconcile.pending(direct, META_VER).size
            val now = System.currentTimeMillis()
            if (sourceExists(srcId)) store.update(srcId) { FolderIndex.settle(it, rel, now, direct.size, subdirs?.size, pendingLeft, sig, listed, error && pendingLeft > 0, subdirs) }
            status.value = if (pendingLeft == 0) "Đã cập nhật thư mục ${s.name}/$rel" else "Thư mục ${s.name}/$rel: còn $pendingLeft file chưa đọc được thẻ"
            AppLog.i("Library", "mở thư mục $key: xong · ${direct.size} file · còn chờ $pendingLeft · ${stats.toLine()}")
        } catch (e: Exception) {
            AppLog.i("Library", "mở thư mục $key lỗi: ${e.message ?: e.javaClass.simpleName} — giữ nguyên dữ liệu đã có")
            if (sourceExists(srcId)) store.update(srcId) { FolderIndex.markError(it, rel) }
            if (e is CancellationException) throw e
        } finally {
            runCatching { sess?.close() }
            if (counted) end()
            if (held) guard.release(srcId)
            folderInFlight.remove(key); folderBusy.value = folderBusy.value - key
        }
    }

    fun openCloudFolderAsync(ctx: Context, srcId: String, dir: String, force: Boolean = false) {
        val app = ctx.applicationContext
        scope.launch { if (SourceStore.get(srcId)?.lazyScan == true) scanCloudFolder(app, srcId, dir, force) else openCloudFolder(app, srcId, dir) }
    }

    // ---------------- Quét lười: một thư mục Google Drive / OneDrive ----------------
    @Volatile private var ctree: CloudTreeStore? = null
    fun cloudTree(ctx: Context): CloudTreeStore = ctree ?: synchronized(this) { ctree ?: CloudTreeStore(ctx.applicationContext.filesDir).also { ctree = it } }
    private val lazyInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Mở một thư mục của nguồn Quét lười: (1) cache hiện ngay; (2) nếu thư mục chưa liệt kê / lỗi / quá hạn / [force] thì liệt kê CHỈ thư mục này
     * ([Cloud.list]: đọc hết các trang, thử lại, làm mới token) rồi đối chiếu với cache; (3) đọc thẻ nhạc các file trực tiếp còn thiếu ([openCloudFolder]).
     * Không đụng thư mục con hay nhánh khác. Mở lặp lại cùng thư mục khi đang liệt kê bị bỏ qua (không gửi request trùng). Lỗi giữ nguyên dữ liệu cũ.
     * [listOnly]: chỉ liệt kê (dùng khi thêm / "Quét lại"), không đọc thẻ.
     */
    suspend fun scanCloudFolder(ctx: Context, srcId: String, key: String, force: Boolean = false, listOnly: Boolean = false) = withContext(Dispatchers.IO) {
        val s = SourceStore.get(srcId) ?: return@withContext
        if (!s.lazyScan) return@withContext
        val store = folderStore(ctx); val tree = cloudTree(ctx)
        val ids = if (key.isEmpty()) DriveRules.splitRoots(s.root) else tree.get(srcId)[key].orEmpty()
        val rec0 = store.get(srcId)[key]
        val needList = ids.isNotEmpty() && (force || rec0 == null || rec0.status == FolderStatus.NEEDS_REFRESH || rec0.status == FolderStatus.SCAN_ERROR || System.currentTimeMillis() - rec0.treeAt > FOLDER_TTL_MS)
        // Không liệt kê (cache đủ và còn mới, hoặc thư mục của dữ liệu Quét đầy đủ cũ chưa có id): chỉ đọc thẻ nhạc còn thiếu
        if (!needList) { if (!listOnly) openCloudFolder(ctx, srcId, key); return@withContext }
        val bkey = "$srcId|$key"
        if (!lazyInFlight.add(bkey)) return@withContext
        folderBusy.value = folderBusy.value + bkey
        var held = false; var counted = false
        try {
            var waited = 0
            while (!guard.tryAcquire(srcId)) { if (waited >= 60_000) { AppLog.i("Library", "mở thư mục $bkey: nguồn đang bận — bỏ qua lần này"); return@withContext }; delay(250); waited += 250 }
            held = true; begin(); counted = true
            status.value = "Đang mở thư mục ${s.name}/$key…"
            val items = try { ids.flatMap { Cloud.list(s, it) } } catch (e: CancellationException) { throw e } catch (e: Exception) {
                // Không liệt kê được (mất mạng / token hết hạn / hết quyền): GIỮ nguyên dữ liệu, đánh dấu lỗi để người dùng thử lại
                AppLog.i("Library", "mở thư mục $bkey: không liệt kê được: ${e.message ?: e.javaClass.simpleName}")
                store.update(srcId) { m -> if (m[key] != null) FolderIndex.markError(m, key) else m + (key to FolderRec(key, FolderStatus.SCAN_ERROR, 0L, 0L, 0, 0, 0, "", null)) }
                status.value = "Không tải được thư mục: ${e.message ?: "lỗi mạng"}"
                return@withContext
            }
            val lst = LazyCloud.interpret(Cloud.pathPrefix(s), srcId, key, items) { Cloud.isAudioItem(it) }
            val direct = cached(srcId).filter { (it.path.startsWith("gd://") || it.path.startsWith("od://")) && cloudDirKey(it) == key }
            val album = key.substringAfterLast('/').ifEmpty { s.name }
            val diff = LazyCloud.reconcile(direct, lst.files) { f -> placeholderTrack(f.path, srcId, f.size, f.mtime).copy(album = album, dir = key, format = Cloud.extOf(f.name).ifEmpty { f.name.substringAfterLast('.', "").lowercase() }, title = f.name.substringBeforeLast('.')) }
            val names = lst.files.associate { it.path to it.name }
            val tracks = diff.tracks.map { t -> names[t.path]?.let { t.copy(file = it) } ?: t }
            commitFolder(ctx, srcId, tracks.associateBy { it.path }, tracks, diff.removed, true)
            tree.addAll(srcId, lst.childIds)
            val pending = FolderReconcile.pending(diff.tracks, META_VER).size
            if (sourceExists(srcId)) store.update(srcId) { FolderIndex.settle(it, key, System.currentTimeMillis(), diff.tracks.size, lst.subdirs.size, pending, FolderIndex.signatureOf(lst.files.map { f -> TreeEntry(f.path, f.size, f.mtime, true) }), true, false, lst.subdirs) }
            status.value = "Đã mở thư mục ${s.name}/$key"
            AppLog.i("Library", "mở thư mục $bkey: ${ids.size} id · ${lst.files.size} file · ${lst.subdirs.size} thư mục con · +${diff.added} đổi ${diff.changed} −${diff.removed.size}")
        } catch (e: Exception) {
            AppLog.i("Library", "mở thư mục $bkey lỗi: ${e.message ?: e.javaClass.simpleName} — giữ nguyên dữ liệu đã có")
            if (sourceExists(srcId)) store.update(srcId) { FolderIndex.markError(it, key) }
            if (e is CancellationException) throw e
        } finally {
            if (counted) end()
            if (held) guard.release(srcId)
            lazyInFlight.remove(bkey); folderBusy.value = folderBusy.value - bkey
        }
        if (!listOnly && sourceExists(srcId)) openCloudFolder(ctx, srcId, key)
    }


    /** Khoá thư mục (đường dẫn hiển thị, không gồm tên nguồn) của một bài Drive/OneDrive/link: khớp với cây của [segs]. */
    fun cloudDirKey(t: Track): String { val n = SourceStore.name(t.src); return t.dir.split('/').filter { it.isNotEmpty() && it != n }.joinToString("/") }

    /**
     * Mở một thư mục của nguồn Drive/OneDrive/link đã quét kiểu "chỉ liệt kê": đọc thẻ nhạc CHỈ các file trực tiếp trong thư mục còn thiếu thẻ (ver < META_VER), theo lô, ghi sau mỗi lô.
     * Không liệt kê lại, không đụng thư mục khác. Mở thư mục khác thì việc đọc này tự dừng (còn lại làm tiếp khi mở lại). Cầu dao: ≥8 file liên tiếp lỗi thì dừng.
     */
    suspend fun openCloudFolder(ctx: Context, srcId: String, dir: String) = withContext(Dispatchers.IO) {
        val s = SourceStore.get(srcId) ?: return@withContext
        if (!(Cloud.isCloud(s.type) || Cloud.isLink(s.type))) return@withContext
        val key = "$srcId|cloud|$dir"
        activeFolder[srcId] = key
        fun superseded() = activeFolder[srcId] != key
        fun pendingNow() = cached(srcId).filter { it.ver < META_VER && cloudDirKey(it) == dir && (it.path.startsWith("gd://") || it.path.startsWith("gl://") || it.path.startsWith("od://")) }
        if (pendingNow().isEmpty()) return@withContext
        if (!folderInFlight.add(key)) return@withContext
        var held = false; var counted = false
        try {
            var waited = 0
            while (!guard.tryAcquire(srcId)) { if (superseded()) return@withContext; if (waited >= 60_000) { AppLog.i("Library", "mở thư mục $key: nguồn đang bận — bỏ qua lần này"); return@withContext }; delay(250); waited += 250 }
            held = true; begin(); counted = true
            val ep = guard.epoch()
            fun stopped() = guard.cancelledSince(ep) || !sourceExists(srcId) || superseded()
            val todo = pendingNow()
            val sem = Semaphore(4); val done = AtomicInteger(0); val consec = AtomicInteger(0); var lastW = System.currentTimeMillis(); var fails = 0
            for (batch in todo.chunked(FOLDER_BATCH)) {
                if (stopped() || consec.get() >= 8) break
                val out = Collections.synchronizedMap(HashMap<String, Track>())
                coroutineScope {
                    batch.map { o ->
                        async {
                            sem.withPermit {
                                if (!stopped() && consec.get() < 8) {
                                    val n = readCloudMeta(CloudFile(o.path, o.title + (if (o.format.isNotEmpty()) "." + o.format else ""), o.dir, o.size, o.mtime), srcId)
                                    if (n.ver == 0 && n.durationMs == 0L) consec.incrementAndGet() else { consec.set(0); out[o.path] = n.copy(size = o.size, mtime = o.mtime, file = o.file) }
                                    val d = done.incrementAndGet()
                                    if (d % 10 == 0 || d == todo.size) status.value = "Đọc thẻ nhạc ${s.name}/$dir: $d/${todo.size}"
                                }
                            }
                        }
                    }.awaitAll()
                }
                fails += batch.size - out.size
                val nowW = System.currentTimeMillis(); val persist = nowW - lastW >= 3000
                if (out.isNotEmpty()) { commitFolder(ctx, srcId, out, emptyList(), emptySet(), persist); if (persist) lastW = nowW }
            }
            commitFolder(ctx, srcId, emptyMap(), emptyList(), emptySet(), true)
            val left = pendingNow().size
            status.value = if (left == 0) "Đã đọc thẻ thư mục ${s.name}/$dir" else "Thư mục ${s.name}/$dir: còn $left file chưa đọc thẻ"
            AppLog.i("Library", "mở thư mục $key: xong · ${todo.size} file · còn chờ $left")
        } catch (e: Exception) {
            AppLog.i("Library", "mở thư mục $key lỗi: ${e.message ?: e.javaClass.simpleName} — giữ nguyên dữ liệu đã có")
            if (e is CancellationException) throw e
        } finally {
            if (counted) end()
            if (held) guard.release(srcId)
            folderInFlight.remove(key)
        }
    }

    /** Gỡ bản ghi của nguồn đã bị xoá khỏi thư viện trong RAM (an toàn nếu đã gỡ; chỉ khi nguồn thật sự không còn). */
    private fun dropIfRemoved(id: String) = guard.withLock(id) { if (!sourceExists(id)) drop(id) }

    /** [fullFtp] = true chỉ khi người dùng chủ động "Làm mới toàn bộ nguồn" (có xác nhận): khi đó FTP mới duyệt đệ quy toàn nguồn. */
    fun scanSourceAsync(ctx: Context, s: Source, fullFtp: Boolean = false, resetLazy: Boolean = false) { scope.launch { scanSource(ctx.applicationContext, s, fullFtp, resetLazy) } }
    fun rescanAllAsync(ctx: Context) { scope.launch { rescanLocal(ctx.applicationContext); SourceStore.list.value.forEach { scanSource(ctx.applicationContext, it) } } }
    /** Chạy giao dịch xoá nguồn trên luồng nền của Library (Dispatchers.IO), không bao giờ trên luồng gọi. */
    private val removeExec = java.util.concurrent.Executor { r -> scope.launch { r.run() } }

    /**
     * Xoá nguồn: trả về NGAY (an toàn gọi từ luồng UI). Toàn bộ giao dịch (gỡ khỏi kho nguồn, gỡ khỏi thư viện, xoá cache) chạy nền trong khoá của nguồn,
     * cùng khoá với [commitSource]: kết quả quét đang chờ publish sẽ thấy nguồn đã bị xoá và không thể đưa nó trở lại hay tạo lại cache,
     * còn kết quả vừa được xác nhận ngay trước đó bị giao dịch này dọn. Yêu cầu xoá lặp lại khi chưa xong bị bỏ qua.
     */
    fun removeSource(ctx: Context, id: String) {
        val appCtx = ctx.applicationContext
        val name = SourceStore.name(id)
        status.value = "Đang xoá nguồn $name…"
        guard.requestRemove(id, removeExec, {
            SourceStore.remove(id); drop(id); cacheFile(appCtx, id).let { it.delete(); bakFile(it).delete() }; folderStore(appCtx).remove(id); cloudTree(appCtx).remove(id)
        }) { err ->
            runCatching { Smb.reset(id) }
            if (err == null) status.value = "Đã xoá nguồn $name"
            else { AppLog.w("Library", "xoá nguồn $name lỗi: ${err.message}", err); status.value = "Lỗi khi xoá nguồn $name: ${err.message ?: err.javaClass.simpleName}" }
        }
    }

    /** FLAC: đọc thẻ + thông số thẳng từ header (Android 8 / MediaMetadataRetriever hay thiếu thẻ và thời lượng). */
    private fun flacMeta(path: String, src: String, name: String, album: String): Track? = try {
        val rd = if (path.startsWith("/")) LocalReader(path, 64) else Remote.reader(path)    // đọc header: đệm 64 KB thay vì 256 KB (cùng dữ liệu, ít đọc thừa; chưa đo)
        try {
            val m = FlacPcm.readMeta(ReaderSource(rd), false)
            val dur = m.durationMs()
            val kb = if (dur > 0 && rd.size > 0) (rd.size * 8 / dur).toInt() else 0
            Track(path, m.title.ifEmpty { name }, m.artist.ifEmpty { m.albumArtist }.ifEmpty { "Không rõ nghệ sĩ" },
                m.album.ifEmpty { album }, m.genre.ifEmpty { "Không rõ thể loại" }, dur, m.track, src, "flac", "", "",
                m.sampleRate, m.bps, m.channels, kb, year = m.year, disc = m.disc, albumArtist = m.albumArtist, composer = m.composer, ver = META_VER)
        } finally { rd.close() }
    } catch (e: Throwable) { null }

    /** DSD (DSF/DFF): đọc tốc độ, số kênh, thời lượng và thẻ ID3 từ header. */
    private fun dsdMeta(path: String, src: String, name: String, album: String, ext: String): Track? = try {
        val rd = if (path.startsWith("/")) LocalReader(path, 64) else Remote.reader(path)
        try {
            val m = DsdPcm.readMeta(ReaderSource(rd))
            val dur = m.durationMs()
            val kb = if (dur > 0 && rd.size > 0) (rd.size * 8 / dur).toInt() else 0
            Track(path, m.title.ifEmpty { name }, m.artist.ifEmpty { "Không rõ nghệ sĩ" }, m.album.ifEmpty { album }, m.genre.ifEmpty { "Không rõ thể loại" },
                dur, 0, src, ext, "", "", m.rate, 1, m.channels, kb, ver = META_VER)
        } finally { rd.close() }
    } catch (e: Throwable) { null }

    /** WAV: thẻ LIST/INFO và id3 (MediaMetadataRetriever thường bỏ qua). Không có thẻ nào thì dùng tên file. */
    private fun wavMeta(path: String, src: String, name: String, album: String): Track? = try {
        val rd = if (path.startsWith("/")) LocalReader(path, 64) else Remote.reader(path)
        try {
            WavMeta.read(ReaderSource(rd), false)?.takeIf { it.durationMs() > 0 }?.let { m ->
                Track(path, m.title.ifEmpty { name }, m.artist.ifEmpty { m.albumArtist }.ifEmpty { "Không rõ nghệ sĩ" },
                    m.album.ifEmpty { album }, m.genre.ifEmpty { "Không rõ thể loại" }, m.durationMs(), m.track, src, "wav", "", "",
                    m.sampleRate, m.bits, m.channels, (m.byteRate * 8 / 1000).toInt(), year = m.year, disc = m.disc, albumArtist = m.albumArtist, composer = m.composer, ver = META_VER)
            }
        } finally { rd.close() }
    } catch (e: Throwable) { null }

    /** File trên đám mây: đường dẫn chỉ là id, nên tên file và thư mục phải truyền riêng. */
    private fun readCloudMeta(f: CloudFile, src: String): Track {
        val t = readMeta(f.path, src, f.dir.ifEmpty { SourceStore.name(src) }, f.name)
        return t.copy(dir = f.dir, format = t.format.ifEmpty { Cloud.extOf(f.name) })
    }

    /** Bản ghi giữ chỗ cho file đã biết (tên/size/mtime từ liệt kê) nhưng chưa đọc thẻ nhạc: ver=0 nên lần mở thư mục sẽ đọc. Tên bài lấy từ tên file. */
    fun placeholderTrack(path: String, src: String, size: Long, mtime: Long): Track {
        val fn = path.substringAfterLast('/')
        return Track(path, fn.substringBeforeLast('.'), "Không rõ nghệ sĩ", dirLabel(path.substringBeforeLast('/')), "Không rõ thể loại", 0L, 0, src,
            format = fn.substringAfterLast('.', "").lowercase(), size = size, mtime = mtime, ver = 0)
    }

    fun readMeta(path: String, src: String, dispDir: String = "", fileName: String? = null): Track =
        readTags(path, src, dispDir, fileName).copy(file = fileName.orEmpty())

    private fun readTags(path: String, src: String, dispDir: String, fileName: String?): Track {
        val name = (fileName ?: path.substringAfterLast('/')).substringBeforeLast('.')
        val album = dispDir.substringAfterLast('/').ifEmpty { dirLabel(path.substringBeforeLast('/')) }
        val low = (fileName ?: path).lowercase()
        if (low.endsWith(".flac")) flacMeta(path, src, name, album)?.let { return it }
        if (low.endsWith(".wav")) wavMeta(path, src, name, album)?.let { return it }
        if (low.endsWith(".dsf") || low.endsWith(".dff")) dsdMeta(path, src, name, album, low.substringAfterLast('.'))?.let { return it }
        return try {
            Media.withMmr(path) { r ->
                fun g(k: Int) = r.extractMetadata(k)?.trim()?.takeIf { it.isNotEmpty() }
                Track(
                    path, g(MMR.METADATA_KEY_TITLE) ?: name,
                    g(MMR.METADATA_KEY_ARTIST) ?: g(MMR.METADATA_KEY_ALBUMARTIST) ?: "Không rõ nghệ sĩ",
                    g(MMR.METADATA_KEY_ALBUM) ?: album, g(MMR.METADATA_KEY_GENRE) ?: "Không rõ thể loại",
                    g(MMR.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                    g(MMR.METADATA_KEY_CD_TRACK_NUMBER)?.substringBefore('/')?.toIntOrNull() ?: 0, src,
                    year = g(MMR.METADATA_KEY_YEAR)?.take(4)?.toIntOrNull()?.takeIf { it in 1000..2999 } ?: 0,
                    disc = g(MMR.METADATA_KEY_DISC_NUMBER)?.substringBefore('/')?.toIntOrNull() ?: 0,
                    albumArtist = g(MMR.METADATA_KEY_ALBUMARTIST) ?: "", composer = g(MMR.METADATA_KEY_COMPOSER) ?: "", ver = META_VER,
                )
            }
        } catch (e: Throwable) { Track(path, name, "Không rõ nghệ sĩ", album, "Không rõ thể loại", 0L, 0, src, ver = if (path.startsWith("/")) META_VER else 0) }   // nguồn xa lỗi thoáng qua (mất mạng…): ver=0 để lần quét sau ĐỌC LẠI, không lưu vĩnh viễn thẻ rỗng
    }

    private fun toJson(l: List<Track>): String {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("p", it.path).put("t", it.title).put("a", it.artist).put("b", it.album).put("g", it.genre).put("d", it.durationMs).put("n", it.no)
            .put("s", it.src).put("f", it.format).put("r", it.art).put("dr", it.dir).put("sr", it.sr).put("bt", it.bits).put("ch", it.ch).put("kb", it.kbps).put("mi", it.mime).put("sz", it.size).put("mt", it.mtime)
            .put("yr", it.year).put("dc", it.disc).put("aa", it.albumArtist).put("cp", it.composer).put("v", it.ver).put("fn", it.file)) }
        return a.toString()
    }
    /** Lược đồ 3 chỉ thêm thẻ WAV: bản ghi định dạng khác đã đọc ở lược đồ 2 không cần đọc lại. */
    private fun metaVerOf(v: Int, format: String, path: String, file: String): Int =
        if (v == 2 && format != "wav" && !path.endsWith(".wav", true) && !file.endsWith(".wav", true)) META_VER else v
    /** Đọc từng bản ghi riêng: bản ghi hỏng bị bỏ qua (có log) chứ không làm mất cả cache. Khóa mới đều tùy chọn → cache cũ đọc bình thường. */
    private fun fromJson(s: String): List<Track> {
        val a = JSONArray(s)
        val out = ArrayList<Track>(a.length()); var bad = 0
        for (i in 0 until a.length()) {
            val t = runCatching {
                val o = a.getJSONObject(i)
                val p = o.getString("p").also { require(it.isNotEmpty()) }
                Track(p, o.optString("t").ifEmpty { p.substringAfterLast('/').substringBeforeLast('.') },
                    o.optString("a").ifEmpty { "Không rõ nghệ sĩ" }, o.optString("b"), o.optString("g").ifEmpty { "Không rõ thể loại" },
                    o.optLong("d"), o.optInt("n"),
                    o.optString("s", "local"), o.optString("f"), o.optString("r"), o.optString("dr"), o.optInt("sr"), o.optInt("bt"), o.optInt("ch"), o.optInt("kb"),
                    o.optString("mi"), o.optLong("sz"), o.optLong("mt"),
                    o.optInt("yr"), o.optInt("dc"), o.optString("aa"), o.optString("cp"), metaVerOf(o.optInt("v"), o.optString("f"), p, o.optString("fn")), o.optString("fn"))
            }.getOrNull()
            if (t != null) out += t else bad++
        }
        if (bad > 0) AppLog.i("Library", "cache: bỏ qua $bad bản ghi hỏng")
        return out
    }

    /** Đĩa → số bài → tên tự nhiên (xem [TrackOrder]): "2" trước "10", đĩa 2 không xen lẫn đĩa 1. */
    private fun sorted(v: List<Track>) = v.sortedWith { x, y -> TrackOrder.compare(x.disc, x.no, x.path, y.disc, y.no, y.path) }

    fun groups(tab: Tab, all: List<Track>): List<Group> = when (tab) {
        Tab.ALBUM -> all.groupBy { it.album }.map { (k, v) ->
            val ar = v.map { it.artist }.distinct()
            Group(k, k, if (ar.size == 1) ar[0] else "Nhiều nghệ sĩ", sorted(v))
        }
        Tab.ARTIST -> all.groupBy { it.artist }.map { (k, v) -> Group(k, k, "${v.map { it.album }.distinct().size} album · ${v.size} bài", sorted(v)) }
        Tab.GENRE -> all.groupBy { it.genre }.map { (k, v) -> Group(k, k, "${v.size} bài", sorted(v)) }
        Tab.FOLDER -> all.groupBy { it.folder }.map { (k, v) ->
            val t = if (v[0].dir.isNotEmpty()) v[0].dir.substringAfterLast('/') else k.substringAfterLast('/')
            Group(k, t, "${v.size} bài · ${v[0].sourceName}", sorted(v))
        }
        Tab.ALBUMARTIST -> all.groupBy { it.albumArtist.ifEmpty { it.artist } }.map { (k, v) -> Group(k, k, "${v.map { it.album }.distinct().size} album · ${v.size} bài", sorted(v)) }.sortedBy { it.title.lowercase() }
        Tab.YEAR -> all.groupBy { it.year }.map { (y, v) -> Group(y.toString(), if (y > 0) y.toString() else "Không rõ năm", "${v.map { it.album }.distinct().size} album · ${v.size} bài", sorted(v)) }.sortedByDescending { it.key.toInt().let { y -> if (y > 0) y else -1 } }
        Tab.SONG, Tab.FAV, Tab.HABIT, Tab.RECENT, Tab.HISTORY, Tab.PLAYLIST, Tab.SEARCH -> emptyList()
    }.sortedBy { it.title.lowercase() }
}
