package com.grape.play

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** P2: thêm nguồn / "Quét lại" FTP chỉ liệt kê thư mục gốc. Mô phỏng bằng các khối thuần của Library trên máy chủ FTP giả (không phải NAS thật). */
class FtpRootOnlyTests {
    private val servers = ArrayList<FakeFtp>()
    @After fun tearDown() { servers.forEach { it.stop() } }
    private val sim = LazySim()
    private fun server(): FakeFtp {
        val files = LinkedHashMap<String, ByteArray>()
        for (i in 0 until 6) files["/music/Nhạc Việt/Trịnh Công Sơn/b$i.flac"] = ByteArray(70_000) { (it + i).toByte() }
        for (i in 0 until 4) files["/music/Nhạc Việt/x$i.flac"] = ByteArray(70_000) { (it + i).toByte() }
        for (i in 0 until 3) files["/music/Jazz/Live/j$i.flac"] = ByteArray(70_000) { (it + i).toByte() }
        files["/music/top.flac"] = ByteArray(70_000)
        files["/music/ghichu.txt"] = ByteArray(10)
        val dirs = LinkedHashSet<String>(); dirs += "/music"
        for (f in files.keys) { var p = f.substringBeforeLast('/'); while (p.length > 1) { dirs += p; p = p.substringBeforeLast('/') } }
        return FakeFtp(files, dirs).also { servers += it }
    }

    @Test fun addSource_listsOnlyRoot_oneCommand_noReads_noSize() {
        val f = server(); val lib = sim.rootScan(f)
        assertEquals("đúng một lệnh liệt kê", 1, f.count("MLSD") + f.count("LIST"))
        assertEquals(0, f.count("RETR")); assertEquals(0, f.count("SIZE")); assertEquals(0, f.count("MDTM"))
        assertEquals("chỉ file nhạc ở gốc, giữ chỗ chưa đọc thẻ", listOf("top"), lib.tracks.map { it.title })
        assertTrue(lib.tracks.all { it.ver == 0 })
    }

    @Test fun addSource_recordsRootSubdirs_unicode_otherFoldersUnknown() {
        val f = server(); val lib = sim.rootScan(f)
        assertEquals(listOf("Jazz", "Nhạc Việt"), lib.states[""]!!.subdirs)
        assertNull("thư mục con chưa liệt kê", lib.states["Jazz"])
    }

    @Test fun rescan_isStillRootOnly_andKeepsAlreadyOpenedFolders() {
        val f = server(); val lib = sim.rootScan(f)
        sim.openFolder(f, lib, "Jazz/Live")
        val tracksBefore = lib.tracks.size
        f.resetCounts(); sim.rootScan(f, lib)
        assertEquals(1, f.count("MLSD") + f.count("LIST")); assertEquals(0, f.count("RETR"))
        assertEquals("không mất dữ liệu thư mục đã mở", tracksBefore, lib.tracks.size)
        assertEquals(FolderStatus.METADATA_COMPLETE, lib.states["Jazz/Live"]!!.status)
    }

    @Test fun nasOffline_onAddSource_keepsCache_noRecord() {
        val f = server(); val lib = sim.rootScan(f); sim.openFolder(f, lib, "Jazz/Live")
        val before = lib.tracks.size; f.stop()
        sim.rootScan(f, lib)
        assertEquals(before, lib.tracks.size)
    }
}
