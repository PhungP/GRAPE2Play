package com.grape.play;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Tập bài đang chọn trong hộp "Thêm bài vào playlist" (thuần Java, có test). Khoá = đường dẫn bài.
 * Giữ nguyên khi đổi từ khoá tìm; "chọn hết kết quả" chọn MỌI bài khớp (không cắt ở số bài đang hiện); bài đã có trong playlist không bao giờ được chọn.
 */
public final class PickerSel {
    private final LinkedHashSet<String> picked = new LinkedHashSet<>();
    private final Set<String> already;

    public PickerSel(Set<String> already) { this.already = already; }

    public boolean toggle(String path) {
        if (already.contains(path)) return false;
        if (!picked.remove(path)) picked.add(path);
        return picked.contains(path);
    }
    /** Chọn tất cả [paths] (trừ bài đã có trong playlist); trả về số bài MỚI được chọn. */
    public int addAll(Collection<String> paths) {
        int n = 0; for (String p : paths) if (!already.contains(p) && picked.add(p)) n++;
        return n;
    }
    /** Bỏ chọn tất cả [paths] (vd. bỏ chọn riêng kết quả đang tìm); trả về số bài đã bỏ. */
    public int removeAll(Collection<String> paths) {
        int n = 0; for (String p : paths) if (picked.remove(p)) n++;
        return n;
    }
    public boolean remove(String path) { return picked.remove(path); }
    public void clear() { picked.clear(); }
    public boolean contains(String path) { return picked.contains(path); }
    public boolean isAlready(String path) { return already.contains(path); }
    public int size() { return picked.size(); }
    /** Thứ tự chọn (ổn định). */
    public java.util.List<String> list() { return new java.util.ArrayList<>(picked); }
    /** Số bài đã chọn nhưng KHÔNG nằm trong [visible] (đang bị từ khoá hiện tại che đi). */
    public int hiddenCount(Set<String> visible) { int n = 0; for (String p : picked) if (!visible.contains(p)) n++; return n; }
    /** Số bài chọn được trong [paths] mà chưa chọn (không tính bài đã có trong playlist). */
    public int selectable(Collection<String> paths) { int n = 0; for (String p : paths) if (!already.contains(p) && !picked.contains(p)) n++; return n; }
}
