package com.grape.play

import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import org.apache.commons.net.util.TrustManagerUtils
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.time.Duration
import javax.net.ssl.SSLException

/**
 * NAS qua FTP / FTPS tường minh (KHÔNG phải SFTP — SFTP là giao thức SSH khác hẳn, chưa hỗ trợ).
 * Nguồn: host = "máy" hoặc "máy:cổng"; share = "ftp" | "ftps"; root = thư mục gốc (mặc định "/"); url = "" (chế độ passive, mặc định) | "active"; user/pass.
 * Đường dẫn bài: ftp://{sourceId}/{đường dẫn tương đối}. Không bao giờ ghi mật khẩu vào log hoặc thông báo lỗi.
 */
class FtpConfig(
    val host: String, val port: Int = 21, val user: String = "", val pass: String = "",
    val ftps: Boolean = false, val passive: Boolean = true, val root: String = "/",
    val connectTimeoutMs: Int = 10_000, val controlTimeoutMs: Int = 20_000, val dataTimeoutMs: Int = 30_000,
) {
    companion object {
        fun from(s: Source): FtpConfig {
            val h = s.host.trim(); val i = h.lastIndexOf(':')
            val hasPort = i > 0 && h.substring(i + 1).toIntOrNull() != null
            val host = if (hasPort) h.substring(0, i) else h
            val port = if (hasPort) h.substring(i + 1).toInt() else 21
            return FtpConfig(host, port, s.user, s.pass, s.share.equals("ftps", true), !s.url.equals("active", true), s.root.ifBlank { "/" })
        }
    }
}

/** Sai tài khoản/mật khẩu (530) — thông điệp có "authentication" để [ScanState.classifyError] xếp vào AUTH_FAILED. */
class FtpAuthException(msg: String) : IOException(msg)

/** Một mục trong thư mục FTP. [mtime] = 0 nếu server không cung cấp. */
class FtpEntry(val name: String, val dir: Boolean, val size: Long, val mtime: Long, val symlink: Boolean = false)

/** Đường dẫn ftp://{id}/{rel} và ghép với thư mục gốc. Thuần, có test. */
object FtpPaths {
    /** (id nguồn, đường dẫn tương đối không có '/' đầu). Không phải ftp:// → null. */
    fun parse(path: String): Pair<String, String>? {
        if (!path.startsWith("ftp://")) return null
        val r = path.removePrefix("ftp://")
        val id = r.substringBefore('/')
        if (id.isEmpty()) return null
        return id to r.substringAfter('/', "")
    }
    fun uriPath(id: String, rel: String) = "ftp://$id/$rel"
    /** Ghép thư mục gốc + đường dẫn tương đối; từ chối ".." để không thoát khỏi thư mục gốc. */
    fun join(root: String, rel: String): String {
        val parts = (root.split('/') + rel.split('/')).filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) throw IOException("Đường dẫn FTP không hợp lệ")
        return "/" + parts.joinToString("/")
    }
}

/**
 * Một phiên FTP (một kết nối điều khiển). KHÔNG an toàn cho nhiều luồng: mỗi reader/lần quét tự có phiên riêng.
 * FTPS: explicit (AUTH TLS) + PBSZ 0 + PROT P (kênh dữ liệu mã hoá); xác minh chứng chỉ theo kho tin cậy của hệ thống và tên máy; lỗi TLS → báo lỗi, KHÔNG tự hạ xuống FTP thường.
 */
class FtpConn(val cfg: FtpConfig) : Closeable {
    private var client: FTPClient? = null
    private var pending = false          // đang có lệnh truyền dữ liệu chưa hoàn tất (stream đang mở)
    @Volatile private var closed = false
    var restUnsupported = false; private set

    val isOpen get() = client?.isConnected == true && !closed

    fun connect() {
        close0()
        closed = false
        val c: FTPClient = if (cfg.ftps) FTPSClient("TLS", false).also {
            it.setTrustManager(TrustManagerUtils.getDefaultTrustManager(null))   // chuỗi chứng chỉ đầy đủ (mặc định của commons-net chỉ kiểm hạn dùng)
            it.setEndpointCheckingEnabled(true)                                  // tên máy phải khớp chứng chỉ
        } else FTPClient()
        c.connectTimeout = cfg.connectTimeoutMs
        c.defaultTimeout = cfg.controlTimeoutMs
        c.controlEncoding = "UTF-8"
        c.setAutodetectUTF8(true)
        c.setDataTimeout(Duration.ofMillis(cfg.dataTimeoutMs.toLong()))
        try {
            c.connect(cfg.host, cfg.port)
            c.soTimeout = cfg.controlTimeoutMs
            if (!FTPReply.isPositiveCompletion(c.replyCode)) throw IOException("FTP từ chối kết nối: ${c.replyString.trim()}")
            val user = cfg.user.ifEmpty { "anonymous" }
            if (!c.login(user, if (cfg.user.isEmpty()) "anonymous@" else cfg.pass)) throw FtpAuthException("FTP authentication failed (${c.replyCode}): sai tài khoản hoặc mật khẩu")
            if (c is FTPSClient) { c.execPBSZ(0); c.execPROT("P") }
            if (!c.setFileType(FTP.BINARY_FILE_TYPE)) throw IOException("FTP không đặt được chế độ nhị phân: ${c.replyString.trim()}")
            if (cfg.passive) c.enterLocalPassiveMode() else c.enterLocalActiveMode()
        } catch (e: SSLException) {
            runCatching { c.disconnect() }
            throw IOException("FTPS: không thiết lập/xác minh được kết nối TLS (${e.message?.take(120)}) — không tự hạ xuống FTP thường", e)
        } catch (e: Exception) { runCatching { c.disconnect() }; throw e }
        client = c; pending = false
    }

    private fun cl(): FTPClient = client?.takeIf { it.isConnected && !closed } ?: throw IOException("FTP chưa kết nối")

    /** Kích thước file: SIZE, nếu server không hỗ trợ thì tra trong thư mục cha. -1 nếu không biết. */
    fun size(path: String): Long {
        val c = cl()
        val sz = c.getSize(path)
        if (sz != null && FTPReply.isPositiveCompletion(c.replyCode)) sz.trim().toLongOrNull()?.let { return it }
        val dir = path.substringBeforeLast('/', "/").ifEmpty { "/" }; val name = path.substringAfterLast('/')
        return list(dir).firstOrNull { it.name == name && !it.dir }?.size ?: -1L
    }

    /** Liệt kê thư mục: MLSD nếu server hỗ trợ, ngược lại LIST. Tên file giải mã UTF-8. */
    fun list(dir: String): List<FtpEntry> {
        val c = cl()
        var arr: Array<FTPFile>? = null
        if (c.hasFeature("MLST")) {
            val a = c.mlistDir(dir)
            if (FTPReply.isPositiveCompletion(c.replyCode)) arr = a
        }
        if (arr == null) {
            arr = try { c.listFiles(dir) } catch (e: IOException) {
                // Server không trả lời SYST nên không đoán được định dạng LIST: coi là kiểu Unix (phổ biến nhất ở NAS) và thử lại một lần
                if (e.message?.contains("system type", true) != true) throw e
                c.configure(org.apache.commons.net.ftp.FTPClientConfig(org.apache.commons.net.ftp.FTPClientConfig.SYST_UNIX)); c.listFiles(dir)
            }
            if (!FTPReply.isPositiveCompletion(c.replyCode)) throw IOException("FTP không liệt kê được thư mục: ${c.replyString.trim()}")
        }
        val out = ArrayList<FtpEntry>()
        for (f in arr ?: emptyArray()) {
            val n = f.name ?: continue
            if (n == "." || n == ".." || n.isEmpty()) continue
            val name = n.substringAfterLast('/')
            out += FtpEntry(name, f.isDirectory, if (f.isDirectory) 0L else f.size.coerceAtLeast(0L), f.timestamp?.timeInMillis ?: 0L, f.isSymbolicLink)
        }
        return out
    }

    /**
     * Mở luồng dữ liệu từ byte [pos] (REST + RETR). Chỉ MỘT luồng tại một thời điểm trên phiên này.
     * Server không hỗ trợ REST → đọc từ đầu rồi bỏ [pos] byte (chậm nhưng đúng).
     */
    fun open(path: String, pos: Long): InputStream {
        val c = cl()
        check(!pending) { "FTP: còn luồng dữ liệu chưa đóng" }
        var skip = 0L
        if (pos > 0 && !restUnsupported) c.restartOffset = pos
        var ins = c.retrieveFileStream(path)
        if (ins == null && pos > 0 && !restUnsupported && c.replyCode in 500..504) {
            restUnsupported = true; c.restartOffset = 0
            ins = c.retrieveFileStream(path)
        }
        if (ins == null) throw IOException("FTP không mở được file: ${c.replyString.trim()}")
        pending = true
        if (pos > 0 && restUnsupported) skip = pos
        while (skip > 0) { val k = ins.skip(skip); if (k <= 0) break; skip -= k }
        return ins
    }

    /** Luồng đã đọc hết: nhận phản hồi 226 để phiên dùng tiếp được. */
    fun finish(): Boolean { val c = client ?: return false; pending = false; return runCatching { c.completePendingCommand() }.getOrDefault(false) }

    /** Đóng luồng giữa chừng: bỏ cả kết nối (đáng tin hơn ABOR, nhiều NAS phản hồi sai); lần đọc sau tự dựng lại. */
    fun abandon() { close0() }

    private fun close0() { pending = false; val c = client; client = null; if (c != null) { runCatching { if (c.isConnected) c.disconnect() } } }
    override fun close() { closed = true; close0() }
}

/**
 * Đọc file FTP theo vị trí byte, giữ MỘT kết nối và một luồng đọc tuần tự; tua = mở lại luồng bằng REST (đóng luồng cũ).
 * Rớt kết nối giữa lần đọc: dựng lại kết nối, mở lại tại đúng vị trí và đọc lại ĐÚNG một lần. Không tải file về RAM/đĩa.
 */
class FtpReader(
    private val cfg: FtpConfig, private val path: String,
    private val factory: (FtpConfig) -> FtpConn = { FtpConn(it) }, private val log: (String) -> Unit = { AppLog.w("FTP", it) },
) : RemoteReader {
    private var conn: FtpConn = factory(cfg)
    private var ins: InputStream? = null
    private var spos = -1L
    override val size: Long = try { conn.connect(); conn.size(path) } catch (e: Exception) { conn.close(); throw e }

    private fun closeStream(clean: Boolean = false) {
        val s = ins; ins = null; spos = -1
        if (s != null) { runCatching { s.close() }; if (clean) conn.finish() else conn.abandon() }
    }

    override fun read(pos: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (size > 0 && pos >= size) return -1
        if (len == 0) return 0
        var attempt = 0
        while (true) {
            try {
                if (ins == null || spos != pos) {
                    closeStream()
                    if (!conn.isOpen) conn.connect()
                    ins = conn.open(path, pos); spos = pos
                }
                val n = ins!!.read(buf, off, len)
                if (n < 0) {
                    // Luồng kết thúc SỚM (rớt kết nối êm): chưa tới cuối file thì là lỗi để kết nối lại, không phải hết file
                    if (size > 0 && spos < size) throw IOException("FTP: luồng dữ liệu kết thúc sớm @$spos/$size")
                    closeStream(clean = true); return -1
                }
                spos += n
                return n
            } catch (e: IOException) {
                closeStream()
                if (e is FtpAuthException || attempt >= 1) throw e
                attempt++
                log("đọc lỗi @$pos (${e.javaClass.simpleName}: ${e.message?.take(100)}) — kết nối lại và đọc lại: ${path.takeLast(60)}")
                runCatching { conn.connect() }
            }
        }
    }

    override fun close() { closeStream(); conn.close() }
}
