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

/** Bộ đếm lệnh/kết nối của MỘT lần quét FTP (chỉ số đếm và thời gian — không chứa tài khoản, mật khẩu, đường dẫn hay nội dung file). */
class FtpStats {
    val connects = java.util.concurrent.atomic.AtomicInteger(); val reconnects = java.util.concurrent.atomic.AtomicInteger()
    val mlsd = java.util.concurrent.atomic.AtomicInteger(); val list = java.util.concurrent.atomic.AtomicInteger()
    val size = java.util.concurrent.atomic.AtomicInteger(); val mdtm = java.util.concurrent.atomic.AtomicInteger()   // MDTM: app không bao giờ gọi (mtime lấy từ MLSD/LIST)
    val sizeHinted = java.util.concurrent.atomic.AtomicInteger()   // lần KHÔNG gọi SIZE vì đã biết kích thước từ discovery
    val softReleases = java.util.concurrent.atomic.AtomicInteger(); val skipForward = java.util.concurrent.atomic.AtomicInteger()
    val connectNs = java.util.concurrent.atomic.AtomicLong()      // tổng thời gian kết nối + xác thực
    fun toLine() = "ftp[connects=${connects.get()} reconnects=${reconnects.get()} connectMs=${connectNs.get() / 1_000_000} mlsd=${mlsd.get()} list=${list.get()} size=${size.get()} mdtm=${mdtm.get()} sizeHinted=${sizeHinted.get()} softRelease=${softReleases.get()} skipForward=${skipForward.get()}]"
}

/**
 * Quy tắc dùng lại thẻ nhạc đã cache cho FTP — chặt hơn [DriveRules.reuse] (nơi 0/0 = "chưa biết" thì dùng lại):
 * chỉ dùng lại khi bản ghi cũ đọc ở phiên bản lược đồ hiện hành, CÓ kích thước đã biết và khớp, và mtime khớp.
 * Server không báo mtime (cả hai bằng 0): dựa vào kích thước khớp (cách dự phòng, ghi rõ). Server không báo cả kích thước: luôn đọc lại (không có cơ sở xác minh).
 * Bản ghi cũ chưa có size/mtime (cache cũ) → đọc lại một lần rồi lưu dấu vết.
 */
object FtpCachePolicy {
    /** Việc cần làm với một file FTP sau khi liệt kê (Tree Scan), KHÔNG đọc nội dung file. */
    enum class Plan {
        /** Đã có thẻ đầy đủ, size+mtime khớp: dùng nguyên. */ REUSE,
        /** File chưa từng có trong cache: tạo bản ghi giữ chỗ (ver=0), thẻ nhạc đọc khi người dùng mở thư mục. */ NEW,
        /** Đã là bản giữ chỗ (ver<META_VER) và file không đổi: giữ nguyên, không đọc. */ PENDING,
        /** Có trong cache nhưng file đổi, hoặc không đủ cơ sở tin cậy (thiếu size/mtime): giữ thẻ cũ, đánh dấu ver=0, đọc lại sau. */ STALE
    }
    fun plan(o: Track?, size: Long, mtime: Long, metaVer: Int): Plan = when {
        o == null -> Plan.NEW
        reuse(o, size, mtime, metaVer) -> Plan.REUSE
        o.ver < metaVer && o.size > 0 && size > 0 && o.size == size && o.mtime == mtime -> Plan.PENDING
        else -> Plan.STALE
    }
    fun reuse(o: Track?, size: Long, mtime: Long, metaVer: Int): Boolean =
        o != null && o.ver >= metaVer && o.size > 0 && size > 0 && o.size == size && o.mtime == mtime
}

/**
 * Phiên đọc thẻ nhạc của MỘT lần quét: một nhóm kết nối FTP dùng lại giữa các file (mỗi kết nối chỉ một lệnh tại một thời điểm, không chia sẻ giữa luồng),
 * kích thước đã biết từ discovery (khỏi gọi SIZE) và bộ đếm. Chỉ luồng đang đọc thẻ trong [within] mới dùng nhóm này — việc phát nhạc luôn có kết nối riêng.
 */
class FtpScanSession(val cfg: FtpConfig, workers: Int, val stats: FtpStats = FtpStats()) : Closeable {
    val pool = FtpPool(cfg, workers.coerceIn(1, 4), stats)
    private val sizes = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun hint(absPath: String, size: Long) { if (size > 0) sizes[absPath] = size }
    fun sizeOf(absPath: String): Long = sizes[absPath] ?: -1L
    fun <T> within(block: () -> T): T { val prev = current.get(); current.set(this); try { return block() } finally { current.set(prev) } }
    override fun close() { pool.close(); sizes.clear() }
    companion object { private val current = ThreadLocal<FtpScanSession?>(); fun active(): FtpScanSession? = current.get() }
}

/** Nhóm kết nối tạo lười, tối đa [limit]. Server từ chối kết nối thêm (đầy) → hạ giới hạn xuống số kết nối đang có, không làm hỏng lần quét. */
class FtpPool(val cfg: FtpConfig, limit: Int, val stats: FtpStats?) : Closeable {
    @Volatile var limit = limit; private set
    @Volatile var softDisabled = false          // một lần "đóng luồng mềm" thất bại → các lần sau dùng cách bỏ kết nối
    private val idle = java.util.concurrent.LinkedBlockingDeque<FtpConn>()
    private val all = java.util.concurrent.CopyOnWriteArrayList<FtpConn>()
    private var created = 0
    @Volatile private var closed = false
    val leasedNow = java.util.concurrent.atomic.AtomicInteger(); val peakLeased = java.util.concurrent.atomic.AtomicInteger()

    fun lease(): FtpConn {
        while (true) {
            if (closed) throw IOException("FTP: nhóm kết nối đã đóng")
            idle.pollFirst()?.let { return taken(it) }
            var fresh: FtpConn? = null
            synchronized(this) { if (created < limit) { created++; fresh = FtpConn(cfg, stats).also { it.owner = this; all += it } } }
            val c = fresh
            if (c != null) {
                try { c.connect(); return taken(c) } catch (e: IOException) {
                    synchronized(this) { created--; all.remove(c); if (created >= 1) { limit = created; runCatching { AppLog.i("FTP", "server không nhận thêm kết nối — giới hạn còn $created") } } }
                    c.hardClose()
                    if (created < 1) throw e
                }
            } else idle.pollFirst(200, java.util.concurrent.TimeUnit.MILLISECONDS)?.let { return taken(it) }
        }
    }
    /** Đếm số kết nối đang mượn. (Không tăng bộ đếm TRONG lambda của updateAndGet: lambda có thể bị gọi lại khi tranh chấp CAS → đếm dư → peakLeased vượt số luồng.) */
    private fun taken(c: FtpConn): FtpConn { val n = leasedNow.incrementAndGet(); peakLeased.accumulateAndGet(n) { x, y -> maxOf(x, y) }; return c }
    fun release(c: FtpConn) { leasedNow.decrementAndGet(); if (closed) c.hardClose() else idle.addFirst(c) }
    override fun close() { closed = true; all.forEach { it.hardClose() }; idle.clear() }
}

/**
 * Một phiên FTP (một kết nối điều khiển). KHÔNG an toàn cho nhiều luồng: mỗi reader/lần quét tự có phiên riêng.
 * FTPS: explicit (AUTH TLS) + PBSZ 0 + PROT P (kênh dữ liệu mã hoá); xác minh chứng chỉ theo kho tin cậy của hệ thống và tên máy; lỗi TLS → báo lỗi, KHÔNG tự hạ xuống FTP thường.
 */
class FtpConn(val cfg: FtpConfig, private val stats: FtpStats? = null) : Closeable {
    private var client: FTPClient? = null
    internal var owner: FtpPool? = null       // thuộc nhóm kết nối của lần quét: close() trả về nhóm thay vì ngắt
    private var pending = false          // đang có lệnh truyền dữ liệu chưa hoàn tất (stream đang mở)
    @Volatile private var closed = false
    var restUnsupported = false; private set

    val isOpen get() = client?.isConnected == true && !closed

    fun connect() {
        val t0 = System.nanoTime(); stats?.connects?.incrementAndGet()
        try { connect0() } finally { stats?.connectNs?.addAndGet(System.nanoTime() - t0) }
    }
    private fun connect0() {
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
        stats?.size?.incrementAndGet()
        val sz = c.getSize(path)
        if (sz != null && FTPReply.isPositiveCompletion(c.replyCode)) sz.trim().toLongOrNull()?.let { return it }
        val dir = path.substringBeforeLast('/', "/").ifEmpty { "/" }; val name = path.substringAfterLast('/')
        return list(dir).firstOrNull { it.name == name && !it.dir }?.size ?: -1L
    }

    /** Liệt kê thư mục: MLSD nếu server hỗ trợ, ngược lại LIST. Tên file giải mã UTF-8. */
    fun list(dir: String): List<FtpEntry> {
        val c = cl()
        var arr: Array<FTPFile>? = null
        // Vào thư mục bằng CWD rồi liệt kê KHÔNG đối số: nhiều máy chủ (ProFTPD trên NAS…) coi đối số của MLSD/LIST là mẫu glob, nên tên thư mục có [ ] * ?
        // (vd. "Album X [24bit-96kHz]") trả về danh sách rỗng dù thư mục có file. CWD không bị glob. Không CWD được thì dùng đường dẫn như trước.
        val here = dir != "/" && runCatching { c.changeWorkingDirectory(dir) }.getOrDefault(false)
        if (c.hasFeature("MLST")) {
            stats?.mlsd?.incrementAndGet()
            val a = if (here) c.mlistDir() else c.mlistDir(dir)
            if (FTPReply.isPositiveCompletion(c.replyCode)) arr = a
        }
        if (arr == null) {
            stats?.list?.incrementAndGet()
            fun ls() = if (here) c.listFiles() else c.listFiles(dir)
            arr = try { ls() } catch (e: IOException) {
                // Server không trả lời SYST nên không đoán được định dạng LIST: coi là kiểu Unix (phổ biến nhất ở NAS) và thử lại một lần
                if (e.message?.contains("system type", true) != true) throw e
                c.configure(org.apache.commons.net.ftp.FTPClientConfig(org.apache.commons.net.ftp.FTPClientConfig.SYST_UNIX)); ls()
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

    /**
     * Đóng luồng dữ liệu giữa chừng NHƯNG giữ kết nối điều khiển (chỉ dùng cho kết nối của nhóm quét): đóng kênh dữ liệu rồi đọc đúng MỘT phản hồi (226/426…).
     * Không nhận được phản hồi đúng hạn → bỏ kết nối và tắt cách này cho cả lần quét (một số NAS phản hồi sai). Trả về true nếu kết nối dùng tiếp được.
     */
    fun softRelease(): Boolean {
        val c = client ?: return false
        if (!pending) return c.isConnected
        pending = false
        if (owner?.softDisabled == true) { close0(); return false }
        return try {
            val old = c.soTimeout; c.soTimeout = minOf(cfg.controlTimeoutMs, 5000)
            c.completePendingCommand()
            c.soTimeout = old
            stats?.softReleases?.incrementAndGet(); true
        } catch (e: IOException) { owner?.softDisabled = true; close0(); false }
    }
    internal fun countSkip() { stats?.skipForward?.incrementAndGet() }
    internal fun countHint() { stats?.sizeHinted?.incrementAndGet() }
    internal fun countReconnect() { stats?.reconnects?.incrementAndGet() }

    /** Đóng luồng giữa chừng: bỏ cả kết nối (đáng tin hơn ABOR, nhiều NAS phản hồi sai); lần đọc sau tự dựng lại. */
    fun abandon() { close0() }

    private fun close0() { pending = false; val c = client; client = null; if (c != null) { runCatching { if (c.isConnected) c.disconnect() } } }
    /** Kết nối của nhóm quét: trả về nhóm (dùng lại cho file kế tiếp). Ngoài nhóm: ngắt hẳn. */
    override fun close() { val o = owner; if (o != null && !closed) o.release(this) else hardClose() }
    internal fun hardClose() { closed = true; close0() }
}

/**
 * Đọc file FTP theo vị trí byte, giữ MỘT kết nối và một luồng đọc tuần tự; tua = mở lại luồng bằng REST (đóng luồng cũ).
 * Rớt kết nối giữa lần đọc: dựng lại kết nối, mở lại tại đúng vị trí và đọc lại ĐÚNG một lần. Không tải file về RAM/đĩa.
 */
class FtpReader(
    private val cfg: FtpConfig, private val path: String,
    private val factory: (FtpConfig) -> FtpConn = { FtpConn(it) }, private val log: (String) -> Unit = { AppLog.w("FTP", it) },
    /** Kích thước đã biết từ discovery (>0): khỏi gọi SIZE. */
    sizeHint: Long = -1L,
    /** Chế độ đọc thẻ trong lần quét: đóng luồng mềm (giữ kết nối) và đọc tiếp qua khoảng tua tới ngắn thay vì mở lại. Phát nhạc luôn để false. */
    private val soft: Boolean = false,
) : RemoteReader {
    private var conn: FtpConn = factory(cfg)
    private var ins: InputStream? = null
    private var spos = -1L
    override val size: Long = try {
        if (!conn.isOpen) conn.connect()
        if (sizeHint > 0) { conn.countHint(); sizeHint } else conn.size(path)
    } catch (e: Exception) { conn.close(); throw e }

    private fun closeStream(clean: Boolean = false) {
        val s = ins; ins = null; spos = -1
        if (s != null) { runCatching { s.close() }; if (clean) conn.finish() else if (soft) conn.softRelease() else conn.abandon() }
    }

    override fun read(pos: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (size > 0 && pos >= size) return -1
        if (len == 0) return 0
        var attempt = 0
        while (true) {
            try {
                // Đọc thẻ: nhảy tới một đoạn ngắn phía trước thì đọc bỏ (rẻ hơn mở lại luồng bằng REST); lùi hoặc nhảy xa vẫn mở lại như cũ
                if (soft && ins != null && pos > spos && pos - spos <= SKIP_MAX) {
                    val st = ins!!; val tmp = ByteArray(8192); var left = pos - spos
                    while (left > 0) { val k = st.read(tmp, 0, minOf(tmp.size.toLong(), left).toInt()); if (k < 0) break; left -= k; spos += k }
                    if (left == 0L) conn.countSkip()
                }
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
                conn.countReconnect(); runCatching { conn.connect() }
            }
        }
    }

    override fun close() { closeStream(); conn.close() }
    private companion object { const val SKIP_MAX = 256 * 1024L }
}
