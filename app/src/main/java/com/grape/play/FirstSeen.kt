package com.grape.play

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Ngày lần đầu thư viện thấy từng bài (mọi nguồn, kể cả NAS/DLNA/đám mây), lưu riêng khỏi cache thư viện.
 * Bài có sẵn lúc nâng cấp = 0 (không biết, không bịa ngày); bài xuất hiện sau đó nhận thời điểm thật. Xem [AddedDate].
 */
object FirstSeen {
    private val map = HashMap<String, Long>()
    private var file: File? = null
    private var ready = false
    @Volatile private var snapshot: Map<String, Long> = emptyMap()
    val rev = androidx.compose.runtime.mutableStateOf(0)

    @Synchronized fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.applicationContext.filesDir, "first_seen.json"); file = f
        if (f.exists()) runCatching {
            val o = JSONObject(f.readText()); o.keys().forEach { k -> map[k] = o.getLong(k) }; ready = true
        }
        snapshot = HashMap(map)
    }
    fun get(path: String): Long = snapshot[path] ?: 0L
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "first-seen-io").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private val writePending = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Gọi khi thư viện đổi: ghi nhận bài mới. Lần đầu (chưa có bảng) coi mọi bài hiện có là "có sẵn".
     * Đường nhanh (không có bài mới, trường hợp thường gặp): chỉ tra bảng, không tạo danh sách, không sao chép, không ghi file.
     * Khi có bài mới: ghi file ở luồng riêng, gộp các lần ghi liên tiếp (mỗi đợt quét NAS không ghi lại toàn bộ nhiều lần).
     */
    @Synchronized fun observe(tracks: List<Track>) {
        val f = file ?: return
        var ch = 0
        if (!ready) { ch = AddedDate.observe(map, tracks.map { it.path }, System.currentTimeMillis(), true) }
        else {
            val now = System.currentTimeMillis()
            for (t in tracks) if (!map.containsKey(t.path)) { map[t.path] = now; ch++ }
        }
        if (ch == 0 && ready) return
        ready = true; snapshot = HashMap(map)
        rev.value = rev.value + 1
        schedule(f)
    }

    private fun schedule(f: File) {
        if (!writePending.compareAndSet(false, true)) return   // đã có một lần ghi đang chờ: nó sẽ ghi bản mới nhất
        writer.execute {
            writePending.set(false)
            val snap = snapshot
            runCatching {
                val tmp = File(f.path + ".tmp"); val o = JSONObject(); snap.forEach { (k, v) -> o.put(k, v) }
                tmp.writeText(o.toString()); if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
            }
        }
    }
}
