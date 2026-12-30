package com.grape.play;

/** Phần thuần Java của việc cập nhật thư viện theo danh sách nhạc của Android: chỉ đọc lại file mới hoặc đã đổi. */
public final class LibraryDelta {
    /** Cùng quy tắc bỏ qua như lần quét đầy đủ: thư mục/file ẩn, thư mục Android và LOST.DIR. */
    public static boolean visible(String path) {
        String[] p = path.split("/");
        for (int i = 1; i < p.length; i++) {
            if (p[i].startsWith(".")) return false;
            if (i < p.length - 1 && (p[i].equals("Android") || p[i].equals("LOST.DIR"))) return false;
        }
        return true;
    }

    /** [cachedSize] = null: bài chưa có. Android ghi ngày sửa theo giây, cache theo mili giây. true chỉ là "cần xem lại file". */
    public static boolean maybeChanged(Long cachedSize, long cachedMtimeMs, long size, long modifiedSec) {
        return cachedSize == null || cachedSize != size || cachedMtimeMs / 1000 != modifiedSec;
    }

    /** Gốc ổ chứa [path]: chỉ xoá bài khi ổ đó còn đọc được (USB rút ra thì giữ nguyên). */
    public static String volumeRoot(String path) {
        String[] p = path.split("/");
        int n = path.startsWith("/storage/emulated/") ? 4 : 3;
        if (p.length <= n) return null;
        StringBuilder b = new StringBuilder();
        for (int i = 1; i < n; i++) b.append('/').append(p[i]);
        return b.toString();
    }
}
