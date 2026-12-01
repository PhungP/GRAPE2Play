package com.grape.play;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lọc playlist theo thể loại / ca sĩ / DSD / Hi-res (thuần Java, có test). Một bài "khớp" khi thoả MỌI điều kiện đang bật;
 * một playlist "khớp" khi chứa ít nhất một bài khớp (bộ lọc rỗng = khớp tất cả, kể cả playlist rỗng).
 * Hi-res theo định nghĩa chung của app: trên 16-bit hoặc trên 48 kHz (DSD, với tần số rất cao, cũng được tính là Hi-res).
 */
public final class PlaylistFilter {
    private PlaylistFilter() {}

    public static final class Q {
        public final String genre; public final String artist; public final boolean dsd; public final boolean hires;
        public Q(String genre, String artist, boolean dsd, boolean hires) {
            this.genre = genre == null ? "" : genre.trim(); this.artist = artist == null ? "" : artist.trim(); this.dsd = dsd; this.hires = hires;
        }
        public static final Q NONE = new Q("", "", false, false);
        public boolean isEmpty() { return genre.isEmpty() && artist.isEmpty() && !dsd && !hires; }
    }

    public static boolean isDsd(String ext) { return "dsf".equals(ext) || "dff".equals(ext); }
    public static boolean isHiRes(int bits, int sampleRate, String ext) { return bits > 16 || sampleRate > 48000 || isDsd(ext); }

    private static boolean same(String a, String b) { return a != null && a.trim().toLowerCase(Locale.ROOT).equals(b.toLowerCase(Locale.ROOT)); }

    public static boolean trackMatches(Q q, String genre, String artist, String ext, int bits, int sampleRate) {
        if (q == null || q.isEmpty()) return true;
        if (!q.genre.isEmpty() && !same(genre, q.genre)) return false;
        if (!q.artist.isEmpty() && !same(artist, q.artist)) return false;
        if (q.dsd && !isDsd(ext)) return false;
        if (q.hires && !isHiRes(bits, sampleRate, ext)) return false;
        return true;
    }

    /** Số bài khớp trong danh sách [matches] (mỗi phần tử = bài đó có khớp không); -1 nếu bộ lọc rỗng (không cần đếm). */
    public static int countMatches(Q q, boolean[] matches) {
        if (q == null || q.isEmpty()) return -1;
        int n = 0; for (boolean m : matches) if (m) n++;
        return n;
    }

    /** Playlist khớp: bộ lọc rỗng → luôn khớp; ngược lại cần ≥ 1 bài khớp. */
    public static boolean playlistMatches(Q q, boolean[] matches) {
        if (q == null || q.isEmpty()) return true;
        for (boolean m : matches) if (m) return true;
        return false;
    }

    /** Danh sách giá trị khác nhau (không phân biệt hoa thường, bỏ rỗng), giữ cách viết gặp đầu tiên, sắp theo bảng chữ cái. */
    public static List<String> distinctSorted(List<String> values) {
        java.util.TreeMap<String, String> m = new java.util.TreeMap<>();
        for (String v : values) { if (v == null) continue; String t = v.trim(); if (t.isEmpty()) continue; m.putIfAbsent(t.toLowerCase(Locale.ROOT), t); }
        return new ArrayList<>(m.values());
    }
}
