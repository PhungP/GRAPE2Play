package com.grape.play;

/** Chữ ở màn Đang phát: dòng lớn = tên file, dòng nhỏ = Tên bài · Ca sỹ · Album. Không có Nghệ sĩ album. */
public final class NowText {
    private NowText() {}

    /** Tên file bỏ đuôi. Rỗng = không biết (đường dẫn chỉ là mã của đám mây / DLNA và chưa lưu tên file). */
    public static String fileBase(String path, String file) {
        String n = file;
        if (n.isEmpty()) {
            if (!(path.startsWith("/") || path.startsWith("smb://") || path.startsWith("ftp://"))) return "";
            n = path.substring(path.lastIndexOf('/') + 1);
        }
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    /** Dòng lớn: tên file; không biết tên file thì dùng tên bài. */
    public static String big(String path, String file, String title) {
        String b = fileBase(path, file);
        return b.isEmpty() ? title : b;
    }

    /** Dòng nhỏ: mục trống hoặc chữ giữ chỗ thì bỏ; tên bài trùng dòng lớn (file không có thẻ) thì không lặp lại. */
    public static String sub(String big, String title, String artist, String album) {
        StringBuilder sb = new StringBuilder();
        if (!title.equals(big)) add(sb, title);
        add(sb, artist);
        add(sb, album);
        return sb.toString();
    }

    /** Điện thoại: dòng lớn = tên bài trong thẻ; không có thì dùng {@code big} (tên file). */
    public static String song(String big, String title) {
        String s = title.trim();
        return s.isEmpty() || s.equals("Không tên") ? big : s;
    }

    /** Điện thoại: dòng nhỏ = Ca sỹ · Album, không lặp lại tên bài. */
    public static String artistAlbum(String artist, String album) {
        StringBuilder sb = new StringBuilder();
        add(sb, artist);
        add(sb, album);
        return sb.toString();
    }

    private static void add(StringBuilder sb, String v) {
        String s = v.trim();
        if (s.isEmpty() || s.equals("Không tên") || s.equals("Không rõ nghệ sĩ") || s.equals("Không rõ album") || s.equals("Tệp ngoài")) return;
        if (sb.length() > 0) sb.append(" · ");
        sb.append(s);
    }
}
