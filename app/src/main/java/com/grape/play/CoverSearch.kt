package com.grape.play

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Tìm ảnh bìa từ các nguồn công khai, miễn phí, KHÔNG cần khoá và KHÔNG dùng AI:
 *  • Deezer (api.deezer.com) — album và bài hát, ảnh đến 1000×1000.
 *  • iTunes / Apple Music Search — album, ảnh đến 1000×1000 (thử cả kho Mỹ và Việt Nam).
 *  • MusicBrainz + Cover Art Archive — kho ảnh cộng đồng, ảnh đến 1200 px.
 * Mỗi kết quả giữ tên nguồn, tên album/nghệ sĩ nguồn trả về, kích thước thật (đo từ ảnh đã tải) và dung lượng để người dùng chọn.
 * Câu tìm dựng từ tên bài, nghệ sĩ, album và tên file, cả có dấu lẫn không dấu ([MediaQuery]). Ảnh chỉ được lưu khi người dùng xác nhận ([Covers.setUser]).
 * Đã kiểm tra: phần dựng câu tìm và chấm điểm (unit test). Chưa kiểm tra: kết quả thật của từng nguồn trên thiết bị.
 */
object CoverSearch {
    class Want(val title: String, val artist: String, val album: String, val fileName: String)
    class Cand(
        val source: String, val label: String, val url: String, val gotAlbum: String, val gotArtist: String,
        val w: Int, val h: Int, val bytes: ByteArray, val score: Int, val placeholder: Boolean,
        /** Ứng viên đã lưu từ lần tìm trước: [bytes] chỉ là ảnh thu nhỏ để xem trước; [kbOverride] là dung lượng ảnh gốc. */
        val kbOverride: Int = -1, val cached: Boolean = false,
    ) {
        val square: Boolean get() = w > 0 && h > 0 && abs(w - h) <= maxOf(2, min(w, h) / 50)
        val kb: Int get() = if (kbOverride >= 0) kbOverride else (bytes.size + 512) / 1024
        val title: String get() = listOf(gotArtist, gotAlbum).filter { it.isNotBlank() }.joinToString(" — ")
    }

    private const val UA = "GRAPEPlay/3.2 (grape2play@gmail.com)"   // MusicBrainz yêu cầu User-Agent có thông tin liên hệ
    private const val MAX_BYTES = 6_000_000
    private const val MIN_SIDE = 150
    private const val MAX_CANDS = 14

    private class Hit(val source: String, val label: String, val url: String, val album: String, val artist: String)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun fetch(url: String): ByteArray? = Http.client.newCall(Request.Builder().url(url).header("User-Agent", UA).build()).execute().use { r ->
        val b = r.body
        if (!r.isSuccessful || b == null || b.contentLength() > MAX_BYTES) null else b.bytes().takeIf { it.size in 1..MAX_BYTES }
    }
    internal fun fetchFull(url: String): ByteArray? = runCatching { fetch(url) }.getOrNull()
    private fun json(url: String): JSONObject? = runCatching { fetch(url)?.let { JSONObject(String(it, Charsets.UTF_8)) } }.getOrNull()

    private fun deezer(q: String): List<Hit> {
        val out = ArrayList<Hit>()
        json("https://api.deezer.com/search/album?q=${enc(q)}&limit=6")?.optJSONArray("data")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val u = o.optString("cover_xl").ifEmpty { o.optString("cover_big") }
                if (u.isNotEmpty()) out += Hit("deezer", "Deezer", u, o.optString("title"), o.optJSONObject("artist")?.optString("name").orEmpty())
            }
        }
        json("https://api.deezer.com/search?q=${enc(q)}&limit=4")?.optJSONArray("data")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue; val al = o.optJSONObject("album") ?: continue
                val u = al.optString("cover_xl").ifEmpty { al.optString("cover_big") }
                if (u.isNotEmpty()) out += Hit("deezer", "Deezer", u, al.optString("title"), o.optJSONObject("artist")?.optString("name").orEmpty())
            }
        }
        return out
    }

    private fun itunes(q: String, country: String?): List<Hit> {
        val out = ArrayList<Hit>()
        val u = "https://itunes.apple.com/search?term=${enc(q)}&media=music&entity=album&limit=6" + (if (country != null) "&country=$country" else "")
        json(u)?.optJSONArray("results")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val art = o.optString("artworkUrl100").takeIf { it.isNotEmpty() } ?: continue
                out += Hit("itunes", "iTunes / Apple Music", art.replace("100x100bb", "1000x1000bb").replace("100x100", "1000x1000"), o.optString("collectionName"), o.optString("artistName"))
            }
        }
        return out
    }

    private fun musicbrainz(want: Want, q: String): List<Hit> {
        val art = if (MediaQuery.unknown(want.artist)) "" else want.artist
        val alb = if (MediaQuery.unknown(want.album)) "" else want.album
        val query = if (alb.isNotEmpty()) "release:\"${alb.replace("\"", "")}\"" + (if (art.isNotEmpty()) " AND artist:\"${art.replace("\"", "")}\"" else "") else q
        val rel = json("https://musicbrainz.org/ws/2/release/?query=${enc(query)}&fmt=json&limit=4")?.optJSONArray("releases") ?: return emptyList()
        val out = ArrayList<Hit>()
        for (i in 0 until min(rel.length(), 3)) {
            val o = rel.optJSONObject(i) ?: continue
            val id = o.optString("id").takeIf { it.isNotEmpty() } ?: continue
            val credit = o.optJSONArray("artist-credit")?.optJSONObject(0)?.optString("name").orEmpty()
            out += Hit("musicbrainz", "MusicBrainz / Cover Art Archive", "https://coverartarchive.org/release/$id/front-1200", o.optString("title"), credit)
        }
        return out
    }

    /** Đo kích thước thật và phát hiện ảnh trống (một màu / gần như không chi tiết). */
    private fun inspect(h: Hit, bytes: ByteArray, want: Want): Cand? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth < MIN_SIDE || o.outHeight < MIN_SIDE) return null
        var flat = bytes.size < 3000
        if (!flat) {
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = maxOf(1, min(o.outWidth, o.outHeight) / 96) })
            if (bmp != null) {
                val sm = Bitmap.createScaledBitmap(bmp, 24, 24, true)
                val lum = DoubleArray(24 * 24) { i -> val c = sm.getPixel(i % 24, i / 24); 0.299 * ((c shr 16) and 255) + 0.587 * ((c shr 8) and 255) + 0.114 * (c and 255) }
                val mean = lum.average()
                flat = sqrt(lum.sumOf { (it - mean) * (it - mean) } / lum.size) < 8.0
            }
        }
        val score = MediaQuery.score(want.title, want.artist, want.album, h.album, h.artist, h.album)
        return Cand(h.source, h.label, h.url, h.album, h.artist, o.outWidth, o.outHeight, bytes, score, flat)
    }

    /**
     * Tìm theo các câu [queries] (xem [MediaQuery.queries]); trả về ứng viên không trùng, KHÔNG gồm ảnh trống, sắp theo độ khớp rồi độ phân giải.
     * [onProgress] báo bước đang làm (hiện cho người dùng). Một nguồn lỗi/chậm không làm hỏng các nguồn khác.
     */
    suspend fun search(want: Want, queries: List<String>, onProgress: (String) -> Unit = {}): List<Cand> = withContext(Dispatchers.IO) {
        val qs = queries.take(4)
        val hits = LinkedHashMap<String, Hit>()
        fun add(l: List<Hit>) { for (h in l) hits.putIfAbsent(h.url, h) }
        coroutineScope {
            val a = async { withTimeoutOrNull(25_000) { for (q in qs) { onProgress("Deezer: $q"); runCatching { deezer(q) }.getOrNull()?.let { add(it) } } } }
            val b = async { withTimeoutOrNull(25_000) { for ((i, q) in qs.withIndex()) { onProgress("iTunes: $q"); runCatching { itunes(q, null) }.getOrNull()?.let { add(it) }; if (i == 0) runCatching { itunes(q, "VN") }.getOrNull()?.let { add(it) } } } }
            val c = async { withTimeoutOrNull(25_000) { for ((i, q) in qs.take(2).withIndex()) { if (i > 0) delay(1100); onProgress("MusicBrainz: $q"); runCatching { musicbrainz(want, q) }.getOrNull()?.let { add(it) } } } }
            a.await(); b.await(); c.await()
        }
        // Khớp nhất lên đầu trước khi cắt số ảnh phải tải
        val ranked = hits.values.map { it to MediaQuery.score(want.title, want.artist, want.album, it.album, it.artist, it.album) }.sortedByDescending { it.second }.take(MAX_CANDS).map { it.first }
        onProgress("Đang tải và đo ${ranked.size} ảnh…")
        val sem = Semaphore(4)
        val cands = coroutineScope {
            ranked.map { h -> async { sem.withPermit { withTimeoutOrNull(20_000) { runCatching { fetch(h.url)?.let { inspect(h, it, want) } }.getOrNull() } } } }.awaitAll()
        }.filterNotNull()
        val seen = HashSet<Int>()
        cands.filter { !it.placeholder && seen.add(it.bytes.contentHashCode()) }
            .sortedWith(compareByDescending<Cand> { it.score }.thenByDescending { min(it.w, it.h) })
    }
}
