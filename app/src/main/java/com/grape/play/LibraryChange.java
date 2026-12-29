package com.grape.play;

/** Quyết định có cần quét lại bộ nhớ máy không (thuần Java, có test). Dấu vân tay = số bài + tổng theo (đường dẫn, cỡ, ngày sửa) mà Android đang biết. */
public final class LibraryChange {
    public static final long MAX_AGE_MS = 6 * 60 * 60_000L;
    /** Vừa quét xong trong khoảng này và chưa có dấu vân tay: coi lần quét đó đã bao quát, không quét lần nữa. */
    public static final long FRESH_MS = 60_000L;

    public static String signature(int count, long sum) { return count + ":" + sum; }

    public static long add(long sum, String path, long size, long modified) {
        return sum + (((long) (path == null ? 0 : path.hashCode())) * 31 + size) * 31 + modified;
    }

    /** [stored] = dấu vân tay ở lần quét trước (null = chưa có); [now] = hiện tại (null = không đọc được từ Android). */
    public static boolean rescanDue(String stored, String now, long lastCompleteMs, long nowMs) {
        boolean fresh = lastCompleteMs > 0 && nowMs >= lastCompleteMs && nowMs - lastCompleteMs < FRESH_MS;
        boolean old = lastCompleteMs <= 0 || nowMs < lastCompleteMs || nowMs - lastCompleteMs >= MAX_AGE_MS;
        if (now != null && stored != null && !now.equals(stored)) return true;
        if (stored == null) return !fresh;
        return old;
    }
}
