package com.grape.play;

import java.util.Locale;

/** Quy tắc loại trừ thư mục/file khi quét NAS và giới hạn cấu hình (thuần Java, có test). */
public final class ScanFilter {
    private ScanFilter() {}
    public static final int DEFAULT_DEPTH = 12, MIN_DEPTH = 1, MAX_DEPTH = 24, DEFAULT_PARALLEL = 1, MAX_PARALLEL = 4;

    /** Thư mục hệ thống/rác/chỉ mục của NAS và Windows: không chứa nhạc của người dùng và thường từ chối quyền (gây lỗi thừa). Tên ẩn (.) và @… (Synology/QNAP) cũng bỏ. */
    public static boolean excludedName(String name) {
        if (name == null || name.isEmpty()) return true;
        if (name.startsWith(".") || name.startsWith("@") || name.startsWith("#")) return true;
        String n = name.toLowerCase(Locale.ROOT);
        return n.equals("$recycle.bin") || n.equals("system volume information") || n.equals("lost+found") || n.equals("recycler") || n.equals("recycled")
            || n.equals("found.000") || n.equals("$extend") || n.equals("config.msi") || n.equals("windows.old");
    }
    public static int clampDepth(int d) { return Math.max(MIN_DEPTH, Math.min(MAX_DEPTH, d)); }
    public static int clampParallel(int p) { return Math.max(1, Math.min(MAX_PARALLEL, p)); }
    /** Độ sâu của thư mục = số dấu '/' trong đường dẫn tương đối của nó (gốc = 0). */
    public static int depthOf(String rel) { int n = 0; for (int i = 0; i < rel.length(); i++) if (rel.charAt(i) == '/') n++; return rel.isEmpty() ? 0 : n + 1; }
}
