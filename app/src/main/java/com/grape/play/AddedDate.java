package com.grape.play;

import java.util.Collection;
import java.util.Map;

/**
 * Ngày "thêm vào thư viện" của một bài. Ưu tiên lần đầu app thấy bài (firstSeen, lưu riêng, áp dụng cho cả nguồn từ xa),
 * nếu không có (bài đã có trước khi tính năng này ra đời) thì dùng ngày sửa file của nguồn nội bộ; 0 = không biết.
 * Bài có sẵn lúc nâng cấp được ghi firstSeen = 0 (không bịa ngày); chỉ bài xuất hiện SAU đó mới có ngày thật.
 */
public final class AddedDate {
    private AddedDate() {}

    public static long effective(long firstSeen, long mtime) { return firstSeen > 0 ? firstSeen : Math.max(0, mtime); }

    /**
     * Cập nhật bảng [known] với các đường dẫn [paths] vừa quan sát. [firstRun] (chưa có bảng) → mọi bài hiện có coi là có sẵn (0).
     * Ngược lại bài mới nhận [now]. Trả về số mục thay đổi. Mục cũ không bị xoá khi bài tạm vắng (giữ ngày nếu nguồn quay lại).
     */
    public static int observe(Map<String, Long> known, Collection<String> paths, long now, boolean firstRun) {
        int n = 0;
        for (String p : paths) if (!known.containsKey(p)) { known.put(p, firstRun ? 0L : now); n++; }
        return n;
    }
}
