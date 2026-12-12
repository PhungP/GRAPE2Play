package com.grape.play

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FolderScanStateTests {
    private fun e(rel: String, size: Long = 10, mtime: Long = 20, meta: Boolean = false) = TreeEntry(rel, size, mtime, meta)

    @Test fun summarize_countsDirectFilesSubdirsPending() {
        val m = FolderIndex.summarize(listOf(e("a/1.flac"), e("a/2.flac", meta = true), e("a/b/3.flac"), e("a/c/d/4.flac"), e("r.flac")))
        assertEquals(Triple(1, 1, 1), m[""])            // gốc: 1 file, 1 thư mục con (a), 1 chờ thẻ
        assertEquals(Triple(2, 2, 1), m["a"])           // a: 2 file, con b và c, 1 chờ
        assertEquals(Triple(1, 0, 1), m["a/b"])
        assertEquals(Triple(0, 1, 0), m["a/c"])         // chỉ có thư mục con
        assertEquals(Triple(1, 0, 1), m["a/c/d"])
    }

    @Test fun firstTreeScan_everyFolderIndependent() {
        val r = FolderIndex.applyTree(emptyMap(), listOf(e("a/1.flac"), e("b/2.flac", meta = true)), 100, true)
        assertEquals(FolderStatus.TREE_INDEXED, r["a"]!!.status); assertEquals(FolderStatus.METADATA_COMPLETE, r["b"]!!.status)
        assertEquals(100L, r["a"]!!.treeAt)
        assertEquals(FolderStatus.NOT_SCANNED, FolderIndex.statusOf(r, "zzz"))
        assertTrue(FolderIndex.needsWork(r, "a")); assertFalse(FolderIndex.needsWork(r, "b")); assertTrue(FolderIndex.needsWork(r, "zzz"))
    }

    @Test fun refreshOneFolder_doesNotTouchOthers() {
        var m = FolderIndex.applyTree(emptyMap(), listOf(e("a/1.flac"), e("b/2.flac")), 1, true)
        m = FolderIndex.markScanning(m, "a"); assertEquals(FolderStatus.METADATA_SCANNING, m["a"]!!.status); assertEquals(FolderStatus.TREE_INDEXED, m["b"]!!.status)
        m = FolderIndex.markComplete(m, "a", 50)
        assertEquals(FolderStatus.METADATA_COMPLETE, m["a"]!!.status); assertEquals(50L, m["a"]!!.metaAt); assertEquals(0, m["a"]!!.pending)
        assertEquals(FolderStatus.TREE_INDEXED, m["b"]!!.status)
        m = FolderIndex.markError(m, "b"); assertEquals(FolderStatus.SCAN_ERROR, m["b"]!!.status); assertEquals(FolderStatus.METADATA_COMPLETE, m["a"]!!.status)
        assertSame("thư mục không tồn tại: không đổi", m, FolderIndex.markError(m, "nope"))
    }

    @Test fun completeFolder_changedListing_becomesNeedsRefresh_unchangedStaysComplete() {
        var m = FolderIndex.applyTree(emptyMap(), listOf(e("a/1.flac", meta = true), e("b/2.flac", meta = true)), 1, true)
        // a: file đổi size (thẻ bị đánh dấu chờ đọc lại); b: không đổi
        m = FolderIndex.applyTree(m, listOf(e("a/1.flac", size = 99), e("b/2.flac", meta = true)), 2, true)
        assertEquals(FolderStatus.NEEDS_REFRESH, m["a"]!!.status); assertEquals(1, m["a"]!!.pending)
        assertEquals(FolderStatus.METADATA_COMPLETE, m["b"]!!.status)
    }

    @Test fun newFileAppearsInCompleteFolder() {
        var m = FolderIndex.applyTree(emptyMap(), listOf(e("a/1.flac", meta = true)), 1, true)
        m = FolderIndex.applyTree(m, listOf(e("a/1.flac", meta = true), e("a/2.flac")), 2, true)
        assertEquals(FolderStatus.NEEDS_REFRESH, m["a"]!!.status); assertEquals(2, m["a"]!!.files)
    }

    @Test fun errorStateKeptWhenListingUnchanged() {
        var m = FolderIndex.applyTree(emptyMap(), listOf(e("a/1.flac")), 1, true)
        m = FolderIndex.markError(m, "a")
        m = FolderIndex.applyTree(m, listOf(e("a/1.flac")), 2, true)
        assertEquals(FolderStatus.SCAN_ERROR, m["a"]!!.status)
    }

    @Test fun partialScan_neverRemovesFolders_completeScanDoes() {
        val m = FolderIndex.applyTree(emptyMap(), listOf(e("a/1.flac"), e("b/2.flac")), 1, true)
        val part = FolderIndex.applyTree(m, listOf(e("a/1.flac")), 2, false)
        assertTrue("một phần: giữ b", "b" in part); assertEquals(2L, part["a"]!!.treeAt); assertEquals(1L, part["b"]!!.treeAt)
        val full = FolderIndex.applyTree(m, listOf(e("a/1.flac")), 2, true)
        assertFalse("hoàn chỉnh: gỡ b", "b" in full)
    }

    @Test fun signature_changesWithSizeMtimeName_notWithOrder() {
        fun sig(l: List<TreeEntry>) = FolderIndex.applyTree(emptyMap(), l, 0, true)["a"]!!.sig
        val base = sig(listOf(e("a/1.flac"), e("a/2.flac")))
        assertEquals(base, sig(listOf(e("a/2.flac"), e("a/1.flac"))))
        assertNotEquals(base, sig(listOf(e("a/1.flac", size = 11), e("a/2.flac"))))
        assertNotEquals(base, sig(listOf(e("a/1.flac", mtime = 21), e("a/2.flac"))))
        assertNotEquals(base, sig(listOf(e("a/1.flac"), e("a/3.flac"))))
    }

    @Test fun codec_roundTrip_unicodeTabsNewlinesBackslash_scanningNotPersisted() {
        var m = FolderIndex.applyTree(emptyMap(), listOf(e("Nhạc Việt/Trịnh Công Sơn/1.flac"), e("tab\there/x\\y\nz/2.flac", meta = true), e("r.mp3")), 7, true)
        m = FolderIndex.markScanning(m, "Nhạc Việt/Trịnh Công Sơn")
        val back = FolderIndex.decode(FolderIndex.encode(m))!!
        assertEquals(m.keys, back.keys)
        assertEquals(FolderStatus.TREE_INDEXED, back["Nhạc Việt/Trịnh Công Sơn"]!!.status)
        assertEquals(m["tab\there/x\\y\nz"], back["tab\there/x\\y\nz"])
    }

    @Test fun subdirs_roundTrip_unknownVsEmptyVsNames_unicodeAndSpecialChars() {
        var m = FolderIndex.settle(emptyMap(), "", 1, 0, 3, 0, "s", true, false, listOf("Nhạc Việt", "tab\there", "x\\y\nz"))
        m = FolderIndex.settle(m, "Trống", 1, 0, 0, 0, "s", true, false, emptyList())
        m = FolderIndex.settle(m, "ChuaBiet", 1, 0, null, 0, null, false, false)
        val back = FolderIndex.decode(FolderIndex.encode(m))!!
        assertEquals(listOf("Nhạc Việt", "tab\there", "x\\y\nz"), back[""]!!.subdirs)
        assertEquals(emptyList<String>(), back["Trống"]!!.subdirs)
        assertNull("chưa liệt kê = chưa biết", back["ChuaBiet"]!!.subdirs)
        assertEquals(m, back)
    }

    @Test fun subdirs_keptWhenLaterSettleDoesNotRelist() {
        var m = FolderIndex.settle(emptyMap(), "A", 1, 1, 2, 0, "s", true, false, listOf("x", "y"))
        m = FolderIndex.settle(m, "A", 2, 1, null, 0, null, false, false)
        assertEquals(listOf("x", "y"), m["A"]!!.subdirs)
        m = FolderIndex.settle(m, "A", 3, 1, 1, 0, "s2", true, false, listOf("x"))
        assertEquals(listOf("x"), m["A"]!!.subdirs)
    }

    @Test fun decode_v1FileFrom350_readsWithUnknownSubdirs() {
        val v1 = "GRAPE-FOLDERS 1\nA\tMETADATA_COMPLETE\t5\t6\t2\t0\t0\tabc\nEND 1\n"
        val r = FolderIndex.decode(v1)!!
        assertEquals(FolderStatus.METADATA_COMPLETE, r["A"]!!.status); assertEquals(2, r["A"]!!.files); assertNull(r["A"]!!.subdirs)
    }

    @Test fun applyTree_keepsSubdirsOfExistingRecord() {
        val old = FolderIndex.settle(emptyMap(), "a", 1, 1, 1, 1, "s", true, false, listOf("k"))
        assertEquals(listOf("k"), FolderIndex.applyTree(old, listOf(e("a/1.flac")), 2, true)["a"]!!.subdirs)
    }

    @Test fun codec_rejectsTruncatedOrForeign_keepsGoodLinesOnSingleBadLine() {
        val m = FolderIndex.applyTree(emptyMap(), listOf(e("a/1.flac"), e("b/2.flac")), 1, true)
        val raw = FolderIndex.encode(m)
        assertNull("cụt", FolderIndex.decode(raw.substringBeforeLast("END")))
        assertNull("sai đầu", FolderIndex.decode("hello\nEND 0\n"))
        assertNull("rỗng", FolderIndex.decode(""))
        val bad = raw.replaceFirst("TREE_INDEXED", "WHAT")
        val r = FolderIndex.decode(bad)!!; assertEquals("3 thư mục (gốc, a, b) trừ 1 dòng hỏng", 2, r.size)
    }

    @Test fun store_persistsAcrossInstances_corruptFileMeansUnknown_removeDeletes() {
        val d = java.nio.file.Files.createTempDirectory("fs").toFile()
        try {
            val s1 = FolderStateStore(d)
            s1.update("x") { FolderIndex.applyTree(it, listOf(e("a/1.flac")), 5, true) }
            val s2 = FolderStateStore(d)
            assertEquals(FolderStatus.TREE_INDEXED, s2.load("x")["a"]!!.status)
            // hai nguồn độc lập
            assertTrue(s2.load("y").isEmpty())
            File(d, "src_x.folders.txt").writeText("GRAPE-FOLDERS 1\na\tTREE")          // cụt
            assertTrue("file hỏng → chưa biết, không ném lỗi", FolderStateStore(d).load("x").isEmpty())
            s1.remove("x"); assertFalse(File(d, "src_x.folders.txt").exists()); assertTrue(s1.get("x").isEmpty())
        } finally { d.deleteRecursively() }
    }

    @Test fun pendingFtp_countsOnlyFtpTracksWithoutMeta() {
        fun t(path: String, ver: Int) = Track(path, "t", "a", "b", "g", 0, ver = ver)
        val all = listOf(t("ftp://s/a.flac", 0), t("ftp://s/b.flac", 2), t("smb://s/c.flac", 0), t("/sdcard/d.flac", 0))
        assertEquals(1, FolderReconcile.pendingFtp(all, 2))
        assertEquals(0, FolderReconcile.pendingFtp(emptyList(), 2))
    }
}
