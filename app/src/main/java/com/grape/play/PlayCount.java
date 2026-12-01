package com.grape.play;

/**
 * Khi nào một lần phát được tính là "đã nghe" (thuần Java, có test). Chỉ tính khi bài thật sự đã phát đủ lâu:
 * ít nhất 30 giây, hoặc một nửa thời lượng nếu bài ngắn hơn 60 giây. Bấm Phát rồi bỏ qua, phát lỗi, hoặc tạm dừng không tính.
 * Mỗi lần bắt đầu bài chỉ tính tối đa một lần.
 */
public final class PlayCount {
    public static final long MIN_MS = 30_000L, MIN_FLOOR_MS = 5_000L;
    private String path = ""; private long need, heard; private boolean counted;

    public static long threshold(long durationMs) {
        if (durationMs <= 0) return MIN_MS;
        return Math.max(MIN_FLOOR_MS, Math.min(MIN_MS, durationMs / 2));
    }
    /** Bài mới bắt đầu (kể cả phát lại cùng bài): đặt lại bộ đếm. */
    public void start(String p, long durationMs) { path = p == null ? "" : p; need = threshold(durationMs); heard = 0; counted = false; }
    /** Ghi nhận [ms] thật sự đang phát (gọi khi đang phát, không khi tạm dừng/lỗi). Trả về đường dẫn đúng một lần khi đủ ngưỡng, nếu không null. */
    public String listen(long ms) {
        if (counted || path.isEmpty() || ms <= 0) return null;
        heard += ms;
        if (heard >= need) { counted = true; return path; }
        return null;
    }
}
