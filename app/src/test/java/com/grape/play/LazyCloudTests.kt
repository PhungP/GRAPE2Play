package com.grape.play

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * Quét lười Drive/OneDrive: kiểm bằng các khối THUẦN của [LazyCloud] trên Drive GIẢ đếm số lần liệt kê.
 * KHÔNG chạy Library/Compose, KHÔNG gọi Google Drive / Microsoft Graph thật: phân trang, thử lại, làm mới token nằm trong Cloud.list nên chưa được test ở đây.
 */
class LazyCloudTests {
    private fun dir(id: String, name: String) = CloudItem(id, name, true)
    private fun song(id: String, name: String, size: Long = 100, mtime: Long = 5) = CloudItem(id, name, false, "audio/flac", size, mtime)

    /** Drive giả: root → A, B ; A → A1 ; mỗi lần liệt kê một thư mục được ghi lại. */
    private class FakeDrive(val tree: Map<String, List<CloudItem>>) {
        val calls = ArrayList<String>()
        fun list(id: String): List<CloudItem> { calls += id; return tree[id].orEmpty() }
    }
    private fun drive() = FakeDrive(mapOf(
        "root" to listOf(dir("A", "Album A"), dir("B", "Album B"), song("r1", "top.flac"), CloudItem("t", "ghichu.txt", false, "text/plain")),
        "A" to listOf(dir("A1", "Disc 1"), song("a1", "a1.flac"), song("a2", "a2.flac")),
        "A1" to listOf(song("d1", "d1.flac")),
        "B" to listOf(song("b1", "b1.flac")),
    ))
    private val audio: (CloudItem) -> Boolean = { Cloud.isAudioItem(it) }
    private fun listOne(d: FakeDrive, key: String, ids: List<String>) = LazyCloud.interpret("gd", "s1", key, ids.flatMap { d.list(it) }, audio)

    @Test fun rootListing_isOneRequest_noRecursion() {
        val d = drive(); val l = listOne(d, "", listOf("root"))
        assertEquals(listOf("root"), d.calls)
        assertEquals(listOf("Album A", "Album B"), l.subdirs)
        assertEquals(listOf("top.flac"), l.files.map { it.name })      // .txt bị bỏ
        assertEquals(mapOf("Album A" to listOf("A"), "Album B" to listOf("B")), l.childIds)
    }

    @Test fun openingFolder_queriesOnlyThatFolder_thenOnlyTheChild() {
        val d = drive(); val root = listOne(d, "", listOf("root"))
        val a = listOne(d, "Album A", root.childIds.getValue("Album A"))
        assertEquals(listOf("root", "A"), d.calls)          // B và A1 chưa bị đụng
        val a1 = listOne(d, "Album A/Disc 1", a.childIds.getValue("Album A/Disc 1"))
        assertEquals(listOf("root", "A", "A1"), d.calls)    // vẫn không có B
        assertEquals(listOf("d1.flac"), a1.files.map { it.name })
        assertEquals("Album A/Disc 1", a1.files[0].dir)
        assertEquals("gd://s1/d1", a1.files[0].path)
    }

    @Test fun requestCount_equalsFoldersOpened_notDriveSize() {
        val d = drive(); val root = listOne(d, "", listOf("root"))
        repeat(1) { listOne(d, "Album B", root.childIds.getValue("Album B")) }
        assertEquals("2 thư mục đã mở = 2 request, dù Drive có nhiều thư mục hơn", 2, d.calls.size)
    }

    @Test fun duplicateFilesAndSameNameFolders_areMerged() {
        val l = LazyCloud.interpret("od", "s2", "", listOf(dir("x1", "Jazz"), dir("x2", "jazz"), dir("x1", "Jazz"), song("f", "a.flac"), song("f", "a.flac")), audio)
        assertEquals(1, l.subdirs.size)
        assertEquals(listOf("x1", "x2"), l.childIds.values.single())
        assertEquals(1, l.files.size)
        assertEquals("od://s2/f", l.files[0].path)
    }

    private fun mk(f: CloudFile) = Track(f.path, f.name.substringBeforeLast('.'), "Không rõ nghệ sĩ", "x", "Không rõ thể loại", 0L, 0, "s1", size = f.size, mtime = f.mtime, ver = 0, dir = f.dir)

    @Test fun reconcile_keepsReadTags_marksChanged_dropsRemoved_addsNew() {
        val read = mk(CloudFile("gd://s1/a", "a.flac", "X", 100, 5)).copy(ver = 2, artist = "Sơn Tùng", durationMs = 1000)
        val chg = mk(CloudFile("gd://s1/b", "b.flac", "X", 100, 5)).copy(ver = 2, artist = "Mỹ Tâm")
        val gone = mk(CloudFile("gd://s1/c", "c.flac", "X", 100, 5))
        val files = listOf(CloudFile("gd://s1/a", "a.flac", "X", 100, 5), CloudFile("gd://s1/b", "b.flac", "X", 999, 7), CloudFile("gd://s1/n", "n.flac", "X", 50, 1))
        val d = LazyCloud.reconcile(listOf(read, chg, gone), files, ::mk)
        assertEquals(1, d.added); assertEquals(1, d.changed); assertEquals(1, d.unchanged)
        assertEquals(setOf("gd://s1/c"), d.removed)
        assertEquals("giữ thẻ đã đọc", "Sơn Tùng", d.tracks.first { it.path.endsWith("/a") }.artist)
        assertEquals(2, d.tracks.first { it.path.endsWith("/a") }.ver)
        val b = d.tracks.first { it.path.endsWith("/b") }
        assertEquals("file đổi: giữ thẻ cũ, đọc lại", 0, b.ver); assertEquals("Mỹ Tâm", b.artist); assertEquals(999L, b.size)
        assertEquals(0, d.tracks.first { it.path.endsWith("/n") }.ver)
    }

    @Test fun refresh_withNoChange_changesNothing() {
        val t = mk(CloudFile("gd://s1/a", "a.flac", "X", 100, 5)).copy(ver = 2)
        val d = LazyCloud.reconcile(listOf(t), listOf(CloudFile("gd://s1/a", "a.flac", "X", 100, 5)), ::mk)
        assertEquals(0, d.added); assertEquals(0, d.changed); assertTrue(d.removed.isEmpty()); assertEquals(listOf(t), d.tracks)
    }

    @Test fun treeStore_roundTrip_unicodeAndSpecialChars_andRestart() {
        val dirF = File.createTempFile("lazy", "d").let { it.delete(); it.mkdirs(); it }
        val m = mapOf("Nhạc Việt/Trịnh, Công\tSơn" to listOf("id,1", "id 2"), "Jazz" to listOf("x"))
        CloudTreeStore(dirF).addAll("s1", m)
        val after = CloudTreeStore(dirF).get("s1")      // "khởi động lại": instance mới đọc từ đĩa
        assertEquals(m, after)
        dirF.deleteRecursively()
    }

    @Test fun treeStore_twoSources_neverMix_andRemoveOnlyOne() {
        val dirF = File.createTempFile("lazy", "d").let { it.delete(); it.mkdirs(); it }
        val st = CloudTreeStore(dirF)
        st.addAll("g1", mapOf("A" to listOf("1"))); st.addAll("o1", mapOf("A" to listOf("2")))
        assertEquals(listOf("1"), st.get("g1")["A"]); assertEquals(listOf("2"), st.get("o1")["A"])
        st.remove("g1"); assertTrue(CloudTreeStore(dirF).get("g1").isEmpty()); assertEquals(listOf("2"), CloudTreeStore(dirF).get("o1")["A"])
        dirF.deleteRecursively()
    }

    @Test fun treeDecode_truncatedOrForeign_isNull() {
        val raw = LazyCloud.encodeTree(mapOf("A" to listOf("1"), "B" to listOf("2")))
        assertNull(LazyCloud.decodeTree(raw.substringBeforeLast("END")))
        assertNull(LazyCloud.decodeTree("hello"))
        assertNotNull(LazyCloud.decodeTree(raw))
    }

    @Test fun scanMode_defaultsToStandard_andOnlyCloudCanBeLazy() {
        assertFalse(Source("a", "gdrive", "x").lazyScan)
        assertFalse(Source("a", "onedrive", "x").lazyScan)
        assertTrue(Source("a", "gdrive", "x", scan = LazyCloud.MODE).lazyScan)
        assertTrue(Source("a", "onedrive", "x", scan = LazyCloud.MODE).lazyScan)
        assertFalse("NAS/FTP/SMB/cục bộ không bao giờ lười", listOf("smb", "ftp", "local", "dlna", "gdlink").any { Source("a", it, "x", scan = LazyCloud.MODE).lazyScan })
    }

    @Test fun sourcesFile_keepsScanKey_andOldRecordsStillDecode() {
        val rec = listOf(linkedMapOf("id" to "a", "t" to "gdrive", "n" to "G", "sm" to "lazy"), linkedMapOf("id" to "b", "t" to "gdrive", "n" to "Cũ"))
        val back = PersistCodec.decodeSources(PersistCodec.encodeRecords(rec))!!
        assertEquals("lazy", back[0]["sm"]); assertNull("nguồn cũ không có khoá → Quét đầy đủ", back[1]["sm"])
    }

    @Test fun childKeys() {
        assertEquals("A", LazyCloud.childKey("", "A")); assertEquals("A/B", LazyCloud.childKey("A", "B"))
    }

    // ---- 3.8.1: id trùng trong "Được chia sẻ với tôi" (crash LazyColumn) và đổi chế độ khi đang đăng nhập ----
    @Test fun distinctById_dropsRepeatedIds_keepsFirstAndOrder() {
        val items = listOf(dir("X", "Chia sẻ 1"), dir("Y", "Y"), dir("X", "Shortcut tới X"), song("s", "a.flac"), song("s", "a.flac"))
        val out = LazyCloud.distinctById(items)
        assertEquals(listOf("X", "Y", "s"), out.map { it.id })
        assertEquals("Chia sẻ 1", out[0].name)
    }

    @Test fun withMode_togglesOnlyScan_keepsLoginAndRoots() {
        val s = Source("s1", "onedrive", "OneDrive · a@b", host = "work", root = "sharedWithMe", url = "/", user = "a@b", pass = "refresh")
        val lz = LazyCloud.withMode(s, true)
        assertTrue(lz.lazyScan); assertEquals("refresh", lz.pass); assertEquals("sharedWithMe", lz.root)
        val back = LazyCloud.withMode(lz, false)
        assertFalse(back.lazyScan); assertEquals(s, back)
    }
}
