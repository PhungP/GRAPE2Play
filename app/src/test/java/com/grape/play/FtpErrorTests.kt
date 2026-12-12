package com.grape.play

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** 3.5.2: lỗi/biên của việc mở thư mục FTP (quyền, thư mục rỗng, timeout, NAS tắt rồi bật, refresh lặp). Máy chủ FTP giả, KHÔNG phải NAS thật; không có FTPS (máy chủ giả không có TLS). */
class FtpErrorTests {
    private val servers = ArrayList<FakeFtp>()
    @After fun tearDown() { servers.forEach { it.stop() } }
    private val sim = LazySim()
    private fun server(): FakeFtp {
        val files = LinkedHashMap<String, ByteArray>()
        for (i in 0 until 3) files["/music/A/a$i.flac"] = ByteArray(70_000) { (it + i).toByte() }
        for (i in 0 until 3) files["/music/B/b$i.flac"] = ByteArray(70_000) { (it + i).toByte() }
        val dirs = linkedSetOf("/music", "/music/A", "/music/B", "/music/Empty")
        return FakeFtp(files, dirs).also { servers += it }
    }

    @Test fun permissionDenied_keepsCache_marksError_otherFolderUnaffected() {
        val f = server(); val lib = sim.rootScan(f)
        sim.openFolder(f, lib, "A"); sim.openFolder(f, lib, "B")
        val before = lib.tracks.map { it.path }.sorted()
        f.failListFor = setOf("/music/A")
        sim.openFolder(f, lib, "A", force = true)
        assertEquals(FolderStatus.SCAN_ERROR, lib.states["A"]!!.status)
        assertEquals("giữ nguyên dữ liệu", before, lib.tracks.map { it.path }.sorted())
        assertEquals(FolderStatus.METADATA_COMPLETE, lib.states["B"]!!.status)
        f.failListFor = emptySet(); sim.openFolder(f, lib, "A")           // lần mở sau tự thử lại
        assertEquals(FolderStatus.METADATA_COMPLETE, lib.states["A"]!!.status)
    }

    @Test fun emptyFolder_isListedOnce_recordedEmpty_reopenCostsNothing() {
        val f = server(); val lib = sim.rootScan(f)
        f.resetCounts(); sim.openFolder(f, lib, "Empty")
        assertEquals(1, f.count("MLSD") + f.count("LIST")); assertEquals(0, f.count("RETR"))
        assertEquals(emptyList<String>(), lib.states["Empty"]!!.subdirs); assertEquals(0, lib.states["Empty"]!!.files)
        f.resetCounts(); sim.openFolder(f, lib, "Empty")
        assertEquals("mở lại: dùng cache", 0, f.count("MLSD") + f.count("LIST"))
    }

    @Test fun listTimeout_failsFast_notHang() {
        val f = server(); f.latencyMs = 1500
        val c = FtpConfig("127.0.0.1", f.port, "u", "pw", root = "/music", connectTimeoutMs = 500, controlTimeoutMs = 400, dataTimeoutMs = 400)
        val t0 = System.currentTimeMillis()
        val r = runCatching { FtpConn(c).use { it.connect(); it.list("/music/A") } }
        assertTrue("phải lỗi, không treo", r.isFailure)
        assertTrue("trong vài giây", System.currentTimeMillis() - t0 < 8_000)
    }

    @Test fun nasOffThenOn_refreshOnlyThatFolder_noDuplicates() {
        val f = server(); val lib = sim.rootScan(f)
        sim.openFolder(f, lib, "A"); sim.openFolder(f, lib, "B")
        val port = f.port; val n = lib.tracks.size
        f.failListFor = setOf("/music/A", "/music/B")                       // NAS "chập chờn"
        sim.openFolder(f, lib, "A", force = true)
        f.failListFor = emptySet(); f.resetCounts()
        repeat(3) { sim.openFolder(f, lib, "A", force = true) }
        assertEquals("chỉ liệt kê A, 3 lần", 3, f.count("MLSD") + f.count("LIST"))
        assertEquals(0, f.count("RETR")); assertTrue(port == f.port)
        assertEquals("không nhân bản", n, lib.tracks.size)
        assertEquals(lib.tracks.size, lib.tracks.map { it.path }.toSet().size)
    }

    @Test fun serverDown_onOpen_neverThrows_keepsCache() {
        val f = server(); val lib = sim.rootScan(f); sim.openFolder(f, lib, "A")
        val n = lib.tracks.size; f.stop()
        sim.openFolder(f, lib, "A", force = true); sim.openFolder(f, lib, "B")
        assertEquals(n, lib.tracks.size)
    }
}
