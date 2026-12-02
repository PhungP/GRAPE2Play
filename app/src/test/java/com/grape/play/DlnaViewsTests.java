package com.grape.play;

final class DlnaViewsTests {
    private DlnaViewsTests() {}
    private static void check(boolean ok, String name) { if (!ok) throw new AssertionError(name); System.out.println("PASS  " + name); }
    static void run() {
        check(DlnaViews.pick(new String[]{"Music", "Photo", "Video"}, new String[]{"", "", ""}) == -1, "DV1. gốc Synology (Music/Photo/Video): chưa thấy cây thư mục ở cấp này");
        check(DlnaViews.pick(new String[]{"Album", "Artist", "Genre", "Folder"}, new String[]{"object.container.album.musicAlbum", "object.container.person.musicArtist", "object.container.genre.musicGenre", "object.container"}) == 3, "DV2. trong Music: chọn 'Folder', không chọn Album/Artist/Genre");
        check(DlnaViews.pick(new String[]{"Albums", "Artists", "Browse Folders"}, new String[]{"", "", ""}) == 2, "DV3. 'Browse Folders' (khớp cũ) vẫn chọn được");
        check(DlnaViews.pick(new String[]{"All Albums", "Folders by name"}, new String[]{"", ""}) == 1, "DV4. tên chứa 'folder' (không khớp chính xác) vẫn chọn được");
        check(DlnaViews.pick(new String[]{"Albums", "Artists"}, new String[]{"", ""}) == -1, "DV5. chỉ có Album/Artist: không có cây thư mục → -1 (giữ cách quét cũ)");
        check(DlnaViews.pick(new String[]{"Thư mục", "Album"}, new String[]{"", ""}) == 0, "DV6. tiếng Việt 'Thư mục'");
        check(DlnaViews.pick(new String[]{"[Albums]", "[Artists]", "[Folders]"}, new String[]{"object.container", "object.container", "object.container"}) == 2 && DlnaViews.pick(new String[]{"[Albums]", "[folders]"}, new String[]{"", ""}) == 1, "DV9. MinimServer: container \"[Folders]\" (có ngoặc vuông) được chọn");
        check(DlnaViews.isAttributeView("Albums", "") && DlnaViews.isAttributeView("x", "object.container.album.musicAlbum") && !DlnaViews.isAttributeView("Folder", "object.container.storageFolder"), "DV7. nhận biết kiểu xem theo thuộc tính");
        check(DlnaViews.isStorageFolder("object.container.storageFolder") && !DlnaViews.isStorageFolder("object.container.album.musicAlbum") && !DlnaViews.isStorageFolder(null), "DV8. storageFolder");
    }
}
