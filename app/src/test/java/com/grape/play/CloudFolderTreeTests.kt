package com.grape.play

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 3.5.4: cây thư mục của nguồn Drive gắn khoá (nguồn, thư mục) để mở thư mục thì đọc thẻ các file trực tiếp. Chỉ kiểm phần dựng cây; không gọi Drive thật. */
class CloudFolderTreeTests {
    private val src = Source("d1", "gdrive", "Drive", root = "sharedWithMe")
    @Before fun setUp() { SourceStore.list.value = listOf(src) }
    @After fun tearDown() { SourceStore.list.value = emptyList() }
    private fun tr(id: String, dir: String, ver: Int = 0) = Track("gd://d1/$id", "t$id", "a", "b", "g", 0, ver = ver, src = "d1", dir = dir)

    @Test fun nodesCarryCloudKey_matchingDirSegments() {
        val root = build(listOf(tr("1", ""), tr("2", "A"), tr("3", "A/B"), tr("4", "Drive/A/B")), emptyList(), emptyMap())
        val d = root.dirs["Drive"]!!
        assertEquals("d1" to "", d.cloud)
        assertEquals("d1" to "A", d.dirs["A"]!!.cloud)
        assertEquals("d1" to "A/B", d.dirs["A"]!!.dirs["B"]!!.cloud)
        assertNull("không phải FTP", d.ftp)
    }

    @Test fun nonCloudSource_hasNoCloudKey() {
        val t = Track("/sdcard/Music/x.flac", "x", "a", "b", "g", 0, src = "local")
        val root = build(listOf(t), emptyList(), emptyMap())
        fun walk(n: Node): Boolean = n.cloud == null && n.dirs.values.all { walk(it) }
        assertTrue(walk(root))
    }
}
