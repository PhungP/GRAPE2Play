package com.grape.play

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Lưu lại kết quả tìm ảnh bìa để không phải tìm lại: với mỗi album/thư mục đã tìm, giữ danh sách ứng viên (nguồn, link, kích thước, độ khớp)
 * kèm ảnh thu nhỏ để xem trước ngay (không cần mạng). Ảnh đầy đủ chỉ tải lại khi người dùng chọn "Dùng ảnh này".
 * Cũng nhớ danh sách album/thư mục thiếu ảnh của lần quét gần nhất. Chỉ lưu trong thư mục riêng của app (filesDir/covercache); không ghi vào file nhạc.
 * Khi ảnh bìa đã được lưu cho một nhóm ([done]) thì kết quả đã tìm của nhóm đó bị xoá.
 */
object CoverCache {
    private const val MAX_KEEP = 8
    private const val THUMB = 200

    class Entry(val key: String, val label: String, val artist: String, val repPath: String, val count: Int, val isFolder: Boolean, val at: Long, val cands: List<CoverSearch.Cand>, val query: String)

    private lateinit var dir: File
    private val lock = Any()
    private var groups = LinkedHashMap<String, JSONObject>()
    private var missingKeys = ArrayList<String>()
    private var scannedAt = 0L
    private var loaded = false

    fun init(ctx: Context) { synchronized(lock) { if (!::dir.isInitialized) dir = File(ctx.applicationContext.filesDir, "covercache").apply { mkdirs() } } }
    private fun index() = File(dir, "index.json")

    private fun load() {
        if (loaded || !::dir.isInitialized) return
        loaded = true
        runCatching {
            val f = index(); if (!f.isFile) return
            val j = JSONObject(f.readText(Charsets.UTF_8))
            scannedAt = j.optLong("scannedAt")
            j.optJSONArray("missing")?.let { a -> for (i in 0 until a.length()) missingKeys.add(a.getString(i)) }
            j.optJSONObject("groups")?.let { g -> for (k in g.keys()) g.optJSONObject(k)?.let { groups[k] = it } }
        }
    }

    private fun save() {
        if (!::dir.isInitialized) return
        runCatching {
            val j = JSONObject().put("v", 1).put("scannedAt", scannedAt).put("missing", JSONArray(missingKeys))
            val g = JSONObject(); for ((k, v) in groups) g.put(k, v); j.put("groups", g)
            val tmp = File(dir, "index.json.tmp"); tmp.writeText(j.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(index())) { index().delete(); tmp.renameTo(index()) }
        }
    }

    private fun thumbFile(key: String, i: Int) = File(dir, "${key}_$i.jpg")
    private fun deleteThumbs(key: String) { runCatching { dir.listFiles { f -> f.name.startsWith(key + "_") }?.forEach { it.delete() } } }

    private fun thumb(bytes: ByteArray): ByteArray? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sm = 1; while (o.outWidth / (sm * 2) >= THUMB && o.outHeight / (sm * 2) >= THUMB) sm *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sm }) ?: return null
        val out = ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.JPEG, 80, out); out.toByteArray()
    }.getOrNull()

    /** Ghi kết quả tìm của một nhóm (kể cả khi không có ảnh nào — để biết nhóm này đã tìm). */
    fun saveSearch(g: CoverGroup, query: String, cands: List<CoverSearch.Cand>) = synchronized(lock) {
        load(); if (!::dir.isInitialized) return@synchronized
        deleteThumbs(g.key)
        val arr = JSONArray()
        for ((i, c) in cands.take(MAX_KEEP).withIndex()) {
            val tb = thumb(c.bytes) ?: continue
            if (runCatching { thumbFile(g.key, i).writeBytes(tb) }.isFailure) continue
            arr.put(JSONObject().put("i", i).put("source", c.source).put("label", c.label).put("url", c.url).put("album", c.gotAlbum).put("artist", c.gotArtist)
                .put("w", c.w).put("h", c.h).put("kb", c.kb).put("score", c.score))
        }
        groups[g.key] = JSONObject().put("label", g.label).put("artist", g.artist).put("rep", g.rep.path).put("count", g.count).put("folder", g.isFolder)
            .put("at", System.currentTimeMillis()).put("q", query).put("cands", arr)
        save()
    }

    private fun entry(k: String, o: JSONObject): Entry {
        val arr = o.optJSONArray("cands") ?: JSONArray()
        val cs = ArrayList<CoverSearch.Cand>()
        for (n in 0 until arr.length()) {
            val c = arr.optJSONObject(n) ?: continue
            val bytes = runCatching { thumbFile(k, c.optInt("i")).readBytes() }.getOrNull() ?: continue
            cs += CoverSearch.Cand(c.optString("source"), c.optString("label"), c.optString("url"), c.optString("album"), c.optString("artist"),
                c.optInt("w"), c.optInt("h"), bytes, c.optInt("score"), false, kbOverride = c.optInt("kb"), cached = true)
        }
        return Entry(k, o.optString("label"), o.optString("artist"), o.optString("rep"), o.optInt("count"), o.optBoolean("folder"), o.optLong("at"), cs, o.optString("q"))
    }

    fun get(key: String): Entry? = synchronized(lock) { load(); groups[key]?.let { entry(key, it) } }
    fun searched(key: String): Boolean = synchronized(lock) { load(); groups.containsKey(key) }
    fun savedCount(key: String): Int = synchronized(lock) { load(); groups[key]?.optJSONArray("cands")?.length() ?: 0 }

    /** Các nhóm đã tìm, có ảnh ứng viên, và chưa được cập nhật ảnh bìa. Mới tìm nhất trước. */
    fun pending(): List<Entry> = synchronized(lock) {
        load(); groups.entries.map { entry(it.key, it.value) }.filter { it.cands.isNotEmpty() }.sortedByDescending { it.at }
    }
    fun pendingCount(): Int = synchronized(lock) { load(); groups.values.count { (it.optJSONArray("cands")?.length() ?: 0) > 0 } }

    /** Ảnh bìa đã được lưu cho nhóm này: bỏ kết quả tìm và khỏi danh sách thiếu ảnh. */
    fun done(key: String) = synchronized(lock) { load(); deleteThumbs(key); groups.remove(key); missingKeys.remove(key); save() }
    fun forget(key: String) = synchronized(lock) { load(); deleteThumbs(key); groups.remove(key); save() }
    fun clearSearches() = synchronized(lock) { load(); for (k in groups.keys.toList()) deleteThumbs(k); groups.clear(); save() }

    /** Danh sách nhóm thiếu ảnh của lần quét gần nhất (để không phải quét lại). */
    fun saveMissing(list: List<CoverGroup>) = synchronized(lock) {
        load(); if (!::dir.isInitialized) return@synchronized
        scannedAt = System.currentTimeMillis(); missingKeys = ArrayList(list.map { it.key })
        for (g in list) if (!groups.containsKey(g.key)) groups[g.key] = JSONObject().put("label", g.label).put("artist", g.artist).put("rep", g.rep.path).put("count", g.count).put("folder", g.isFolder)
            .put("at", 0L).put("q", "").put("cands", JSONArray()).put("noSearch", true)
        save()
    }
    fun scannedAt(): Long = synchronized(lock) { load(); scannedAt }
    fun hasMissing(): Boolean = synchronized(lock) { load(); missingKeys.isNotEmpty() }

    /** Dựng lại danh sách nhóm thiếu ảnh từ lần quét trước, đối chiếu với thư viện hiện tại (bỏ nhóm không còn bài, hoặc nay đã có ảnh bìa người dùng). */
    fun restoreMissing(lib: List<Track>): List<CoverGroup> = synchronized(lock) {
        load()
        val byPath = HashMap<String, Track>(); val want = missingKeys.mapNotNull { groups[it]?.optString("rep") }.toHashSet()
        for (t in lib) if (t.path in want) byPath[t.path] = t
        missingKeys.mapNotNull { k ->
            val o = groups[k] ?: return@mapNotNull null
            val rep = byPath[o.optString("rep")] ?: return@mapNotNull null
            if (Covers.hasUser(rep)) null else CoverGroup(k, o.optString("label"), o.optString("artist"), rep, o.optInt("count"), o.optBoolean("folder"))
        }.sortedBy { TextFold.fold(it.label) }
    }

    /** Dựng [CoverGroup] của một mục đã lưu (null nếu bài đại diện không còn trong thư viện). */
    fun group(e: Entry, lib: List<Track>): CoverGroup? {
        val rep = lib.firstOrNull { it.path == e.repPath } ?: return null
        return CoverGroup(e.key, e.label, e.artist, rep, e.count, e.isFolder)
    }

    /** Tải ảnh đầy đủ của một ứng viên đã lưu (cần mạng). */
    fun fetchFull(c: CoverSearch.Cand): CoverSearch.Cand? {
        val b = CoverSearch.fetchFull(c.url) ?: return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        if (o.outWidth <= 0) return null
        return CoverSearch.Cand(c.source, c.label, c.url, c.gotAlbum, c.gotArtist, o.outWidth, o.outHeight, b, c.score, false)
    }
}
