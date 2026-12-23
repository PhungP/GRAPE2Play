package com.grape.play

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/** Nguồn của bài mở từ ứng dụng khác (không thuộc thư viện, không lưu vào lịch sử). */
const val EXT_SRC = "ext"

/** Đọc ngẫu nhiên một content:// URI (cho bộ giải mã FLAC/DSD, đọc thẻ, ảnh bìa, gửi tới loa). Không chép file. */
class ContentReader(ctx: Context, uri: Uri) : RemoteReader {
    private val pfd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("Không mở được tệp")
    private val input = FileInputStream(pfd.fileDescriptor)
    private val ch = input.channel
    override val size: Long = pfd.statSize.also { if (it < 0) { runCatching { pfd.close() }; throw IOException("Nguồn này không cho đọc ngẫu nhiên; hãy tải tệp về máy trước") } }
    private val cache = java.nio.ByteBuffer.allocate(256 * 1024)
    private var bs = -1L
    private var bl = 0
    override fun read(pos: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (pos >= size) return -1
        if (bs < 0 || pos < bs || pos >= bs + bl) {
            cache.clear()
            var got = 0
            while (cache.hasRemaining()) { val r = ch.read(cache, pos + got); if (r <= 0) break; got += r }
            bs = pos; bl = got
            if (got <= 0) return -1
        }
        val n = minOf(len, (bs + bl - pos).toInt())
        System.arraycopy(cache.array(), (pos - bs).toInt(), buf, off, n)
        return n
    }
    override fun close() { runCatching { input.close() }; runCatching { pfd.close() } }
}

/** Một đầu mối cho mọi Intent mở/chia sẻ file âm thanh: kiểm tra URI → đọc thẻ → đưa vào hàng đợi hiện có → phát. */
object ExternalAudio {
    private const val TAG = "External"

    fun isExternal(i: Intent?): Boolean =
        i != null && (i.action == Intent.ACTION_VIEW && (i.scheme == "content" || i.scheme == "file") || i.action == Intent.ACTION_SEND || i.action == Intent.ACTION_SEND_MULTIPLE)

    @Suppress("DEPRECATION")
    fun uris(i: Intent): List<Uri> {
        val out = LinkedHashSet<Uri>()
        runCatching {
            when (i.action) {
                Intent.ACTION_VIEW -> i.data?.let { out += it }
                Intent.ACTION_SEND -> (i.getParcelableExtra<android.os.Parcelable>(Intent.EXTRA_STREAM) as? Uri)?.let { out += it }
                Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<android.os.Parcelable>(Intent.EXTRA_STREAM)?.forEach { (it as? Uri)?.let { u -> out += u } }
            }
            val c = i.clipData
            if (c != null) for (k in 0 until c.itemCount) c.getItemAt(k).uri?.let { out += it }
        }
        return out.filter { it.scheme == "content" || it.scheme == "file" }.take(ExternalAudioRules.MAX_FILES)
    }

    private fun displayName(ctx: Context, u: Uri): String {
        if (u.scheme == "file") return u.lastPathSegment.orEmpty()
        val n = runCatching {
            ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        return n ?: u.lastPathSegment.orEmpty().substringAfterLast('/')
    }

    private class Loaded(val tracks: List<Track>, val uris: List<Uri>, val unsupported: Int, val unreadable: Int)

    private fun load(ctx: Context, list: List<Uri>): Loaded {
        val tracks = ArrayList<Track>(); val ok = ArrayList<Uri>()
        var unsupported = 0; var unreadable = 0
        for (u in list) {
            if (ExternalAudioRules.isOwnData(u.scheme, u.authority, u.path, ctx.packageName)) { unreadable++; continue }
            val name = displayName(ctx, u)
            val mime = if (u.scheme == "content") runCatching { ctx.contentResolver.getType(u) }.getOrNull() else null
            val ext = ExternalAudioRules.extOf(name, mime)
            if (ext == null) { unsupported++; AppLog.w(TAG, "định dạng không hỗ trợ: ${mime ?: "?"} .${name.substringAfterLast('.', "")}"); continue }
            val path = if (u.scheme == "file") u.path.orEmpty() else u.toString()
            val readable = runCatching {
                if (u.scheme == "file") File(path).let { it.isFile && it.canRead() && FileInputStream(it).use { s -> s.read() >= 0 } }
                else ctx.contentResolver.openFileDescriptor(u, "r")?.use { p -> p.statSize != 0L && (p.statSize > 0 || !Decoders.isDecoded(ext)) } == true
            }.getOrDefault(false)
            if (!readable) { unreadable++; AppLog.w(TAG, "không đọc được tệp .$ext (${u.scheme}, ${u.authority ?: "-"})"); continue }
            val shown = if (name.substringAfterLast('.', "").lowercase() == ext) name else "$name.$ext"
            val meta = runCatching { Library.readMeta(path, EXT_SRC, "Tệp ngoài", shown) }.getOrElse { Track(path, name, "Không rõ nghệ sĩ", "Tệp ngoài", "Không rõ thể loại", 0L, src = EXT_SRC) }
            tracks += meta.copy(src = EXT_SRC, format = ext, mime = mime.orEmpty())
            ok += u
        }
        return Loaded(tracks, ok, unsupported, unreadable)
    }

    /** Giữ quyền đọc tạm thời sau khi Activity đóng: cấp lại cho dịch vụ phát nền của chính app (còn hiệu lực khi dịch vụ còn chạy). */
    private fun holdPermission(ctx: Context, uris: List<Uri>) {
        val content = uris.filter { it.scheme == "content" }
        if (content.isEmpty()) return
        runCatching {
            val clip = ClipData.newRawUri("audio", content.first()).apply { content.drop(1).forEach { addItem(ClipData.Item(it)) } }
            val s = Intent(ctx, PlaybackService::class.java).setAction(PlaybackService.ACTION_HOLD).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            s.clipData = clip
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(s) else ctx.startService(s)
        }.onFailure { AppLog.w(TAG, "không giữ được quyền đọc cho dịch vụ nền: ${it.javaClass.simpleName}") }
    }

    /** Gọi trên luồng chính. Trả true nếu đã bắt đầu phát. */
    suspend fun open(ctx: Context, list: List<Uri>): Boolean {
        val app = ctx.applicationContext
        val en = Lang.en.value
        fun toast(m: String) = Toast.makeText(app, m, Toast.LENGTH_LONG).show()
        if (list.isEmpty()) { toast(if (en) "No audio file in this request" else "Không có tệp âm thanh trong yêu cầu"); return false }
        val r = withContext(Dispatchers.IO) { load(app, list) }
        val bad = r.unsupported + r.unreadable
        AppLog.i(TAG, "mở từ ứng dụng khác: ${list.size} mục, phát được ${r.tracks.size}, không hỗ trợ ${r.unsupported}, không đọc được ${r.unreadable}")
        if (r.tracks.isEmpty()) {
            toast(if (r.unreadable > 0) (if (en) "Cannot read this file (permission or access)" else "Không đọc được tệp (thiếu quyền hoặc không truy cập được)")
                  else (if (en) "Unsupported audio format" else "Định dạng âm thanh không được hỗ trợ"))
            return false
        }
        if (bad > 0) toast(if (en) "$bad file(s) skipped (unsupported or unreadable)" else "Bỏ qua $bad tệp (không hỗ trợ hoặc không đọc được)")
        holdPermission(ctx, r.uris)
        withTimeoutOrNull(5000) { QueuePersist.restored.await() }   // khởi động nguội: đợi hàng đợi đã lưu rồi mới chèn, để không mất hàng đợi cũ
        Playback.openExternal(r.tracks)
        return true
    }
}
