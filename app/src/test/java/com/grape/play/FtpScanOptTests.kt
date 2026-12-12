package com.grape.play

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Tối ưu quét FTP: nhóm kết nối, bỏ SIZE thừa, đóng luồng mềm, quy tắc cache, giới hạn song song. Máy chủ FTP giả cùng JVM — KHÔNG phải NAS thật. */
class FtpScanOptTests {
    private val servers = ArrayList<FakeFtp>()
    @After fun tearDown() { servers.forEach { it.stop() } }

    private fun body(seed: Int, n: Int) = ByteArray(n) { ((it + seed) * 31 + 7).toByte() }
    private fun server(n: Int = 40, size: Int = 70_000, extraFiles: Map<String, ByteArray> = emptyMap()): FakeFtp {
        val files = LinkedHashMap<String, ByteArray>()
        for (i in 0 until n) files["/music/t$i.flac"] = body(i, size)
        files.putAll(extraFiles)
        val dirs = LinkedHashSet<String>(); dirs += "/music"
        for (f in files.keys) { var p = f.substringBeforeLast('/'); while (p.length > 1) { dirs += p; p = p.substringBeforeLast('/') } }
        return FakeFtp(files, dirs).also { servers += it }
    }
    private fun cfg(f: FakeFtp) = FtpConfig("127.0.0.1", f.port, "u", "pw", root = "/music", connectTimeoutMs = 2000, controlTimeoutMs = 3000, dataTimeoutMs = 3000)
    private fun src(f: FakeFtp) = Source("sOpt", "ftp", "NAS", host = "127.0.0.1:${f.port}", share = "ftp", root = "/music", user = "u", pass = "pw")
    private fun walk(f: FakeFtp, stats: FtpStats? = null): List<Triple<String, Long, Long>> {
        val got = ArrayList<Triple<String, Long, Long>>()
        Remote.walkFtp(src(f), { false }, 12, { _, _ -> }, {}, stats) { p, sz, mt -> got += Triple(p, sz, mt) }
        return got
    }
    private fun readHeader(sess: FtpScanSession, abs: String): ByteArray = sess.within {
        val rd = FtpReader(sess.cfg, abs, { sess.pool.lease() }, log = {}, sizeHint = sess.sizeOf(abs), soft = true)
        try { val b = ByteArray(65536); val n = rd.read(0, b, 0, b.size); b.copyOf(n) } finally { rd.close() }
    }

    // ---- Discovery ----
    @Test fun walk_mlsd_usesOneConnection_noSize_noList() {
        val f = server(30); val st = FtpStats()
        val got = walk(f, st)
        assertEquals(30, got.size)
        assertEquals(1, st.connects.get()); assertEquals(1, f.totalControls.get())
        assertEquals(1, st.mlsd.get()); assertEquals(0, st.list.get()); assertEquals(0, st.size.get())
        assertEquals(0, f.count("SIZE")); assertEquals(0, f.count("LIST"))
        assertTrue("mtime lấy từ MLSD", got.all { it.third > 0 && it.second == 70_000L })
    }
    @Test fun walk_noMlsd_fallsBackToList() {
        val f = server(5); f.mlst = false; val st = FtpStats()
        val got = walk(f, st)
        assertEquals(5, got.size); assertEquals(0, st.mlsd.get()); assertEquals(1, st.list.get())
        assertEquals(0, f.count("MLSD")); assertEquals(0, f.count("SIZE"))
    }
    @Test fun walk_mlsdWithoutModify_mtimeZero_sizeKept() {
        val f = server(4); f.noMtime = true
        val got = walk(f)
        assertEquals(4, got.size); assertTrue(got.all { it.third == 0L && it.second == 70_000L })
    }
    @Test fun walk_unicodeSpacesSpecialChars_emptyAndNestedDirs() {
        val ex = mapOf("/music/Nhạc Việt/Bài #1 [100%] & co.flac" to body(1, 100), "/music/a/b/c/d/sâu.flac" to body(2, 100), "/music/dấu cách/x y.mp3" to body(3, 100))
        val f = server(0, extraFiles = ex); (f.dirs as MutableSet<String>).add("/music/rỗng")
        val got = walk(f).map { it.first }.toSet()
        assertEquals(ex.keys.map { it.removePrefix("/music/") }.toSet(), got)
    }

    // ---- Quy tắc cache (thuần) ----
    private fun tk(size: Long, mtime: Long, ver: Int = 5) = Track("ftp://s/a.flac", "a", "x", "b", "g", 1000, size = size, mtime = mtime, ver = ver)
    @Test fun cachePolicy_rules() {
        val V = 5
        assertFalse("file mới", FtpCachePolicy.reuse(null, 10, 20, V))
        assertTrue("không đổi", FtpCachePolicy.reuse(tk(10, 20), 10, 20, V))
        assertFalse("đổi size", FtpCachePolicy.reuse(tk(10, 20), 11, 20, V))
        assertFalse("đổi mtime", FtpCachePolicy.reuse(tk(10, 20), 10, 21, V))
        assertTrue("server không báo mtime: size khớp", FtpCachePolicy.reuse(tk(10, 0), 10, 0, V))
        assertFalse("server không báo mtime nhưng cache có mtime", FtpCachePolicy.reuse(tk(10, 20), 10, 0, V))
        assertFalse("cache cũ chưa có dấu vết (0/0) KHÔNG được coi là không đổi", FtpCachePolicy.reuse(tk(0, 0), 10, 20, V))
        assertFalse("server không báo kích thước: không có cơ sở", FtpCachePolicy.reuse(tk(10, 20), 0, 0, V))
        assertFalse("thẻ cũ lược đồ thấp / lần đọc lỗi (ver=0)", FtpCachePolicy.reuse(tk(10, 20, ver = 0), 10, 20, V))
        // không dùng riêng đường dẫn làm bằng chứng
        assertFalse(FtpCachePolicy.reuse(tk(0, 0), 0, 0, V))
    }

    @Test fun treeScanPlan_noContentReads() {
        val V = 5
        assertEquals("file mới → giữ chỗ", FtpCachePolicy.Plan.NEW, FtpCachePolicy.plan(null, 10, 20, V))
        assertEquals("không đổi, có thẻ", FtpCachePolicy.Plan.REUSE, FtpCachePolicy.plan(tk(10, 20), 10, 20, V))
        assertEquals("đổi size → stale", FtpCachePolicy.Plan.STALE, FtpCachePolicy.plan(tk(10, 20), 11, 20, V))
        assertEquals("đổi mtime → stale", FtpCachePolicy.Plan.STALE, FtpCachePolicy.plan(tk(10, 20), 10, 21, V))
        assertEquals("đang chờ thẻ và không đổi → giữ nguyên, không đọc", FtpCachePolicy.Plan.PENDING, FtpCachePolicy.plan(tk(10, 20, ver = 0), 10, 20, V))
        assertEquals("đang chờ thẻ nhưng file đổi → stale", FtpCachePolicy.Plan.STALE, FtpCachePolicy.plan(tk(10, 20, ver = 0), 12, 20, V))
        assertEquals("cache cũ 0/0 → không tin", FtpCachePolicy.Plan.STALE, FtpCachePolicy.plan(tk(0, 0), 10, 20, V))
        assertEquals("server không báo size/mtime → không tin", FtpCachePolicy.Plan.STALE, FtpCachePolicy.plan(tk(10, 20), 0, 0, V))
        assertEquals("giữ chỗ 0/0 và server không báo → stale (không coi là chắc chắn)", FtpCachePolicy.Plan.STALE, FtpCachePolicy.plan(tk(0, 0, ver = 0), 0, 0, V))
    }

    // ---- Đọc file / lệnh dư ----
    @Test fun reader_withSizeHint_noSizeCommand_andContentCorrect() {
        val f = server(3); val sess = FtpScanSession(cfg(f), 1)
        walk(f).forEach { sess.hint("/music/${it.first}", it.second) }
        val h = readHeader(sess, "/music/t1.flac")
        assertArrayEquals(body(1, 70_000).copyOf(h.size), h); assertTrue(h.size > 0)
        assertEquals(0, f.count("SIZE")); assertEquals(1, sess.stats.sizeHinted.get())
        sess.close()
    }
    @Test fun reader_withoutHint_oneSize() {
        val f = server(2); val rd = FtpReader(cfg(f), "/music/t0.flac", log = {})
        assertEquals(70_000L, rd.size); rd.close(); assertEquals(1, f.count("SIZE"))
    }
    @Test fun pool_reusesOneConnection_forManyFiles_contentCorrect_noSize() {
        val f = server(30); val sess = FtpScanSession(cfg(f), 1)
        walk(f).forEach { sess.hint("/music/${it.first}", it.second) }
        for (i in 0 until 30) { val h = readHeader(sess, "/music/t$i.flac"); assertArrayEquals("file $i", body(i, 70_000).copyOf(h.size), h) }
        assertEquals("1 kết nối cho walk + 1 cho cả 30 file", 2, f.totalControls.get())
        assertEquals(0, f.count("SIZE")); assertEquals(1, sess.stats.connects.get())
        assertTrue("đóng luồng mềm được dùng", sess.stats.softReleases.get() >= 25)
        sess.close(); Thread.sleep(300); assertEquals("close() đóng hết kết nối", 0, f.openControls.get())
    }
    @Test fun softSeek_forwardSkipsInsteadOfReopen_backwardReopens() {
        val f = server(1, 600_000); val sess = FtpScanSession(cfg(f), 1); val exp = body(0, 600_000)
        sess.within {
            val rd = FtpReader(sess.cfg, "/music/t0.flac", { sess.pool.lease() }, log = {}, sizeHint = 600_000, soft = true)
            val b = ByteArray(1000)
            assertEquals(1000, rd.read(0, b, 0, 1000)); assertArrayEquals(exp.copyOfRange(0, 1000), b)
            assertEquals(1000, rd.read(50_000, b, 0, 1000)); assertArrayEquals("tua tới ngắn: đọc bỏ, đúng dữ liệu", exp.copyOfRange(50_000, 51_000), b)
            assertEquals("chưa có REST", 0, f.restOffsets.size); assertEquals(1, sess.stats.skipForward.get())
            assertEquals(1000, rd.read(10, b, 0, 1000)); assertArrayEquals("lùi: mở lại bằng REST", exp.copyOfRange(10, 1010), b)
            assertEquals(listOf(10L), f.restOffsets.toList())
            assertEquals(1000, rd.read(500_000, b, 0, 1000)); assertArrayEquals("nhảy xa: mở lại", exp.copyOfRange(500_000, 501_000), b)
            rd.close()
        }
        assertEquals("tất cả trên MỘT kết nối", 1, sess.stats.connects.get()); sess.close()
    }
    @Test fun playbackReader_notSoft_stillAbandonsConnectionOnSeek() {
        val f = server(1, 200_000); val rd = FtpReader(cfg(f), "/music/t0.flac", log = {})
        val b = ByteArray(100); rd.read(0, b, 0, 100); rd.read(150_000, b, 0, 100)
        assertArrayEquals(body(0, 200_000).copyOfRange(150_000, 150_100), b)
        assertEquals("phát nhạc giữ hành vi cũ: tua = kết nối mới", 2, f.totalControls.get()); rd.close()
    }
    @Test fun scanSession_threadScopeOnly() {
        val f = server(1); val sess = FtpScanSession(cfg(f), 1)
        assertNull(FtpScanSession.active())
        sess.within { assertSame(sess, FtpScanSession.active()) }
        assertNull(FtpScanSession.active())
        val other = AtomicInteger(0)
        sess.within { val t = Thread { if (FtpScanSession.active() == null) other.incrementAndGet() }; t.start(); t.join() }
        assertEquals("luồng khác (phát nhạc) không dùng nhóm quét", 1, other.get()); sess.close()
    }

    // ---- Song song ----
    private fun runParallel(f: FakeFtp, workers: Int, n: Int, failing: Set<Int> = emptySet()): Triple<FtpScanSession, AtomicInteger, AtomicInteger> {
        val sess = FtpScanSession(cfg(f), workers)
        walk(f).forEach { sess.hint("/music/${it.first}", it.second) }
        val ok = AtomicInteger(); val bad = AtomicInteger(); val ex = Executors.newFixedThreadPool(workers)
        for (i in 0 until n) ex.execute {
            try {
                val abs = if (i in failing) "/music/nope$i.flac" else "/music/t$i.flac"
                val h = readHeader(sess, abs)
                if (h.contentEquals(body(i, 70_000).copyOf(h.size)) && h.isNotEmpty()) ok.incrementAndGet() else bad.incrementAndGet()
            } catch (e: IOException) { bad.incrementAndGet() }
        }
        ex.shutdown(); assertTrue(ex.awaitTermination(60, TimeUnit.SECONDS))
        return Triple(sess, ok, bad)
    }
    @Test fun parallel_1_2_4_workers_allFilesOnce_boundedConnections() {
        for (w in listOf(1, 2, 4)) {
            val f = server(60); val (sess, ok, bad) = runParallel(f, w, 60)
            assertEquals("w=$w đủ 60 file đúng nội dung, không thiếu/không trùng", 60, ok.get()); assertEquals(0, bad.get())
            assertTrue("w=$w kết nối đồng thời ≤ giới hạn: ${f.peakControls.get()}", f.peakControls.get() <= w + 1)   // +1: kết nối của walk đã đóng, tính dư phòng
            assertTrue(sess.pool.peakLeased.get() <= w)
            assertTrue("w=$w tổng kết nối ≤ walk + w", f.totalControls.get() <= 1 + w)
            sess.close()
        }
    }
    @Test fun parallel_oneFailingFile_doesNotBreakOthers_connectionStillUsable() {
        val f = server(20); val (sess, ok, bad) = runParallel(f, 2, 20, failing = setOf(3, 9))
        assertEquals(18, ok.get()); assertEquals(2, bad.get()); sess.close()
    }
    @Test fun parallel_serverLimitsConnections_poolShrinksAndFinishes() {
        val f = server(40); f.maxControls = 2     // walk đã đóng → còn 2 chỗ; xin 4 worker
        val (sess, ok, bad) = runParallel(f, 4, 40)
        assertEquals(40, ok.get()); assertEquals(0, bad.get())
        // peakControls đếm cả socket bị từ chối 421 trong tích tắc; điều cần đảm bảo là số kết nối ĐƯỢC DÙNG đồng thời không vượt giới hạn
        assertTrue("không bao giờ dùng quá giới hạn server: ${sess.pool.peakLeased.get()}", sess.pool.peakLeased.get() <= 2)
        assertTrue(sess.pool.limit <= 2); sess.close()
    }
    @Test fun noTwoLeasesShareOneConnection() {
        val f = server(10); val pool = FtpPool(cfg(f), 3, FtpStats()); val inUse = java.util.Collections.synchronizedSet(HashSet<FtpConn>()); val dup = AtomicInteger()
        val ex = Executors.newFixedThreadPool(6)
        repeat(60) { ex.execute { val c = pool.lease(); if (!inUse.add(c)) dup.incrementAndGet(); Thread.sleep(2); inUse.remove(c); pool.release(c) } }
        ex.shutdown(); assertTrue(ex.awaitTermination(30, TimeUnit.SECONDS))
        assertEquals(0, dup.get()); assertTrue(pool.peakLeased.get() <= 3); pool.close()
    }
    @Test fun cancel_closePool_whileWorkersReading_releasesConnections_noHang() {
        val f = server(50); f.latencyMs = 5
        val sess = FtpScanSession(cfg(f), 3); walk(f).forEach { sess.hint("/music/${it.first}", it.second) }
        val ex = Executors.newFixedThreadPool(3); val started = CountDownLatch(1)
        repeat(50) { i -> ex.execute { try { started.countDown(); readHeader(sess, "/music/t$i.flac") } catch (e: Exception) { } } }
        started.await(); Thread.sleep(40); sess.close()   // huỷ giữa chừng
        ex.shutdown(); assertTrue("worker không bị treo sau khi đóng nhóm", ex.awaitTermination(30, TimeUnit.SECONDS))
        Thread.sleep(500); assertEquals(0, f.openControls.get())
        assertThrows(IOException::class.java) { sess.pool.lease() }
    }

    // ---- Mất kết nối ----
    @Test fun serverDown_midScan_readerFailsCleanly_andNewSessionRecovers() {
        val f = server(5); val sess = FtpScanSession(cfg(f), 1); walk(f).forEach { sess.hint("/music/${it.first}", it.second) }
        readHeader(sess, "/music/t0.flac")
        f.dropFirstRetrAfter = 1000     // lần RETR kế tiếp bị cắt giữa chừng một lần
        val h = readHeader(sess, "/music/t1.flac")   // reader kết nối lại đúng một lần và đọc lại
        assertTrue(h.isNotEmpty()); assertArrayEquals(body(1, 70_000).copyOf(h.size), h)
        sess.close()
    }
}
