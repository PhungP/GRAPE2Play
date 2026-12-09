package com.grape.play;

/** Chính sách tin cậy kết quả quét (thuần Java, có test). */
public final class ScanPolicy {
    private ScanPolicy() {}

    /**
     * Có cần ghi lại file cache sau lần quét cục bộ không? Không cần khi: kết quả y hệt cache cũ (không file mới/đổi/xoá, cùng số bài),
     * file cache đang tồn tại, và lần quét hoàn tất. Thiếu file cache (xoá tay, lần đầu) → luôn ghi. (B-3.1.6: bỏ ghi lại hàng MB mỗi lần quét không đổi.)
     */
    public static boolean shouldWriteCache(boolean persist, boolean cacheFileExists, int newFiles, int modifiedFiles, int deletedFiles, int oldCount, int newCount, boolean readFailures) {
        if (!persist) return false;
        if (!cacheFileExists) return true;
        return newFiles != 0 || modifiedFiles != 0 || deletedFiles != 0 || oldCount != newCount || readFailures;
    }

    /**
     * Kết quả RỖNG của nguồn từ xa có đáng tin không? KHÔNG, với mọi loại nguồn: thư mục chia sẻ có thể trả rỗng khi ổ đĩa bị tháo/chưa mount,
     * DLNA đang lập chỉ mục, đám mây hết quyền… Liệt kê thành công không chứng minh nguồn thật sự rỗng. Cache cũ được giữ nguyên.
     */
    public static boolean remoteEmptyVerified(String type) { return false; }

    /**
     * Đánh giá độ tin cậy của MỘT ổ lưu trữ cục bộ sau khi quét.
     *  - không đọc được → không tin, giữ toàn bộ bài cũ.
     *  - có lỗi/thư mục con không đọc được → không tin, chỉ xoá bài được kiểm tra độc lập là đã xoá (từng file).
     *  - quét sạch nhưng KHÔNG thấy bài nào trong khi trước đó có bài → chỉ tin khi có bằng chứng ổ đang hoạt động thật:
     *    đã gắn (và có quyền) và thư mục gốc có nội dung khác (ổ chưa sẵn sàng thường liệt kê rỗng hoàn toàn).
     *  - còn lại → tin: bài cũ không còn trong kết quả bị xoá.
     */
    public static ScanMerge.RootState judgeRoot(String rootPath, boolean readable, int enumErrors, boolean mounted, boolean hasOtherContent, int found, int oldCount) {
        String prefix = rootPath.endsWith("/") ? rootPath : rootPath + "/";
        if (!readable) return new ScanMerge.RootState(prefix, false, false);
        if (enumErrors > 0) return new ScanMerge.RootState(prefix, false, true);
        if (found == 0 && oldCount > 0 && !(mounted && hasOtherContent)) return new ScanMerge.RootState(prefix, false, false);
        return new ScanMerge.RootState(prefix, true, false);
    }

    /**
     * Nguồn từ xa (SMB/WebDAV): có ghi cache không? Ngoài kết quả COMPLETE/PARTIAL ([recPersist]) còn ghi khi người dùng DỪNG quét mà đã thấy bài mới:
     * đối chiếu CANCELLED luôn giữ cả bản cũ (không bao giờ bớt), nên ghi phần đã thấy là an toàn và tránh mất công quét lần đầu dài.
     */
    public static boolean persistRemote(ScanResult.Outcome outcome, boolean recPersist, int freshCount) {
        return recPersist || (outcome == ScanResult.Outcome.CANCELLED && freshCount > 0);
    }

    /** Có nên ghi điểm lưu (checkpoint) giữa lúc quét không: đủ thay đổi và đủ thời gian kể từ lần ghi trước (tránh ghi cả file JSON liên tục). */
    public static boolean checkpointDue(long nowMs, long lastMs, int changesSince, int minChanges, long minIntervalMs) {
        return changesSince >= minChanges && nowMs - lastMs >= minIntervalMs;
    }
}
