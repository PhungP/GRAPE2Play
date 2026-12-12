package com.grape.play

import java.io.File

/** Trạng thái quét ĐỘC LẬP của từng thư mục trong một nguồn (hiện dùng cho FTP/FTPS). Không có trạng thái chung cho cả nguồn. */
enum class FolderStatus {
    /** Chưa từng liệt kê. */ NOT_SCANNED,
    /** Đã có danh sách file (tên/size/mtime) nhưng còn file chưa đọc thẻ nhạc. */ TREE_INDEXED,
    /** Đang đọc thẻ nhạc của các file trực tiếp trong thư mục (không lưu qua lần khởi động). */ METADATA_SCANNING,
    /** Mọi file trực tiếp trong thư mục đã có thẻ nhạc hợp lệ. */ METADATA_COMPLETE,
    /** Đã có thẻ nhưng danh sách thư mục đổi / quá hạn: cần kiểm tra lại. */ NEEDS_REFRESH,
    /** Lần quét thư mục này lỗi (dữ liệu cũ vẫn được giữ). */ SCAN_ERROR
}

/**
 * Hồ sơ một thư mục. [path] là đường dẫn tương đối trong nguồn ("" = gốc). [files]/[dirs]: số file nhạc trực tiếp / thư mục con có nhạc.
 * [pending]: số file trực tiếp chưa có thẻ nhạc hợp lệ. [sig]: dấu vết danh sách trực tiếp (tên+size+mtime) để phát hiện thay đổi. treeAt/metaAt = 0: chưa biết.
 */
data class FolderRec(val path: String, val status: FolderStatus, val treeAt: Long, val metaAt: Long, val files: Int, val dirs: Int, val pending: Int, val sig: String,
                     /** Tên thư mục con do máy chủ liệt kê (đã lọc tên loại trừ). null = chưa liệt kê thư mục này nên chưa biết; rỗng = đã liệt kê, không có thư mục con. */
                     val subdirs: List<String>? = null)

/** Một file nhạc sau Tree Scan: [rel] = đường dẫn tương đối trong nguồn; [hasMeta] = đã có thẻ nhạc hợp lệ (ver ≥ phiên bản hiện hành). */
data class TreeEntry(val rel: String, val size: Long, val mtime: Long, val hasMeta: Boolean)

object FolderIndex {
    fun parentOf(rel: String) = rel.substringBeforeLast('/', "")

    /** Tính hồ sơ từng thư mục (có nhạc trực tiếp hoặc có thư mục con chứa nhạc) từ danh sách file. Thuần, không phụ thuộc thứ tự đầu vào. */
    fun summarize(entries: List<TreeEntry>): Map<String, Triple<Int, Int, Int>> = HashMap<String, Triple<Int, Int, Int>>().also { m ->
        // (files, dirs, pending) — dirs tính sau
        val files = HashMap<String, Int>(); val pend = HashMap<String, Int>(); val kids = HashMap<String, HashSet<String>>()
        for (e in entries) {
            val d = parentOf(e.rel)
            files[d] = (files[d] ?: 0) + 1; if (!e.hasMeta) pend[d] = (pend[d] ?: 0) + 1
            var cur = d
            while (cur.isNotEmpty()) { val up = parentOf(cur); kids.getOrPut(up) { HashSet() }.add(cur); cur = up }
        }
        for (d in files.keys + kids.keys) m[d] = Triple(files[d] ?: 0, kids[d]?.size ?: 0, pend[d] ?: 0)
    }

    /**
     * Cập nhật hồ sơ sau một Tree Scan. [complete] = lần quét hoàn chỉnh: thư mục không còn nhạc bị gỡ; ngược lại (một phần/lỗi) KHÔNG gỡ gì cả.
     * Trạng thái METADATA_COMPLETE chỉ được giữ khi thật sự không còn file chờ thẻ.
     */
    fun applyTree(old: Map<String, FolderRec>, entries: List<TreeEntry>, now: Long, complete: Boolean): Map<String, FolderRec> {
        val sums = summarize(entries)
        // tính sig một lần cho mọi thư mục
        val byDir = entries.groupBy { parentOf(it.rel) }
        val out = LinkedHashMap<String, FolderRec>()
        if (!complete) old.forEach { (k, v) -> out[k] = v }
        for ((d, t) in sums) {
            val (files, dirs, pending) = t
            val sig = signatureOf(byDir[d].orEmpty())
            val o = old[d]
            val status = when {
                pending == 0 -> FolderStatus.METADATA_COMPLETE
                o == null -> FolderStatus.TREE_INDEXED
                o.sig == sig && o.status == FolderStatus.SCAN_ERROR -> FolderStatus.SCAN_ERROR
                o.sig != sig && o.status == FolderStatus.METADATA_COMPLETE -> FolderStatus.NEEDS_REFRESH
                o.status == FolderStatus.NEEDS_REFRESH -> FolderStatus.NEEDS_REFRESH
                else -> FolderStatus.TREE_INDEXED
            }
            out[d] = FolderRec(d, status, now, o?.metaAt ?: 0L, files, dirs, pending, sig, o?.subdirs)
        }
        return out
    }
    fun signatureOf(list: List<TreeEntry>): String {
        var h = -3750763034362895579L
        list.map { "${it.rel.substringAfterLast('/')}|${it.size}|${it.mtime}" }.sorted().forEach { s ->
            for (b in s.toByteArray(Charsets.UTF_8)) h = (h xor (b.toLong() and 0xff)) * 1099511628211L
            h = (h xor 10L) * 1099511628211L
        }
        return java.lang.Long.toHexString(h)
    }

    // ---- Chuyển trạng thái từng thư mục (không đụng thư mục khác) ----
    fun markScanning(m: Map<String, FolderRec>, p: String): Map<String, FolderRec> = m[p]?.let { m + (p to it.copy(status = FolderStatus.METADATA_SCANNING)) } ?: m
    fun markComplete(m: Map<String, FolderRec>, p: String, now: Long, pendingLeft: Int = 0): Map<String, FolderRec> =
        m[p]?.let { m + (p to it.copy(status = if (pendingLeft == 0) FolderStatus.METADATA_COMPLETE else FolderStatus.TREE_INDEXED, metaAt = now, pending = pendingLeft)) } ?: m
    fun markError(m: Map<String, FolderRec>, p: String): Map<String, FolderRec> = m[p]?.let { m + (p to it.copy(status = FolderStatus.SCAN_ERROR)) } ?: m
    fun markNeedsRefresh(m: Map<String, FolderRec>, p: String): Map<String, FolderRec> = m[p]?.let { m + (p to it.copy(status = FolderStatus.NEEDS_REFRESH)) } ?: m

    /**
     * Chốt hồ sơ MỘT thư mục sau lần quét theo yêu cầu. [error] = lần quét dở/lỗi (dữ liệu nhạc vẫn được giữ). Không đụng thư mục khác.
     * [dirs] truyền null để giữ số thư mục con cũ (quét theo yêu cầu chỉ liệt kê file trực tiếp).
     */
    fun settle(m: Map<String, FolderRec>, p: String, now: Long, files: Int, dirs: Int?, pending: Int, sig: String?, listed: Boolean, error: Boolean, subdirs: List<String>? = null): Map<String, FolderRec> {
        val o = m[p]
        val st = when { pending == 0 -> FolderStatus.METADATA_COMPLETE; error -> FolderStatus.SCAN_ERROR; else -> FolderStatus.TREE_INDEXED }
        val r = FolderRec(p, st, if (listed) now else (o?.treeAt ?: 0L), if (pending == 0 || (o?.pending ?: 0) > pending) now else (o?.metaAt ?: 0L), files, dirs ?: (o?.dirs ?: 0), pending, sig ?: (o?.sig ?: ""), subdirs ?: o?.subdirs)
        return m + (p to r)
    }

    /** Thư mục chưa biết → NOT_SCANNED. */
    fun statusOf(m: Map<String, FolderRec>, p: String) = m[p]?.status ?: FolderStatus.NOT_SCANNED
    /** Có cần đọc thẻ / quét lại khi người dùng mở thư mục này không. */
    fun needsWork(m: Map<String, FolderRec>, p: String) = when (statusOf(m, p)) {
        FolderStatus.METADATA_COMPLETE, FolderStatus.METADATA_SCANNING -> false
        else -> true
    }

    // ---- Lưu trữ: văn bản, mỗi thư mục một dòng, có dòng cuối "END n" để phát hiện file cụt ----
    private const val HEAD = "GRAPE-FOLDERS 2"
    private const val HEAD_V1 = "GRAPE-FOLDERS 1"      // bản 3.5.0: chưa có danh sách thư mục con (đọc được, subdirs = null)
    private const val SEP = '\u0001'
    private fun esc(s: String) = buildString { for (c in s) when (c) { '\\' -> append("\\\\"); '\t' -> append("\\t"); '\n' -> append("\\n"); '\r' -> append("\\r"); else -> append(c) } }
    private fun unesc(s: String): String? {
        val b = StringBuilder(); var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\') { b.append(c); i++; continue }
            if (i + 1 >= s.length) return null
            when (s[i + 1]) { '\\' -> b.append('\\'); 't' -> b.append('\t'); 'n' -> b.append('\n'); 'r' -> b.append('\r'); else -> return null }
            i += 2
        }
        return b.toString()
    }

    fun encode(m: Map<String, FolderRec>): String = buildString {
        append(HEAD).append('\n')
        for (r in m.values.sortedBy { it.path }) {
            // METADATA_SCANNING không bền vững: sau khởi động không có tiến trình nào đang đọc
            val st = if (r.status == FolderStatus.METADATA_SCANNING) FolderStatus.TREE_INDEXED else r.status
            append(esc(r.path)).append('\t').append(st.name).append('\t').append(r.treeAt).append('\t').append(r.metaAt).append('\t')
                .append(r.files).append('\t').append(r.dirs).append('\t').append(r.pending).append('\t').append(r.sig).append('\t')
                .append(r.subdirs?.let { l -> "+" + l.joinToString(SEP.toString()) { esc(it) } } ?: "-").append('\n')
        }
        append("END ").append(m.size).append('\n')
    }

    private fun decodeDirs(f: String): List<String>? {
        if (f == "-") return null
        if (!f.startsWith("+")) throw IllegalArgumentException("subdirs")
        val body = f.substring(1)
        return if (body.isEmpty()) emptyList() else body.split(SEP).map { unesc(it) ?: throw IllegalArgumentException("subdirs") }
    }

    /** Null nếu file sai đầu/cụt (không có dòng END khớp số dòng): người gọi coi mọi thư mục là chưa biết, KHÔNG xoá dữ liệu nhạc. Dòng hỏng lẻ tẻ bị bỏ qua. */
    fun decode(raw: String): Map<String, FolderRec>? {
        val lines = raw.split('\n')
        val v2 = lines.firstOrNull() == HEAD
        if (!v2 && lines.firstOrNull() != HEAD_V1) return null
        val endIdx = lines.indexOfLast { it.startsWith("END ") }
        if (endIdx < 0) return null
        val declared = lines[endIdx].removePrefix("END ").toIntOrNull() ?: return null
        val body = lines.subList(1, endIdx)
        if (body.size != declared) return null
        val out = LinkedHashMap<String, FolderRec>()
        for (ln in body) {
            val f = ln.split('\t'); if (f.size != (if (v2) 9 else 8)) continue
            val p = unesc(f[0]) ?: continue
            val st = runCatching { FolderStatus.valueOf(f[1]) }.getOrNull() ?: continue
            val r = runCatching { FolderRec(p, st, f[2].toLong(), f[3].toLong(), f[4].toInt(), f[5].toInt(), f[6].toInt(), f[7], if (v2) decodeDirs(f[8]) else null) }.getOrNull() ?: continue
            out[p] = if (r.status == FolderStatus.METADATA_SCANNING) r.copy(status = FolderStatus.TREE_INDEXED) else r
        }
        return out
    }
}

/** Kho trạng thái thư mục trên đĩa: một file `src_<id>.folders.txt` cho mỗi nguồn, ghi nguyên tử (tạm → đổi tên). Không đụng tới cache bài hát. */
class FolderStateStore(private val dir: File) {
    private val maps = java.util.concurrent.ConcurrentHashMap<String, Map<String, FolderRec>>()
    private fun file(id: String) = File(dir, "src_$id.folders.txt")
    /** Toàn bộ hồ sơ thư mục theo nguồn, để giao diện tự cập nhật khi một thư mục được liệt kê/đổi trạng thái. */
    val flow = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Map<String, FolderRec>>>(emptyMap())

    fun get(id: String): Map<String, FolderRec> = maps[id].orEmpty()

    fun load(id: String): Map<String, FolderRec> {
        val m = runCatching { file(id).takeIf { it.exists() }?.readText()?.let { FolderIndex.decode(it) } }.getOrNull().orEmpty()
        maps[id] = m; flow.value = flow.value + (id to m); return m
    }
    fun put(id: String, m: Map<String, FolderRec>) { maps[id] = m; flow.value = flow.value + (id to m); save(id) }
    fun update(id: String, f: (Map<String, FolderRec>) -> Map<String, FolderRec>) { synchronized(this) { put(id, f(get(id))) } }

    private fun save(id: String) {
        val f = file(id); val tmp = File(f.path + ".tmp")
        runCatching { tmp.writeText(FolderIndex.encode(get(id))); if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() } }
            .onFailure { runCatching { tmp.delete() } }
    }
    fun remove(id: String) { maps.remove(id); flow.value = flow.value - id; runCatching { file(id).delete() } }
}

/** Một file nhạc do máy chủ liệt kê trong thư mục (đã lọc tên loại trừ / không phải nhạc). */
data class Listed(val name: String, val size: Long, val mtime: Long)

/** Kết quả đối chiếu danh sách trực tiếp của một thư mục với cache. [tracks] = danh sách mới (đầy đủ) của thư mục. */
class FolderDiff(val tracks: List<Track>, val added: Int, val changed: Int, val removed: Int, val unchanged: Int)

object FolderReconcile {
    /** Các bài nằm TRỰC TIẾP trong thư mục [rel] của nguồn có tiền tố [prefix] (vd. "ftp://id/"). Không bao gồm thư mục con. */
    fun direct(all: List<Track>, prefix: String, rel: String): List<Track> =
        all.filter { it.path.startsWith(prefix) && FolderIndex.parentOf(it.path.removePrefix(prefix)) == rel }

    fun pendingFtp(all: List<Track>, metaVer: Int): Int { var n = 0; for (t in all) if (t.ver < metaVer && t.path.startsWith("ftp://")) n++; return n }

    fun pending(direct: List<Track>, metaVer: Int) = direct.filter { it.ver < metaVer }

    /**
     * Đối chiếu danh sách máy chủ với cache của thư mục: mới → bản ghi giữ chỗ ([mk]); đổi size/mtime hoặc thiếu cơ sở tin cậy → giữ thẻ cũ, ver=0;
     * không đổi → giữ nguyên; biến mất khỏi danh sách → bỏ (chỉ gọi khi liệt kê THÀNH CÔNG, nên an toàn).
     */
    fun apply(prefix: String, rel: String, existing: List<Track>, listed: List<Listed>, metaVer: Int, mk: (String, Long, Long) -> Track): FolderDiff {
        val old = existing.associateBy { it.path }
        val seen = LinkedHashMap<String, Track>(); var added = 0; var changed = 0; var same = 0
        for (l in listed) {
            val path = prefix + (if (rel.isEmpty()) l.name else "$rel/${l.name}")
            val o = old[path]
            val t = when (FtpCachePolicy.plan(o, l.size, l.mtime, metaVer)) {
                FtpCachePolicy.Plan.NEW -> { added++; mk(path, l.size, l.mtime) }
                FtpCachePolicy.Plan.REUSE -> { same++; o!! }
                FtpCachePolicy.Plan.PENDING -> { same++; o!! }
                FtpCachePolicy.Plan.STALE -> { changed++; o!!.copy(ver = 0, size = l.size, mtime = l.mtime) }
            }
            seen[path] = t
        }
        return FolderDiff(seen.values.toList(), added, changed, old.keys.count { it !in seen }, same)
    }
}
