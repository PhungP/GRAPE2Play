package com.grape.play;

import java.util.Locale;

/**
 * Chọn "cây thư mục thật" trong các container của máy chủ DLNA/NAS (thuần Java, có test). Nhiều máy chủ (Synology, MinimServer, WiiM…)
 * đưa nhiều kiểu xem (Album, Nghệ sĩ, Thể loại, Thư mục…), thường đặt trong một container gốc như "Music". Nếu không chọn đúng cây thư mục,
 * app quét theo kiểu xem Album và tab Thư mục chỉ thấy danh sách album thay vì thư mục thật.
 */
public final class DlnaViews {
    private DlnaViews() {}

    private static final String[] EXACT = {"browse folders", "folders", "folder", "by folder", "folder view", "file system", "filesystem", "files", "thư mục", "directories", "directory", "browse by folder", "music folders", "music folder"};

    /** Kiểu xem theo thuộc tính (không phải thư mục): bỏ qua khi tìm cây thư mục. */
    public static boolean isAttributeView(String title, String cls) {
        String c = cls == null ? "" : cls.toLowerCase(Locale.ROOT), t = title == null ? "" : title.toLowerCase(Locale.ROOT);
        return c.contains("musicalbum") || c.contains("musicartist") || c.contains("musicgenre") || c.contains("playlistcontainer")
            || t.equals("albums") || t.equals("album") || t.equals("artists") || t.equals("artist") || t.equals("genres") || t.equals("genre") || t.equals("playlists");
    }

    private static boolean isFolderish(String title) {
        String t = title == null ? "" : title.trim().toLowerCase(Locale.ROOT);
        for (String e : EXACT) if (t.equals(e)) return true;
        return false;
    }
    private static boolean mentionsFolder(String title) {
        String t = title == null ? "" : title.trim().toLowerCase(Locale.ROOT);
        return t.contains("folder") || t.contains("thư mục") || t.contains("director");
    }

    /** Chỉ số container là cây thư mục (tên khớp chính xác trước, rồi tên có chữ folder/thư mục/directory), -1 nếu không có. */
    public static int pick(String[] titles, String[] classes) {
        for (int i = 0; i < titles.length; i++) if (isFolderish(titles[i])) return i;
        for (int i = 0; i < titles.length; i++) if (mentionsFolder(titles[i]) && !isAttributeView(titles[i], classes[i])) return i;
        return -1;
    }

    /** Khi không tìm được cây thư mục: chỉ số các container loại thư mục lưu trữ (storageFolder), nếu có. */
    public static boolean isStorageFolder(String cls) { return cls != null && cls.toLowerCase(Locale.ROOT).contains("storagefolder"); }
}
