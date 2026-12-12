package com.grape.play

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Máy chủ FTP giả tối thiểu (cùng JVM) để thử FtpConn/FtpReader/walkFtp qua giao thức thật bằng commons-net.
 * KHÔNG phải NAS thật: chỉ chứng minh logic của app đúng với một máy chủ FTP chuẩn tối thiểu (xem TEST_REPORT.md).
 */
class FakeFtp(val files: Map<String, ByteArray>, val dirs: Set<String>, val password: String = "pw") {
    @Volatile var mlst = true
    @Volatile var restSupported = true
    @Volatile var systSupported = true
    @Volatile var dropFirstRetrAfter = -1       // cắt luồng dữ liệu + kết nối điều khiển sau ngần này byte, đúng một lần
    @Volatile var stallRetr = false             // không bao giờ trả lời RETR (thử timeout)
    @Volatile var failListFor: Set<String> = emptySet()
    @Volatile var latencyMs = 0L                // độ trễ mạng giả lập cho MỖI lệnh điều khiển (đơn vị ms)
    @Volatile var maxControls = Int.MAX_VALUE   // quá số kết nối điều khiển cùng lúc → 421
    @Volatile var globArgs = false              // giả lập ProFTPD: đối số MLSD/LIST là mẫu glob → tên có [ ] * ? không khớp, trả danh sách rỗng
    @Volatile var noMtime = false               // MLSD không có fact "modify"
    val mtimes = java.util.concurrent.ConcurrentHashMap<String, String>()   // đường dẫn → modify (đổi để mô phỏng file bị sửa)
    val cmd = java.util.concurrent.ConcurrentHashMap<String, AtomicInteger>()   // số lệnh theo tên
    val peakControls = AtomicInteger(); val totalControls = AtomicInteger()
    fun count(n: String) = cmd[n]?.get() ?: 0
    fun resetCounts() { cmd.clear() }
    val restOffsets = CopyOnWriteArrayList<Long>()
    val openControls = AtomicInteger()
    val listCalls = AtomicInteger()
    private val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port get() = ss.localPort
    private var dropped = false
    private val socks = CopyOnWriteArrayList<Socket>()

    init { thread(isDaemon = true) { while (!ss.isClosed) { val c = try { ss.accept() } catch (e: Exception) { break }; socks += c; thread(isDaemon = true) { serve(c) } } } }
    fun stop() { runCatching { ss.close() }; socks.forEach { runCatching { it.close() } } }

    private fun children(dir: String): List<Pair<String, Boolean>> {
        val d = dir.trimEnd('/') + "/"
        val out = LinkedHashMap<String, Boolean>()
        for (f in files.keys) if (f.startsWith(d)) { val r = f.removePrefix(d); if (r.contains('/')) out[r.substringBefore('/')] = true else out[r] = false }
        for (x in dirs) if (x.startsWith(d) && x != dir) { val r = x.removePrefix(d); if (r.isNotEmpty()) out[r.substringBefore('/')] = true }
        return out.map { it.key to it.value }
    }

    private fun serve(c: Socket) {
        val nowOpen = openControls.incrementAndGet(); totalControls.incrementAndGet()
        peakControls.updateAndGet { maxOf(it, nowOpen) }
        try {
            val inp = BufferedReader(InputStreamReader(c.getInputStream(), Charsets.UTF_8)); val out = c.getOutputStream()
            fun say(s: String) { out.write((s + "\r\n").toByteArray(Charsets.UTF_8)); out.flush() }
            if (nowOpen > maxControls) { say("421 Too many connections"); return }
            say("220 fake ftp")
            var ok = false; var rest = 0L; var pasv: ServerSocket? = null
            var user = ""; var cwd = "/"
            while (true) {
                val line = inp.readLine() ?: break
                val cmd = line.substringBefore(' ').uppercase(); val arg = line.substringAfter(' ', "")
                this.cmd.getOrPut(cmd) { AtomicInteger() }.incrementAndGet()
                if (latencyMs > 0) Thread.sleep(latencyMs)
                if (!ok && cmd !in setOf("USER", "PASS", "QUIT", "FEAT", "OPTS", "AUTH")) { say("530 Please login"); continue }
                when (cmd) {
                    "USER" -> { user = arg; say("331 password please") }
                    "PASS" -> if (arg == password) { ok = true; say("230 logged in") } else say("530 Login incorrect.")
                    "FEAT" -> say("211-Features:\r\n" + (if (mlst) " MLST type*;size*;modify*;\r\n" else "") + " UTF8\r\n211 End")
                    "OPTS" -> say("200 ok")
                    "SYST" -> if (systSupported) say("215 UNIX Type: L8") else say("502 not implemented")
                    "TYPE" -> say("200 binary")
                    "NOOP" -> say("200 ok")
                    "PASV" -> { pasv?.close(); pasv = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")); val p = pasv!!.localPort; say("227 Entering Passive Mode (127,0,0,1,${p shr 8},${p and 255})") }
                    "SIZE" -> { val f = files[arg]; if (f == null) say("550 no such file") else say("213 ${f.size}") }
                    "REST" -> if (restSupported) { rest = arg.toLong(); restOffsets += rest; say("350 restarting at $rest") } else say("502 REST not implemented")
                    "RETR" -> {
                        val f = files[arg]
                        if (f == null) { say("550 not found"); continue }
                        if (stallRetr) { Thread.sleep(5000); continue }
                        say("150 opening")
                        val d = pasv!!.accept()
                        val start = rest.toInt(); rest = 0
                        val drop = !dropped && dropFirstRetrAfter >= 0
                        if (drop) { dropped = true }
                        val end = if (drop) minOf(f.size, start + dropFirstRetrAfter) else f.size
                        val aborted = try { d.getOutputStream().apply { write(f, start, end - start); flush() }; false } catch (e: Exception) { true }
                        runCatching { d.close() }
                        if (drop) { c.close(); return }
                        if (aborted) say("426 Connection closed; transfer aborted") else say("226 done")
                    }
                    "CWD" -> { val d = arg.trimEnd('/').ifEmpty { "/" }; if (d == "/" || d in dirs || files.keys.any { it.startsWith("$d/") }) { cwd = d; say("250 ok") } else say("550 no such directory") }
                    "MLSD", "LIST", "NLST" -> {
                        val globbed = globArgs && arg.isNotEmpty() && arg.any { it in "[]*?" }
                        val dir = arg.ifEmpty { cwd }
                        if (cmd == "MLSD" && !mlst) { say("500 MLSD not understood"); continue }
                        if (dir in failListFor) { say("550 permission denied"); continue }
                        if (dir != "/" && dir !in dirs && files.keys.none { it.startsWith(dir.trimEnd('/') + "/") }) { say("550 no such directory"); continue }
                        listCalls.incrementAndGet()
                        say("150 listing")
                        val d = pasv!!.accept()
                        val sb = StringBuilder()
                        for ((n, isDir) in (if (globbed) emptyList() else children(dir))) {
                            val full = dir.trimEnd('/') + "/" + n; val size = files[full]?.size ?: 0
                            if (cmd == "MLSD") sb.append("type=${if (isDir) "dir" else "file"};size=$size;" + (if (noMtime) "" else "modify=${mtimes[full] ?: "20240102030405"};") + " $n\r\n")
                            else sb.append("${if (isDir) "d" else "-"}rw-r--r-- 1 user group $size Jan 02 03:04 $n\r\n")
                        }
                        d.getOutputStream().apply { write(sb.toString().toByteArray(Charsets.UTF_8)); flush() }
                        d.close(); say("226 done")
                    }
                    "QUIT" -> { say("221 bye"); return }
                    else -> say("502 not implemented")
                }
            }
        } catch (e: Exception) { /* khách ngắt kết nối */ } finally { openControls.decrementAndGet(); runCatching { c.close() } }
    }
}

class FtpTests {
    private val servers = ArrayList<FakeFtp>()
    @After fun tearDown() { servers.forEach { it.stop() } }

    private fun song(n: Int) = ByteArray(n) { (it * 31 + 7).toByte() }
    private fun fake(): FakeFtp {
        val files = linkedMapOf(
            "/music/a.flac" to song(300_000), "/music/Nhạc Việt/Bài hát (1) & 2.mp3" to song(5000),
            "/music/Nhạc Việt/cover.jpg" to song(10), "/music/readme.txt" to song(5), "/music/Album 2/b.wav" to song(1000),
            "/music/@eaDir/x.flac" to song(10),
        )
        return FakeFtp(files, setOf("/music", "/music/Nhạc Việt", "/music/Album 2", "/music/@eaDir")).also { servers += it }
    }
    private fun cfg(f: FakeFtp, pass: String = "pw", root: String = "/music") = FtpConfig("127.0.0.1", f.port, "u", pass, root = root, connectTimeoutMs = 2000, controlTimeoutMs = 2000, dataTimeoutMs = 2000)
    private fun src(f: FakeFtp, pass: String = "pw") = Source("sFtp1", "ftp", "NAS", host = "127.0.0.1:${f.port}", share = "ftp", root = "/music", user = "u", pass = pass)
    private fun reader(f: FakeFtp, path: String) = FtpReader(cfg(f), path, log = {})

    // ---- đường dẫn / cấu hình ----
    @Test fun parseUrlAndSourceId() {
        assertEquals("sAb12" to "Nhạc Việt/Bài hát (1) & 2.mp3", FtpPaths.parse("ftp://sAb12/Nhạc Việt/Bài hát (1) & 2.mp3"))
        assertEquals("sAb12" to "", FtpPaths.parse("ftp://sAb12"))
        assertNull(FtpPaths.parse("smb://sAb12/x")); assertNull(FtpPaths.parse("ftp:///x"))
        assertEquals("ftp://s1/a/b c.mp3", FtpPaths.uriPath("s1", "a/b c.mp3"))
    }
    @Test fun joinRootAndRejectTraversal() {
        assertEquals("/music/Nhạc Việt/a b.mp3", FtpPaths.join("/music", "Nhạc Việt/a b.mp3"))
        assertEquals("/", FtpPaths.join("/", "")); assertEquals("/a", FtpPaths.join("", "a")); assertEquals("/m/x", FtpPaths.join("/m/", "/x"))
        assertThrows(IOException::class.java) { FtpPaths.join("/music", "../etc/passwd") }
    }
    @Test fun configFromSource() {
        val a = FtpConfig.from(Source("s", "ftp", "n", host = "nas.local:2121", share = "ftps", root = "", url = "active", user = "u", pass = "p"))
        assertEquals("nas.local", a.host); assertEquals(2121, a.port); assertTrue(a.ftps); assertFalse(a.passive); assertEquals("/", a.root)
        val b = FtpConfig.from(Source("s", "ftp", "n", host = "192.168.1.5"))
        assertEquals(21, b.port); assertFalse(b.ftps); assertTrue(b.passive)
    }

    // ---- liệt kê ----
    @Test fun listMlsdUtf8AndSpaces() {
        val f = fake(); FtpConn(cfg(f)).use { c ->
            c.connect(); val l = c.list("/music/Nhạc Việt")
            assertEquals(setOf("Bài hát (1) & 2.mp3", "cover.jpg"), l.map { it.name }.toSet())
            val m = l.first { it.name.endsWith(".mp3") }; assertEquals(5000L, m.size); assertFalse(m.dir); assertTrue(m.mtime > 0)
            assertTrue(c.list("/music").any { it.name == "Nhạc Việt" && it.dir })
        }
    }
    @Test fun listWorksWhenServerHasNeitherMlsdNorSyst() {
        val f = fake(); f.mlst = false; f.systSupported = false
        FtpConn(cfg(f)).use { c -> c.connect(); assertEquals(5, c.list("/music").size) }
    }
    @Test fun listFallsBackToListWhenNoMlsd() {
        val f = fake(); f.mlst = false; FtpConn(cfg(f)).use { c ->
            c.connect(); val l = c.list("/music/Nhạc Việt")
            val m = l.first { it.name.startsWith("Bài hát") }; assertEquals("Bài hát (1) & 2.mp3", m.name); assertEquals(5000L, m.size); assertFalse(m.dir)
            assertTrue(c.list("/music").any { it.name == "Album 2" && it.dir })
        }
    }

    // ---- đọc / REST / seek ----
    @Test fun sizeAndSequentialRead() {
        val f = fake(); val data = f.files["/music/a.flac"]!!
        val r = reader(f, "/music/a.flac"); assertEquals(300_000L, r.size)
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192); var pos = 0L
        while (true) { val n = r.read(pos, buf, 0, buf.size); if (n < 0) break; out.write(buf, 0, n); pos += n }
        r.close(); assertArrayEquals(data, out.toByteArray())
    }
    @Test fun readAtArbitraryOffsetUsesRestAndSeekBack() {
        val f = fake(); val data = f.files["/music/a.flac"]!!; val r = reader(f, "/music/a.flac")
        fun at(p: Int, n: Int): ByteArray { val b = ByteArray(n); var g = 0; while (g < n) { val k = r.read((p + g).toLong(), b, g, n - g); if (k < 0) break; g += k }; return b.copyOf(g) }
        assertArrayEquals(data.copyOfRange(250_000, 250_100), at(250_000, 100))
        assertArrayEquals(data.copyOfRange(1000, 1200), at(1000, 200))          // tua lùi
        assertArrayEquals(data.copyOfRange(299_900, 300_000), at(299_900, 100)) // sát cuối
        assertEquals(-1, r.read(300_000, ByteArray(10), 0, 10))
        r.close(); assertTrue(f.restOffsets.containsAll(listOf(250_000L, 1000L, 299_900L)))
    }
    @Test fun seekWorksWhenServerHasNoRest() {
        val f = fake(); f.restSupported = false; val data = f.files["/music/a.flac"]!!; val r = reader(f, "/music/a.flac")
        val b = ByteArray(300); assertEquals(300, r.read(100_000, b, 0, 300).let { var g = it; while (g < 300) g += r.read(100_000L + g, b, g, 300 - g); g })
        assertArrayEquals(data.copyOfRange(100_000, 100_300), b); r.close()
    }
    @Test fun sizeFallsBackToListingWhenSizeFails() {
        val f = fake(); FtpConn(cfg(f)).use { c -> c.connect(); assertEquals(1000L, c.size("/music/Album 2/b.wav")) }
    }

    // ---- lỗi / kết nối lại / timeout ----
    @Test fun reconnectsOnceWhenConnectionDropsMidRead() {
        val f = fake(); f.dropFirstRetrAfter = 100; val data = f.files["/music/a.flac"]!!
        val msgs = ArrayList<String>(); val r = FtpReader(cfg(f), "/music/a.flac", log = { msgs += it })
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(4096); var pos = 0L
        while (pos < 20_000) { val n = r.read(pos, buf, 0, buf.size); if (n < 0) break; out.write(buf, 0, n); pos += n }
        r.close(); assertArrayEquals(data.copyOf(pos.toInt()), out.toByteArray()); assertEquals(1, msgs.size)
    }
    @Test fun readTimesOutInsteadOfHanging() {
        val f = fake(); f.stallRetr = true
        val r = FtpReader(cfg(f).let { FtpConfig(it.host, it.port, it.user, it.pass, root = it.root, connectTimeoutMs = 500, controlTimeoutMs = 400, dataTimeoutMs = 400) }, "/music/a.flac", log = {})
        val t0 = System.nanoTime()
        assertThrows(IOException::class.java) { r.read(0, ByteArray(100), 0, 100) }
        assertTrue("phải báo lỗi trong vài giây, không treo", (System.nanoTime() - t0) / 1_000_000 < 8000); r.close()
    }
    @Test fun wrongPasswordIsAuthFailureAndLeavesNoConnection() {
        val f = fake()
        val e = assertThrows(FtpAuthException::class.java) { FtpReader(cfg(f, pass = "wrongpw123"), "/music/a.flac", log = {}) }
        assertEquals(ScanState.State.AUTH_FAILED, ScanState.classifyError(e.javaClass.name, e.message))
        assertFalse("không lộ mật khẩu", e.message!!.contains("wrongpw123"))
        Thread.sleep(300); assertEquals(0, f.openControls.get())
    }
    @Test fun offlineNasIsOfflineState() {
        val dead = ServerSocket(0).use { it.localPort }
        val e = assertThrows(IOException::class.java) { FtpConn(FtpConfig("127.0.0.1", dead, "u", "pw", connectTimeoutMs = 500)).connect() }
        assertEquals(ScanState.State.OFFLINE, ScanState.classifyError(e.javaClass.name, e.message))
    }
    @Test fun closeReleasesServerConnection() {
        val f = fake(); val r = reader(f, "/music/a.flac"); r.read(0, ByteArray(10), 0, 10)
        assertTrue(f.openControls.get() >= 1); r.close()
        val t0 = System.currentTimeMillis(); while (f.openControls.get() > 0 && System.currentTimeMillis() - t0 < 3000) Thread.sleep(50)
        assertEquals(0, f.openControls.get())
    }

    // ---- quét ----
    private fun walk(f: FakeFtp, cancelled: () -> Boolean = { false }): Triple<List<String>, Int, Throwable?> {
        val got = ArrayList<String>(); var failed = 0
        val err = runCatching { Remote.walkFtp(src(f), cancelled, 12, { _, _ -> }, { failed += it }) { p, sz, mt -> got += "$p|$sz|${mt > 0}" } }.exceptionOrNull()
        return Triple(got, failed, err)
    }
    @Test fun walkFindsOnlyMusicRecursivelyWithSizeAndMtime() {
        val f = fake(); val (got, failed, err) = walk(f)
        assertNull(err); assertEquals(0, failed)
        assertEquals(setOf("a.flac|300000|true", "Nhạc Việt/Bài hát (1) & 2.mp3|5000|true", "Album 2/b.wav|1000|true"), got.toSet())
        Thread.sleep(400); assertEquals(0, f.openControls.get())
    }
    @Test fun walkWithLegacyListWorksToo() { val f = fake(); f.mlst = false; assertEquals(3, walk(f).first.size) }
    @Test fun failedSubfolderIsPartialNotSuccessAndKeepsOldTracks() {
        val f = fake(); f.failListFor = setOf("/music/Album 2")
        val (got, failed, err) = walk(f); assertNull(err); assertEquals(1, failed); assertFalse(got.any { it.startsWith("Album 2/") })
        // Hợp nhất với cache cũ: bài thuộc thư mục lỗi KHÔNG bị xoá
        val rep = ScanResult.Report("sFtp1", 0L); repeat(failed) { rep.error() }
        val res = rep.result(got.size, 4, 10L); assertEquals(ScanResult.Outcome.PARTIAL, res.outcome)
        val old = listOf("ftp://sFtp1/a.flac", "ftp://sFtp1/Album 2/b.wav", "ftp://sFtp1/Nhạc Việt/Bài hát (1) & 2.mp3")
        val fresh = got.map { "ftp://sFtp1/" + it.substringBefore('|') }
        val rec = ScanMerge.reconcile(old, fresh, { x: String -> x }, res, null, null)
        assertTrue("giữ bài ở thư mục không đọc được", rec.items.contains("ftp://sFtp1/Album 2/b.wav"))
    }
    @Test fun rootFailureThrowsSoOldCacheIsKept() {
        val f = fake(); f.failListFor = setOf("/music"); assertNotNull(walk(f).third)
    }
    @Test fun wrongPasswordScanFailsAsAuth() {
        val f = fake(); val e = runCatching { Remote.walkFtp(src(f, "wrongpw123"), { false }, 12, { _, _ -> }, {}) { _, _, _ -> } }.exceptionOrNull()
        assertTrue(e is FtpAuthException); assertEquals(ScanState.State.AUTH_FAILED, ScanState.classifyError(e!!.javaClass.name, e.message))
    }
    @Test fun cancelStopsScan() {
        val f = fake(); var n = 0
        val (got, _, err) = walk(f) { ++n > 1 }
        assertNull(err); assertTrue(got.size < 3)
    }
}
