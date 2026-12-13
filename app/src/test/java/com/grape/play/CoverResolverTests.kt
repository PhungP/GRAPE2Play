package com.grape.play

import org.junit.Assert.*
import org.junit.Test

/**
 * Hồi quy: ảnh bìa riêng của từng file không được dùng chung theo thư mục/album.
 * Lỗi gốc: khoá cache = nguồn|thư mục|album, nên ảnh nhúng của bài đầu tiên bị trả lại cho mọi bài còn lại.
 * Dùng bộ đọc giả (không có Android) — chứng minh logic khoá/ưu tiên/invalidation; KHÔNG thay cho thử trên thiết bị.
 */
class CoverResolverTests {
    private data class Img(val id: String, val bytes: Int = 100)

    private fun tr(path: String, album: String = "A", artist: String = "X", src: String = "local", size: Long = 1, mtime: Long = 1, dir: String = "") =
        Track(path, path.substringAfterLast('/'), artist, album, "", 1000, src = src, size = size, mtime = mtime, dir = dir)

    private class Env(
        val own: MutableMap<String, Img> = HashMap(),      // path -> ảnh nhúng riêng
        val folder: MutableMap<String, Img> = HashMap(),   // thư mục -> cover.jpg
        val user: MutableMap<String, Img> = HashMap(),     // userId -> ảnh người dùng
        maxBytes: Long = 1_000_000,
    ) {
        var ownReads = 0; var folderReads = 0
        val r = CoverResolver<Img>(
            maxBytes, { it.bytes }, { t -> t.artist + "|" + t.album },
            loadUser = { t -> user[t.artist + "|" + t.album] },
            loadOwn = { t -> ownReads++; own[t.path] },
            loadFolder = { t -> folderReads++; folder[t.folder] },
            hasUser = { t -> (t.artist + "|" + t.album) in user },
        )
    }

    @Test fun testA_sameFolder_differentEmbeddedArt() {
        val e = Env()
        val ts = (1..5).map { tr("/m/d/$it.flac", album = "Mix$it") }
        ts.forEach { e.own[it.path] = Img("art-${it.path}") }
        val got = ts.map { e.r.get(it)!!.id }
        assertEquals(ts.map { "art-${it.path}" }, got)
        assertEquals(5, got.toSet().size)
    }

    @Test fun testB_sameAlbum_differentEmbeddedArt_firstDoesNotOverride() {
        val e = Env()
        val ts = (1..3).map { tr("/m/alb/$it.mp3", album = "Same", artist = "Same") }
        ts.forEach { e.own[it.path] = Img("own${it.path}") }
        // bài đầu tiên được nạp trước (đúng kịch bản gây lỗi)
        assertEquals("own/m/alb/1.mp3", e.r.get(ts[0])!!.id)
        assertEquals("own/m/alb/2.mp3", e.r.get(ts[1])!!.id)
        assertEquals("own/m/alb/3.mp3", e.r.get(ts[2])!!.id)
    }

    @Test fun testC_noEmbedded_folderCoverShared_andReadOnce() {
        val e = Env(); e.folder["/m/c"] = Img("cover.jpg")
        val ts = (1..3).map { tr("/m/c/$it.wav", album = "C$it") }
        ts.forEach { assertEquals("cover.jpg", e.r.get(it)!!.id) }
        assertEquals("cover.jpg chỉ được đọc một lần cho cả thư mục", 1, e.folderReads)
    }

    @Test fun testD_twoAlbumsSameFolder_noMixing() {
        val e = Env()
        val a = (1..2).map { tr("/m/x/a$it.flac", album = "AlbumA", artist = "P") }
        val b = (1..2).map { tr("/m/x/b$it.flac", album = "AlbumB", artist = "Q") }
        a.forEach { e.own[it.path] = Img("A") }; b.forEach { e.own[it.path] = Img("B") }
        assertEquals(listOf("A", "A", "B", "B"), (a + b).map { e.r.get(it)!!.id })
        // Album A có ảnh người dùng → chỉ A đổi, B giữ ảnh nhúng của mình
        e.user["P|AlbumA"] = Img("USER")
        e.r.invalidateUser(a[0])
        assertEquals(listOf("USER", "USER", "B", "B"), (a + b).map { e.r.get(it)!!.id })
    }

    @Test fun embeddedBeatsFolder_folderOnlyWhenNoOwn() {
        val e = Env(); e.folder["/m/f"] = Img("folder")
        val withArt = tr("/m/f/1.mp3"); val without = tr("/m/f/2.mp3")
        e.own[withArt.path] = Img("own")
        assertEquals("own", e.r.get(withArt)!!.id)
        assertEquals("folder", e.r.get(without)!!.id)
    }

    @Test fun userCoverHasHighestPriority_andClearRestoresOriginal() {
        val e = Env(); val t = tr("/m/u/1.flac"); e.own[t.path] = Img("own")
        assertEquals("own", e.r.get(t)!!.id)
        e.user["X|A"] = Img("user"); e.r.invalidateUser(t)
        assertEquals("user", e.r.get(t)!!.id)
        e.user.remove("X|A"); e.r.invalidateUser(t)
        assertEquals("ảnh riêng của file không bị mất khi bỏ ảnh người dùng", "own", e.r.get(t)!!.id)
    }

    @Test fun noArtAnywhere_returnsNull_andIsRememberedPerKey() {
        val e = Env(); val t = tr("/m/n/1.mp3")
        assertNull(e.r.get(t)); assertNull(e.r.get(t))
        assertEquals(1, e.ownReads)
        // bài khác cùng thư mục vẫn được đọc ảnh riêng (không bị "không có ảnh" của bài trước chặn)
        val t2 = tr("/m/n/2.mp3"); e.own[t2.path] = Img("two")
        assertEquals("two", e.r.get(t2)!!.id)
    }

    @Test fun testF_fileChanged_sizeOrMtime_refreshesArt() {
        val e = Env(); val t = tr("/m/p/1.flac", size = 10, mtime = 5); e.own[t.path] = Img("old")
        assertEquals("old", e.r.get(t)!!.id)
        e.own[t.path] = Img("new")   // file được thay ảnh nhúng, cùng đường dẫn
        assertEquals("chưa quét lại: vẫn cache", "old", e.r.get(t)!!.id)
        val rescanned = t.copy(size = 11, mtime = 6)   // quét lại → size/mtime đổi
        assertEquals("new", e.r.get(rescanned)!!.id)
    }

    @Test fun testG_remoteSources_sameRelativePathDifferentSource_notShared() {
        val e = Env()
        val a = tr("smb://s1/music/1.flac", src = "s1", dir = "music"); val b = tr("smb://s2/music/1.flac", src = "s2", dir = "music")
        e.own[a.path] = Img("S1"); e.own[b.path] = Img("S2")
        assertEquals("S1", e.r.get(a)!!.id); assertEquals("S2", e.r.get(b)!!.id)
        assertNotEquals(CoverKeys.folder(a), CoverKeys.folder(b))
    }

    @Test fun trackAndFolderKeysNeverCollide() {
        val t = tr("/m/k/1.mp3")
        assertNotEquals(CoverKeys.track(t), CoverKeys.folder(t))
        assertNotEquals(CoverKeys.user("X|A"), CoverKeys.folder(t))
        assertTrue(CoverKeys.track(t).startsWith("t|")); assertTrue(CoverKeys.folder(t).startsWith("d|"))
    }

    @Test fun memoryBounded_lruEvicts_andStillCorrectAfterEviction() {
        val e = Env(maxBytes = 450)   // chứa tối đa 4 ảnh 100 byte
        val ts = (1..20).map { tr("/m/big/$it.flac") }
        ts.forEach { e.own[it.path] = Img(it.path) }
        ts.forEach { assertEquals(it.path, e.r.get(it)!!.id) }
        ts.forEach { assertEquals("đọc lại sau khi bị đẩy khỏi cache vẫn đúng ảnh", it.path, e.r.get(it)!!.id) }
    }

    // ---- Lỗi tạm thời (mạng/quyền/quá tải) KHÔNG được nhớ vĩnh viễn là "không có ảnh" (thư mục được chia sẻ không hiện bìa) ----
    @Test fun transientFailure_notCachedForever_retriesAfterCooldown() {
        var now = 1_000L; var fail = true; var reads = 0
        val r = CoverResolver<Img>(1_000_000, { it.bytes }, { "u" }, loadUser = { null },
            loadOwn = { reads++; if (fail) throw java.io.IOException("403") else Img("art") }, loadFolder = { null }, hasUser = { false })
        r.clock = { now }
        val t = tr("gd://s/f1", src = "s")
        assertNull(r.get(t)); assertTrue(r.hasTransientFailure(t))
        assertNull(r.get(t)); assertEquals("đang nghỉ: không dồn dập gọi lại", 1, reads)
        fail = false; now += CoverResolver.RETRY_MS + 1
        assertEquals("art", r.get(t)!!.id); assertFalse(r.hasTransientFailure(t))
    }

    @Test fun genuineNoArt_stillRemembered() {
        var reads = 0
        val r = CoverResolver<Img>(1_000_000, { it.bytes }, { "u" }, loadUser = { null }, loadOwn = { reads++; null }, loadFolder = { null }, hasUser = { false })
        val t = tr("/m/a.flac"); assertNull(r.get(t)); assertNull(r.get(t)); assertEquals(1, reads); assertFalse(r.hasTransientFailure(t))
    }
}
