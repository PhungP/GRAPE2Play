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
    /** Gọi khi thư viện đã nạp xong cache: ghi nhận bài mới. Lần đầu (chưa có bảng) coi mọi bài hiện có là "có sẵn". */
    @Synchronized fun observe(tracks: List<Track>) {
        val f = file ?: return
        val ch = AddedDate.observe(map, tracks.map { it.path }, System.currentTimeMillis(), !ready)
        if (ch == 0 && ready) return
        ready = true; snapshot = HashMap(map)
        runCatching {
            val tmp = File(f.path + ".tmp"); val o = JSONObject(); map.forEach { (k, v) -> o.put(k, v) }
            tmp.writeText(o.toString()); if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
        }
        rev.value = rev.value + 1
    }
}
