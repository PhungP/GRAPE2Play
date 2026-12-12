package com.grape.play

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Cây A/X/1/Album/Đĩa: mở lần lượt từng cấp, mọi thư mục con và file ở cấp sâu nhất phải hiện (kể cả tên có [ ] ( ) như "[24bit-96kHz]"). */
class FtpDeepTreeTests {
    private val servers = ArrayList<FakeFtp>()
    private val src = Source("s1", "ftp", "NAS", host = "h", share = "ftp", root = "/music", user = "u", pass = "p")
    @Before fun setUp() { SourceStore.list.value = listOf(src) }
    @After fun tearDown() { servers.forEach { it.stop() }; SourceStore.list.value = emptyList() }

    private fun b(n: Int) = ByteArray(n) { (it * 7).toByte() }
    private fun fake(glob: Boolean): FakeFtp {
        val files = linkedMapOf<String, ByteArray>()
        val dirs = linkedSetOf("/music")
        fun d(p: String) { var x = ""; for (s in p.trim('/').split('/')) { x += "/$s"; dirs += x } }
        for (i in 1..3) files["/music/A/loose$i.flac"] = b(100 + i)
        for (x in listOf("X", "Y")) for (k in 1..3) {
            d("/music/A/$x/$k")
            files["/music/A/$x/loose$k.flac"] = b(200 + k)
            files["/music/A/$x/$k/own.flac"] = b(250 + k)
            for (alb in listOf("Album $k", "Album Hi [24bit-96kHz] ($k)")) {
                d("/music/A/$x/$k/$alb/CD1")
                for (t in 1..2) { files["/music/A/$x/$k/$alb/t$t.flac"] = b(300 + t); files["/music/A/$x/$k/$alb/CD1/d$t.flac"] = b(400 + t) }
            }
        }
        return FakeFtp(files, dirs).also { it.globArgs = glob; servers += it }
    }

    private fun walk(glob: Boolean) {
        val f = fake(glob); val sim = LazySim()
        val lib = sim.rootScan(f)
        val q = ArrayDeque(listOf("")); val seen = HashSet<String>()
        while (q.isNotEmpty()) {
            val rel = q.removeFirst(); if (!seen.add(rel)) continue
            sim.openFolder(f, lib, rel)
            q.addAll(lib.states[rel]?.subdirs.orEmpty().map { if (rel.isEmpty()) it else "$rel/$it" })
        }
        // 2 nhánh × 3 × 2 album × (1 + CD1) + A/X/k ... : mọi thư mục đều đã được liệt kê
        val album = "A/X/2/Album Hi [24bit-96kHz] (2)"
        assertTrue("album phải được duyệt: $seen", album in seen && "$album/CD1" in seen)
        assertEquals(2, lib.states[album]!!.files); assertEquals(listOf("CD1"), lib.states[album]!!.subdirs)
        assertEquals(2, lib.states["$album/CD1"]!!.files)
        val root = build(lib.tracks, listOf("s1"), mapOf("s1" to lib.states))
        var n = root.dirs["NAS"]!!
        for (s in album.split('/')) n = n.dirs[s] ?: fail("thiếu thư mục $s trong cây") as Nothing
        assertEquals(2, n.tracks.size); assertEquals(listOf("CD1"), n.dirs.keys.toList()); assertEquals(2, n.dirs["CD1"]!!.tracks.size)
        // cấp 3 (A/X/1) có cả file lẻ lẫn thư mục con album
        val one = root.dirs["NAS"]!!.dirs["A"]!!.dirs["X"]!!.dirs["1"]!!
        assertEquals(1, one.tracks.size); assertEquals(setOf("Album 1", "Album Hi [24bit-96kHz] (1)"), one.dirs.keys)
    }

    @Test fun deepTree_everyLevelShowsFilesAndSubfolders() = walk(glob = false)
    @Test fun deepTree_namesWithBrackets_whenServerGlobsListArguments() = walk(glob = true)
}
