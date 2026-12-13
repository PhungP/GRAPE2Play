package com.grape.play;

/**
 * Điều kiện chạy quét thư viện lúc khởi động (thuần Java, có test): đúng MỘT lần mỗi tiến trình, bất kể cache đã được nạp trước hay chưa.
 * Lỗi cũ: Activity chỉ quét khi thư viện còn trống; nếu LibraryProvider (launcher TV) đánh thức tiến trình và nạp cache trước thì quét khởi động bị bỏ qua.
 */
public final class StartupScan {
    private boolean started;

    /** true = người gọi phải khởi chạy quét khởi động (lần đầu, hoặc lần trước chưa chạy xong). */
    public synchronized boolean tryBegin() { if (started) return false; started = true; return true; }

    /** [completed] = false (ngoại lệ/bị hủy giữa chừng): cho phép thử lại ở lần khởi động Activity kế tiếp. */
    public synchronized void finished(boolean completed) { if (!completed) started = false; }

    /** Quét lại bộ nhớ máy lúc khởi động có cần không: bỏ qua nếu lần quét ĐỦ gần nhất còn mới ([windowMs]) và đã có bài trong cache (mở/đóng app liên tục không quét lại cả bộ nhớ hàng chục giây). Quét tay ("Quét lại"), cắm USB vẫn luôn quét. */
    public static boolean localRescanDue(long lastCompleteMs, long nowMs, int cachedTracks, long windowMs) {
        if (cachedTracks <= 0 || lastCompleteMs <= 0 || nowMs < lastCompleteMs) return true;   // chưa có cache/chưa từng quét xong/đồng hồ lùi: quét
        return nowMs - lastCompleteMs >= windowMs;
    }

    /** Chính sách CŨ (có lỗi), chỉ giữ để test tái hiện: bỏ qua quét nếu thư viện đã có bài. */
    public static boolean legacyShouldScan(boolean tracksAlreadyLoaded) { return !tracksAlreadyLoaded; }
}
