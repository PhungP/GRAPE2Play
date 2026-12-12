package com.grape.play

/**
 * Mô phỏng luồng lazy (L1–L3) bằng đúng các khối thuần mà Library dùng (FtpCachePolicy, FolderReconcile, FolderIndex, FtpScanSession) trên máy chủ FTP giả.
 * KHÔNG chạy Library/Compose, KHÔNG phải NAS thật. Dùng chung cho test và benchmark.
 */
internal class LazySim(private val root: String = "/music", private val V: Int = 2) {
    val PRE = "ftp://s1/"
    fun cfg(f: FakeFtp) = FtpConfig("127.0.0.1", f.port, "u", "pw", root = root, connectTimeoutMs = 2000, controlTimeoutMs = 30000, dataTimeoutMs = 30000)
    fun src(f: FakeFtp) = Source("s1", "ftp", "NAS", host = "127.0.0.1:${f.port}", share = "ftp", root = root, user = "u", pass = "pw")
    fun mk(path: String, size: Long, mtime: Long) = Track(path, path.substringAfterLast('/').substringBeforeLast('.'), "Không rõ nghệ sĩ", "x", "Không rõ thể loại", 0, 0, "s1", size = size, mtime = mtime, ver = 0)

    /** Tree Scan: chỉ liệt kê, trả danh sách giữ chỗ + trạng thái thư mục. */
    class Lib(var tracks: List<Track>, var states: Map<String, FolderRec>)
    fun treeScan(f: FakeFtp, old: Lib?): Lib {
        val got = ArrayList<Triple<String, Long, Long>>()
        Remote.walkFtp(src(f), { false }, 12, { _, _ -> }, {}, null) { p, sz, mt -> got += Triple(p, sz, mt) }
        val oldBy = old?.tracks?.associateBy { it.path }.orEmpty()
        val tr = got.map { (p, sz, mt) ->
            val path = PRE + p; val o = oldBy[path]
            when (FtpCachePolicy.plan(o, sz, mt, V)) {
                FtpCachePolicy.Plan.NEW -> mk(path, sz, mt)
                FtpCachePolicy.Plan.STALE -> o!!.copy(ver = 0, size = sz, mtime = mt)
                else -> o!!
            }
        }
        val st = FolderIndex.applyTree(old?.states.orEmpty(), tr.map { TreeEntry(it.path.removePrefix(PRE), it.size, it.mtime, it.ver >= V) }, 1, true)
        return Lib(tr, st)
    }

    /** Mô phỏng Library.scanFolder cho một thư mục (không có UI/guard). Trả số file đã đọc thẻ. */
    fun openFolder(f: FakeFtp, lib: Lib, rel: String, force: Boolean = false, workers: Int = 2, listOnly: Boolean = false): Int {
        val rec = lib.states[rel]
        val direct0 = FolderReconcile.direct(lib.tracks, PRE, rel)
        val needList = force || rec == null || rec.status == FolderStatus.NEEDS_REFRESH || rec.status == FolderStatus.SCAN_ERROR
        if (!needList && (listOnly || FolderReconcile.pending(direct0, V).isEmpty())) return 0
        var direct = direct0; var sig: String? = null; var subdirs: List<String>? = null
        if (needList) {
            val c = cfg(f)
            val entries = try { FtpConn(c).use { it.connect(); it.list(FtpPaths.join(c.root, rel)) } } catch (e: Exception) {
                lib.states = FolderIndex.markError(lib.states, rel); return 0
            }
            subdirs = entries.filter { it.dir && !it.symlink && !ScanFilter.excludedName(it.name) }.map { it.name }.sortedWith(String.CASE_INSENSITIVE_ORDER)
            val lst = entries.filter { !it.dir && isAudioName(it.name) }.map { Listed(it.name, it.size, it.mtime) }
            val diff = FolderReconcile.apply(PRE, rel, direct, lst, V) { p, sz, mt -> mk(p, sz, mt) }
            val gone = direct.map { it.path }.toSet() - diff.tracks.map { it.path }.toSet()
            val by = diff.tracks.associateBy { it.path }
            lib.tracks = lib.tracks.filter { it.path !in gone }.map { by[it.path] ?: it } + diff.tracks.filter { t -> lib.tracks.none { it.path == t.path } }
            direct = diff.tracks
            sig = FolderIndex.signatureOf(lst.map { TreeEntry(if (rel.isEmpty()) it.name else "$rel/${it.name}", it.size, it.mtime, true) })
        }
        val todo = if (listOnly) emptyList() else FolderReconcile.pending(direct, V)
        var reads = 0
        if (todo.isNotEmpty()) {
            lib.states = FolderIndex.markScanning(lib.states, rel)
            val sess = FtpScanSession(cfg(f), workers)
            try {
                todo.forEach { if (it.size > 0) sess.hint(FtpPaths.join(root, it.path.removePrefix(PRE)), it.size) }
                val upd = HashMap<String, Track>()
                for (o in todo) {
                    val abs = FtpPaths.join(root, o.path.removePrefix(PRE))
                    val n = sess.within {
                        val rd = FtpReader(sess.cfg, abs, { sess.pool.lease() }, log = {}, sizeHint = sess.sizeOf(abs), soft = true)
                        try { val b = ByteArray(65536); rd.read(0, b, 0, b.size) } finally { rd.close() }
                    }
                    reads++
                    if (n > 0) upd[o.path] = o.copy(ver = V, durationMs = 1000, artist = "Nghệ sĩ")
                }
                lib.tracks = lib.tracks.map { upd[it.path] ?: it }
            } finally { sess.close() }
        }
        val left = FolderReconcile.pending(FolderReconcile.direct(lib.tracks, PRE, rel), V).size
        lib.states = FolderIndex.settle(lib.states, rel, 9, FolderReconcile.direct(lib.tracks, PRE, rel).size, subdirs?.size, left, sig, needList, false, subdirs)
        return reads
    }


    /** Mô phỏng thêm nguồn / "Quét lại" FTP: CHỈ liệt kê thư mục gốc (Library.scanSource → scanFolder(listOnly)). */
    fun rootScan(f: FakeFtp, old: Lib? = null): Lib { val lib = old ?: Lib(emptyList(), emptyMap()); openFolder(f, lib, "", force = true, listOnly = true); return lib }
}
