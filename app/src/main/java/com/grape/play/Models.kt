package com.grape.play

val AUDIO_EXTS = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "oga", "opus", "dsf", "dff")
fun isAudioName(n: String) = n.substringAfterLast('.', "").lowercase() in AUDIO_EXTS

data class Track(
    val path: String, val title: String, val artist: String, val album: String,
    val genre: String, val durationMs: Long, val no: Int = 0,
    val src: String = "local", val format: String = "", val art: String = "", val dir: String = "",
    val sr: Int = 0, val bits: Int = 0, val ch: Int = 0, val kbps: Int = 0,
    /** MIME gốc do máy chủ DLNA báo (vd. thư viện WiiM); dùng lại khi gửi chính URL đó cho loa. */
    val mime: String = "",
    /** Dấu vết file lúc đọc thẻ (kích thước, thời điểm sửa) — để chỉ đọc lại file khi thật sự đổi. 0 = chưa biết (cache cũ / nguồn từ xa). */
    val size: Long = 0L, val mtime: Long = 0L,
    /** Thẻ mở rộng — chỉ ghi khi file thật sự có (0/rỗng = không có). */
    val year: Int = 0, val disc: Int = 0, val albumArtist: String = "", val composer: String = "",
    /** Phiên bản lược đồ metadata lúc đọc; bản ghi cũ hơn [Library.META_VER] sẽ được đọc lại. */
    val ver: Int = 0,
    /** Tên file (kèm đuôi) khi [path] không chứa nó (đám mây, content://). Rỗng = lấy từ đường dẫn hoặc chưa biết. */
    val file: String = "",
) {
    /** Dòng lớn và dòng nhỏ ở màn Đang phát. */
    val nowTitle: String get() = NowText.big(path, file, title)
    val nowSub: String get() = NowText.sub(nowTitle, title, artist, album)
    /** Hai dòng riêng của màn Đang phát trên điện thoại (ngắn hơn, không lặp tên bài). */
    val phoneTitle: String get() = NowText.song(nowTitle, title)
    val phoneSub: String get() = NowText.artistAlbum(artist, album)
    val folder: String get() = if (dir.isNotEmpty()) "$src|$dir" else path.substringBeforeLast('/')
    val ext: String get() = if (format.isNotEmpty()) format else path.substringAfterLast('.', "").lowercase().let { if (it.length in 1..5) it else "" }
    val sourceName: String get() = if (src == "ext") "Tệp ngoài" else if (src == "local") (if (path.startsWith("/storage/emulated") || path.startsWith("/sdcard")) (if (Device.tv) "Bộ nhớ TV" else "Bộ nhớ máy") else "USB") else SourceStore.name(src)
}

data class AudioInfo(val sampleRate: Int, val bits: Int, val channels: Int, val bitrateKbps: Int, val enc: Int = ENC_UNKNOWN) {
    companion object { const val ENC_UNKNOWN = 0; const val ENC_INT = 1; const val ENC_FLOAT = 2 }
}
data class Group(val key: String, val title: String, val subtitle: String, val tracks: List<Track>)
enum class Tab(val label: String) {
    FOLDER("Thư mục"), ALBUM("Album"), ARTIST("Nghệ sĩ"), ALBUMARTIST("Nghệ sĩ album"), YEAR("Năm"), GENRE("Thể loại"), SONG("Bài hát"),
    RECENT("Mới thêm"), HISTORY("Lịch sử"), PLAYLIST("Playlist"), FAV("Yêu thích"), HABIT("Thói quen"), SEARCH("Tìm");
    /** Tab hiển thị danh sách/khung riêng (không phải lưới nhóm album) — không dùng nút "Trộn & phát tất cả". */
    val custom: Boolean get() = this == FAV || this == HABIT || this == PLAYLIST || this == HISTORY || this == RECENT || this == SEARCH
    companion object {
        /** Các tab của Thư viện trên TV, đúng thứ tự hiển thị. Playlist có trang riêng trong menu. */
        val tv: List<Tab> = listOf(ALBUM, ARTIST, SONG, FOLDER, GENRE, FAV, HISTORY, HABIT, SEARCH)
        /** Điện thoại/máy tính bảng: giữ nguyên danh sách cũ (không có tab "Tìm" riêng — ô tìm nằm trong "Bài hát"). */
        val phone: List<Tab> = values().filter { it != SEARCH }
    }
}
/** Thiết bị đang chạy: TV hay điện thoại/máy tính bảng (đặt ở MainActivity). */
object Device { @Volatile var tv = true }
enum class Screen { NOW, LIB, PLAYLISTS, SOUND, SOURCES, OUTPUT, WIIM }

fun fmt(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%02d:%02d".format(s / 60, s % 60) }
fun khz(sr: Int) = if (sr <= 0) "—" else if (sr % 1000 == 0) "${sr / 1000} kHz" else "%.1f kHz".format(sr / 1000.0)
/** Nhãn định dạng ngắn trên bìa album: "FLAC 24/96", "DSD64"... */
fun formatBadge(t: Track): String {
    val e = t.ext.uppercase()
    if (t.ext == "dsf" || t.ext == "dff") return if (t.sr > 0) "DSD" + (t.sr / 44100) else "DSD"
    if (t.bits > 0 && t.sr > 0 && t.ext in setOf("flac", "wav", "alac", "aif", "aiff")) return "$e ${t.bits}/${if (t.sr % 1000 == 0) t.sr / 1000 else "%.1f".format(t.sr / 1000.0)}"
    if (t.kbps > 0 && t.ext == "mp3") return "$e ${t.kbps}"
    return e
}
fun channelName(n: Int) = when (n) { 0 -> "—"; 1 -> "Mono"; 2 -> "Stereo 2.0"; else -> "$n kênh" }
fun quality(t: Track, i: AudioInfo?): String {
    if (t.ext == "dsf" || t.ext == "dff") return "DSD"
    val lossless = t.ext in setOf("flac", "wav", "aif", "aiff", "alac")
    return when {
        lossless && i != null && (i.bits > 16 || i.sampleRate > 48000) -> "HI-RES LOSSLESS"
        lossless -> "LOSSLESS"
        else -> "NÉN (LOSSY)"
    }
}

/** Gốc của một file cục bộ: /storage/emulated/0 (bộ nhớ TV) hoặc /storage/XXXX-XXXX (USB / ổ cứng). */
fun localRoot(p: String): String? {
    val s = p.split('/')
    return when {
        p.startsWith("/storage/emulated/") && s.size >= 4 -> s.take(4).joinToString("/")
        p.startsWith("/storage/") && s.size >= 3 -> s.take(3).joinToString("/")
        p.startsWith("/sdcard") -> "/sdcard"
        else -> null
    }
}
fun rootLabelOf(r: String) = StorageVolumes.label(r)
fun dirLabel(dir: String): String {
    if (dir.startsWith("smb://") || dir.startsWith("ftp://")) {
        val rest = dir.substringAfter("://")
        return if (!rest.contains('/')) SourceStore.name(rest) else rest.substringAfterLast('/')
    }
    val r = localRoot(dir)
    return if (r != null && dir == r) rootLabelOf(r) else dir.substringAfterLast('/')
}
/** Các cấp thư mục hiển thị của một bài: [tên ổ/nguồn, thư mục con..., tên file]. */
fun segs(t: Track): List<String> {
    val p = t.path
    return when {
        p.startsWith("/") -> {
            val r = localRoot(p) ?: "/"
            val head = if (r == "/") "Thiết bị" else rootLabelOf(r)
            if (t.dir.isNotEmpty()) listOf(head) + t.dir.split('/') + p.substringAfterLast('/')
            else listOf(head) + p.removePrefix(r).trim('/').split('/')
        }
        p.startsWith("smb://") || p.startsWith("ftp://") -> listOf(SourceStore.name(t.src)) + p.substringAfter("://").substringAfter('/').split('/')
        else -> { val n = SourceStore.name(t.src); listOf(n) + t.dir.split('/').filter { it.isNotEmpty() && it != n } + t.title }
    }
}
