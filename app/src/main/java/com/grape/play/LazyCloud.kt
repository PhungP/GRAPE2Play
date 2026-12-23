package com.grape.play

import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Quét lười (Lazy Scan) cho Google Drive / OneDrive: KHÔNG duyệt đệ quy cả Drive. Thêm / "Quét lại" chỉ liệt kê cấp đầu; mỗi thư mục chỉ được liệt kê
 * khi người dùng mở nó, bằng đúng [Cloud.list] (đã có phân trang, thử lại, làm mới token). Khối ở đây là phần THUẦN (không mạng, không Android) để test được.
 * Standard Scan (Library.scanSourceExclusive) không dùng gì ở đây.
 */
object LazyCloud {
    /** Lời nhắc ở màn Nguồn nhạc: Quét lười mới chỉ thấy thư mục, chưa có bài nào. null = không cần nhắc. */
    fun hint(lazy: Boolean, loaded: Int, folders: Int, en: Boolean): String? = when {
        !lazy || loaded > 0 || folders <= 0 -> null
        en -> "Found $folders folders, no songs loaded yet. Open Library › Folders and enter a folder to see its music."
        else -> "Đã thấy $folders thư mục, chưa tải bài nào. Vào Thư viện › Thư mục rồi mở thư mục để xem nhạc."
    }

    const val MODE = "lazy"

    /**
     * Danh sách mục của MỘT thư mục có thể chứa trùng id: "Được chia sẻ với tôi" có nhiều shortcut cùng trỏ một đích, hoặc cùng một mục do nhiều người chia sẻ.
     * LazyColumn dùng id làm khoá nên id trùng làm app sập (IllegalArgumentException: Key was already used). Giữ mục đầu tiên của mỗi id, giữ thứ tự.
     */
    fun distinctById(items: List<CloudItem>): List<CloudItem> = items.distinctBy { it.id }

    /** Đổi chế độ quét của nguồn đã đăng nhập: chỉ cần ghi lại [Source.scan] (token, thư mục gốc, cache giữ nguyên); không bao giờ cần đăng nhập lại. */
    fun withMode(s: Source, lazy: Boolean): Source = s.copy(scan = if (lazy) MODE else "")

    fun childKey(parent: String, name: String) = if (parent.isEmpty()) name else "$parent/$name"

    /** Kết quả liệt kê MỘT thư mục (có thể gộp nhiều id thư mục cùng khoá, vd. nhiều thư mục gốc). */
    class Listing(val subdirs: List<String>, val childIds: Map<String, List<String>>, val files: List<CloudFile>)

    /** Chia các mục của thư mục [key] thành thư mục con (kèm id) và file nhạc. Không đệ quy; file trùng id chỉ tính một lần. */
    fun interpret(prefix: String, srcId: String, key: String, items: List<CloudItem>, isAudio: (CloudItem) -> Boolean): Listing {
        val dirs = java.util.TreeMap<String, ArrayList<String>>(String.CASE_INSENSITIVE_ORDER)
        val files = ArrayList<CloudFile>(); val seen = HashSet<String>()
        for (x in items) {
            if (x.folder) { val l = dirs.getOrPut(x.name) { ArrayList() }; if (x.id !in l) l += x.id }
            else if (isAudio(x) && seen.add(x.id)) files += CloudFile("$prefix://$srcId/${x.id}", x.name, key, x.size, x.mtime)
        }
        return Listing(dirs.keys.toList(), dirs.entries.associate { childKey(key, it.key) to it.value.toList() }, files)
    }

    class Diff(val tracks: List<Track>, val added: Int, val changed: Int, val removed: Set<String>, val unchanged: Int)

    /**
     * Đối chiếu danh sách file TRỰC TIẾP của thư mục với cache: mới → bản ghi giữ chỗ ([mk], ver=0); đổi size/mtime → giữ thẻ cũ, ver=0 để đọc lại;
     * không đổi → giữ nguyên (kể cả thẻ đã đọc); biến mất khỏi danh sách → bỏ. Chỉ gọi khi liệt kê THÀNH CÔNG.
     */
    fun reconcile(existing: List<Track>, files: List<CloudFile>, mk: (CloudFile) -> Track): Diff {
        val old = existing.associateBy { it.path }
        val out = ArrayList<Track>(files.size); var added = 0; var changed = 0; var same = 0
        for (f in files) {
            val o = old[f.path]
            when {
                o == null -> { added++; out += mk(f) }
                DriveRules.reuse(o.size, o.mtime, f.size, f.mtime) -> {
                    same++; out += if (o.size == 0L && o.mtime == 0L && (f.size > 0L || f.mtime > 0L)) o.copy(size = f.size, mtime = f.mtime) else o
                }
                else -> { changed++; out += o.copy(ver = 0, size = f.size, mtime = f.mtime) }
            }
        }
        val keep = out.mapTo(HashSet()) { it.path }
        return Diff(out, added, changed, existing.filter { it.path !in keep }.mapTo(HashSet()) { it.path }, same)
    }

    // ---- Bản đồ khoá thư mục → id thư mục trên máy chủ (file phụ, tách khỏi cache bài hát) ----
    private const val HEAD = "GRAPE-CLOUDTREE 1"
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")

    fun encodeTree(m: Map<String, List<String>>): String = buildString {
        append(HEAD).append('\n')
        for ((k, ids) in m.toSortedMap()) append(enc(k)).append('\t').append(ids.joinToString(",") { enc(it) }).append('\n')
        append("END ").append(m.size).append('\n')
    }
    /** null nếu sai đầu/cụt (không có dòng END khớp): người gọi coi mọi thư mục là chưa biết, không xoá dữ liệu nhạc. */
    fun decodeTree(raw: String): Map<String, List<String>>? {
        val lines = raw.split('\n')
        if (lines.firstOrNull() != HEAD) return null
        val e = lines.indexOfLast { it.startsWith("END ") }; if (e < 0) return null
        val n = lines[e].removePrefix("END ").toIntOrNull() ?: return null
        val body = lines.subList(1, e); if (body.size != n) return null
        val out = LinkedHashMap<String, List<String>>()
        for (ln in body) {
            val f = ln.split('\t'); if (f.size != 2) continue
            runCatching { out[dec(f[0])] = f[1].split(',').map { dec(it) } }
        }
        return out
    }
}

/** Kho bản đồ thư mục → id của các nguồn Quét lười: một file `src_<id>.cloudtree.txt` mỗi nguồn, ghi nguyên tử. Mỗi nguồn một file nên hai tài khoản không bao giờ lẫn dữ liệu. */
class CloudTreeStore(private val dir: File) {
    private val maps = java.util.concurrent.ConcurrentHashMap<String, Map<String, List<String>>>()
    private fun file(id: String) = File(dir, "src_$id.cloudtree.txt")
    fun get(id: String): Map<String, List<String>> = maps[id] ?: runCatching { file(id).takeIf { it.exists() }?.readText()?.let { LazyCloud.decodeTree(it) } }.getOrNull().orEmpty().also { maps[id] = it }
    @Synchronized fun addAll(id: String, add: Map<String, List<String>>) {
        if (add.isEmpty()) return
        val m = get(id) + add; maps[id] = m
        val f = file(id); val tmp = File(f.path + ".tmp")
        runCatching { tmp.writeText(LazyCloud.encodeTree(m)); if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() } }.onFailure { runCatching { tmp.delete() } }
    }
    fun remove(id: String) { maps.remove(id); runCatching { file(id).delete() } }
}
