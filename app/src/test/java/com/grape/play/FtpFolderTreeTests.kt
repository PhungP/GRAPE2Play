package com.grape.play

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** P3: cây thư mục dựng từ danh sách bài + hồ sơ thư mục của nguồn FTP (thư mục chưa quét vẫn hiện). */
class FtpFolderTreeTests {
    private val src = Source("s1", "ftp", "NAS", host = "h", share = "ftp", root = "/music", user = "u", pass = "p")
    @Before fun setUp() { SourceStore.list.value = listOf(src) }
    @After fun tearDown() { SourceStore.list.value = emptyList() }

    private fun rec(p: String, subs: List<String>?, files: Int = 0) = FolderRec(p, FolderStatus.TREE_INDEXED, 1, 0, files, subs?.size ?: 0, 0, "", subs)
    private fun tr(path: String) = Track("ftp://s1/$path", "t", "a", "b", "g", 0, ver = 0, src = "s1")

    @Test fun rootOnly_showsSourceAndUnlistedChildren_withoutAnyTrack() {
        val root = build(emptyList(), listOf("s1"), mapOf("s1" to mapOf("" to rec("", listOf("Jazz", "Nhạc Việt")))))
        val n = root.dirs["NAS"]!!
        assertEquals("s1" to "", n.ftp); assertEquals(listOf("Jazz", "Nhạc Việt"), n.dirs.keys.toList())
        assertEquals("s1" to "Nhạc Việt", n.dirs["Nhạc Việt"]!!.ftp)
        assertEquals(0, root.count)
    }

    @Test fun nestedListedFolders_andTracks_keepKeys() {
        val st = mapOf("s1" to mapOf("" to rec("", listOf("A")), "A" to rec("A", listOf("sub"), 1)))
        val root = build(listOf(tr("A/x.flac")), listOf("s1"), st)
        val a = root.dirs["NAS"]!!.dirs["A"]!!
        assertEquals("s1" to "A", a.ftp); assertEquals(1, a.tracks.size)
        assertEquals("s1" to "A/sub", a.dirs["sub"]!!.ftp)
    }

    @Test fun legacyCacheWithoutSubdirs_stillTagsTrackFolders() {
        val st = mapOf("s1" to mapOf("A" to rec("A", null, 1)))
        val root = build(listOf(tr("A/B/x.flac")), emptyList(), st)
        assertEquals("s1" to "A/B", root.dirs["NAS"]!!.dirs["A"]!!.dirs["B"]!!.ftp)
    }

    @Test fun sourceWithoutRecord_isNotInvented() {
        val root = build(emptyList(), listOf("s1"), emptyMap())
        assertNull(root.dirs["NAS"])
    }
}
