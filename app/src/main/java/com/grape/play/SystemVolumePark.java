package com.grape.play;

/** P2.10 (p30): mức âm lượng hệ thống để "đỗ" trong phiên USB độc quyền. Đỗ đúng mức cũ (không cần trả lại khi rút DAC); chỉ khi mức cũ là 0 hoặc tối đa (không bấm được một chiều) mới đỗ ở mức khác. */
public final class SystemVolumePark {
    private SystemVolumePark() {}

    /** Mức đỗ cho âm lượng cũ [orig] trong thang 0..[max]. */
    public static int park(int orig, int max) {
        if (max < 2) return orig;
        return Math.max(1, Math.min(max - 1, orig));
    }

    /** true nếu mức đỗ khác mức cũ, tức phải trả lại khi đóng phiên. */
    public static boolean needsRestore(int orig, int max) { return park(orig, max) != orig; }
}
