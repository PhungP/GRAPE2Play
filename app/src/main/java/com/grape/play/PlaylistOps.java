package com.grape.play;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Chỉnh sửa danh sách đường dẫn của playlist (thuần Java, có test). Mọi hàm trả danh sách MỚI, không sửa đối số. */
public final class PlaylistOps {
    private PlaylistOps() {}
    public static final int MAX_NAME = 60;

    public static String cleanName(String n) { String t = n == null ? "" : n.trim(); if (t.isEmpty()) t = "Playlist"; return t.length() > MAX_NAME ? t.substring(0, MAX_NAME) : t; }

    /** Thêm vào cuối, bỏ các bài đã có (và trùng trong [add]). */
    public static List<String> addDistinct(List<String> cur, List<String> add) {
        List<String> out = new ArrayList<>(cur); Set<String> have = new HashSet<>(cur);
        for (String p : add) if (have.add(p)) out.add(p);
        return out;
    }
    public static List<String> removeAt(List<String> cur, int i) { List<String> out = new ArrayList<>(cur); if (i >= 0 && i < out.size()) out.remove(i); return out; }
    public static List<String> move(List<String> cur, int from, int to) {
        List<String> out = new ArrayList<>(cur);
        if (from < 0 || from >= out.size() || to < 0 || to >= out.size() || from == to) return out;
        out.add(to, out.remove(from)); return out;
    }
    /** Đổi đường dẫn khi file bị di chuyển; giữ thứ tự, bỏ trùng phát sinh. */
    public static List<String> remap(List<String> cur, Map<String, String> m) {
        List<String> out = new ArrayList<>(cur.size()); Set<String> seen = new HashSet<>();
        for (String p : cur) { String q = m.containsKey(p) ? m.get(p) : p; if (seen.add(q)) out.add(q); }
        return out;
    }

    /** Tên đã được dùng bởi một playlist khác (so sánh không phân biệt hoa thường, bỏ khoảng trắng đầu/cuối). [except] = tên đang đổi (bỏ qua chính nó), có thể null. */
    public static boolean nameTaken(java.util.List<String> existing, String candidate, String except) {
        String c = candidate == null ? "" : candidate.trim().toLowerCase(java.util.Locale.ROOT);
        String e = except == null ? null : except.trim().toLowerCase(java.util.Locale.ROOT);
        for (String n : existing) { if (n == null) continue; String x = n.trim().toLowerCase(java.util.Locale.ROOT); if (x.equals(c) && !(e != null && x.equals(e))) return true; }
        return false;
    }

    /** Tên cho bản sao: "X (bản sao)", "X (bản sao 2)"… chưa trùng tên nào, tối đa [MAX_NAME] ký tự. */
    public static String copyName(java.util.List<String> existing, String base) {
        String b = cleanName(base);
        for (int i = 1; ; i++) {
            String suffix = i == 1 ? " (bản sao)" : " (bản sao " + i + ")";
            String stem = b.length() + suffix.length() > MAX_NAME ? b.substring(0, MAX_NAME - suffix.length()) : b;
            String c = stem + suffix;
            if (!nameTaken(existing, c, null)) return c;
        }
    }
}
