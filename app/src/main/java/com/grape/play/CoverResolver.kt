package com.grape.play

/**
 * Khoá cache ảnh bìa. Ba loại ảnh có khoá RIÊNG, không bao giờ dùng chung:
 *  - ảnh người dùng chọn: theo nhóm nghệ sĩ + album (`userId`), áp dụng cho cả album như trước;
 *  - ảnh riêng của một file (nhúng / DLNA): theo nguồn + đường dẫn + kích thước + thời điểm sửa,
 *    nên file đổi nội dung thì khoá đổi theo và ảnh cũ không bị dùng lại;
 *  - ảnh thư mục (cover.jpg…): theo nguồn + thư mục, chỉ là phương án dự phòng dùng chung.
 */
object CoverKeys {
    fun user(userId: String) = "u|$userId"
    fun track(t: Track) = "t|${t.src}|${t.path}|${t.size}|${t.mtime}"
    fun folder(t: Track) = "d|${t.src}|${t.folder}"
}

/**
 * Thứ tự ưu tiên: ảnh người dùng → ảnh riêng của file → ảnh thư mục dùng chung.
 * Thuần Kotlin (không phụ thuộc Android) để kiểm thử trên JVM; [Covers] truyền vào các bộ đọc thật.
 * Bộ nhớ đệm LRU theo số byte; "không có ảnh" cũng được nhớ nhưng theo đúng khoá của loại ảnh đó.
 */
class CoverResolver<B : Any>(
    private val maxBytes: Long,
    private val sizeOf: (B) -> Int,
    private val userId: (Track) -> String,
    private val loadUser: (Track) -> B?,
    private val loadOwn: (Track) -> B?,
    private val loadFolder: (Track) -> B?,
    private val hasUser: (Track) -> Boolean,
) {
    private val lru = object : LinkedHashMap<String, B>(64, 0.75f, true) {}
    private var bytes = 0L
    private val none = HashSet<String>()
    /** Lần tải LỖI (mạng/quyền/đang quá tải — khác "không có ảnh"): không nhớ vĩnh viễn là "không có ảnh", chỉ tạm nghỉ [RETRY_MS] rồi thử lại. */
    private val failAt = HashMap<String, Long>()
    @Volatile var clock: () -> Long = { System.currentTimeMillis() }
    companion object { const val RETRY_MS = 20_000L }
    @Synchronized private fun coolingDown(k: String): Boolean { val t = failAt[k] ?: return false; if (clock() - t >= RETRY_MS) { failAt.remove(k); return false }; return true }
    @Synchronized private fun markFailed(k: String) { failAt[k] = clock() }
    /** Có lớp ảnh nào của bài này vừa tải lỗi (nên thử lại sau) không. */
    @Synchronized fun hasTransientFailure(t: Track): Boolean = failAt.containsKey(CoverKeys.track(t)) || failAt.containsKey(CoverKeys.folder(t))

    @Synchronized private fun cached(k: String): B? = lru[k]
    @Synchronized private fun isNone(k: String) = k in none
    @Synchronized private fun put(k: String, b: B?) {
        if (b == null) { none.add(k); return }
        lru.put(k, b)?.let { bytes -= sizeOf(it) }
        bytes += sizeOf(b)
        val it = lru.entries.iterator()
        while (bytes > maxBytes && it.hasNext() && lru.size > 1) { val e = it.next(); bytes -= sizeOf(e.value); it.remove() }
    }
    @Synchronized fun drop(k: String) { lru.remove(k)?.let { bytes -= sizeOf(it) }; none.remove(k) }
    @Synchronized fun clear() { lru.clear(); none.clear(); failAt.clear(); bytes = 0 }

    private fun layer(k: String, load: () -> B?): B? {
        cached(k)?.let { return it }
        if (isNone(k) || coolingDown(k)) return null
        val b = try { load() } catch (e: Exception) { markFailed(k); return null }
        put(k, b)
        return b
    }

    fun get(t: Track): B? {
        if (hasUser(t)) layer(CoverKeys.user(userId(t))) { loadUser(t) }?.let { return it }
        layer(CoverKeys.track(t)) { loadOwn(t) }?.let { return it }
        return layer(CoverKeys.folder(t)) { loadFolder(t) }
    }

    /** Gọi khi người dùng đặt/bỏ ảnh: chỉ xoá khoá ảnh người dùng của nhóm đó, không đụng ảnh riêng của file. */
    fun invalidateUser(t: Track) = drop(CoverKeys.user(userId(t)))
}
