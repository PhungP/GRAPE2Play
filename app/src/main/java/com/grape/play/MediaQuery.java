package com.grape.play;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Dựng câu tìm ảnh bìa / lời bài hát từ tên bài, nghệ sĩ, album và TÊN FILE; mỗi câu có cả bản có dấu và bản không dấu
 * (nhiều nguồn quốc tế khớp tên Việt tốt hơn khi bỏ dấu, nguồn khác lại cần đúng dấu). Thuần Java, có test.
 */
final class MediaQuery {
    private MediaQuery() {}

    private static final Pattern EXT = Pattern.compile("(?i)\\.(flac|mp3|m4a|aac|wav|ogg|opus|wma|dsf|dff|ape|alac|aif|aiff)$");
    private static final Pattern TRACKNO = Pattern.compile("^\\s*(?:\\d{1,3}\\s*[-._)]\\s*|\\d{1,3}\\s+)");
    private static final Pattern NOISE = Pattern.compile("(?i)[(\\[][^)\\]]*(official|mv|m/v|lyric|lyrics|flac|320|hd|live|remaster|audio|karaoke|hi-?res|24bit|24-bit|cd|rip)[^)\\]]*[)\\]]");
    private static final Pattern WS = Pattern.compile("\\s+");

    static boolean unknown(String s) {
        if (s == null) return true;
        String t = s.trim();
        return t.isEmpty() || t.startsWith("Không rõ") || t.equalsIgnoreCase("unknown") || t.equalsIgnoreCase("<unknown>") || t.equalsIgnoreCase("various artists");
    }

    /** Tên file/tiêu đề → tên bài sạch: bỏ đuôi, số thứ tự đầu, ghi chú kiểu (Official), _ thành khoảng trắng. */
    static String cleanName(String raw) {
        if (raw == null) return "";
        String s = EXT.matcher(raw.trim()).replaceFirst("");
        s = s.replace('_', ' ');
        s = NOISE.matcher(s).replaceAll(" ");
        s = TRACKNO.matcher(s).replaceFirst("");
        return WS.matcher(s).replaceAll(" ").trim();
    }

    /** Tên file dạng "Ca sĩ - Bài hát" → {ca sĩ, bài hát}; không có dấu " - " thì ca sĩ rỗng. */
    static String[] splitArtistTitle(String cleaned) {
        int i = cleaned.indexOf(" - ");
        if (i > 0 && i < cleaned.length() - 3) return new String[] { cleaned.substring(0, i).trim(), cleaned.substring(i + 3).trim() };
        return new String[] { "", cleaned };
    }

    private static void add(LinkedHashSet<String> out, String q, int max) {
        String t = WS.matcher(q == null ? "" : q).replaceAll(" ").trim();
        if (t.length() < 2) return;
        if (out.size() < max) out.add(t);
    }

    /** Các câu tìm, ưu tiên: "nghệ sĩ + album", "album", "nghệ sĩ + bài", "bài" (từ tag rồi từ tên file); mỗi câu thêm bản không dấu. Tối đa [max] câu, không trùng. */
    static List<String> queries(String title, String artist, String album, String fileName, boolean albumFirst, int max) {
        String art = unknown(artist) ? "" : artist.trim();
        String alb = unknown(album) ? "" : album.trim();
        String ttl = cleanName(title);
        String fnClean = cleanName(fileName);
        String[] fn = splitArtistTitle(fnClean);
        LinkedHashSet<String> base = new LinkedHashSet<>();
        int cap = max * 4;
        if (albumFirst) {
            if (!alb.isEmpty()) { add(base, art + " " + alb, cap); add(base, alb, cap); }
            if (!ttl.isEmpty()) { add(base, art + " " + ttl, cap); add(base, ttl, cap); }
        } else {
            if (!ttl.isEmpty()) { add(base, art + " " + ttl, cap); add(base, ttl, cap); }
            if (!alb.isEmpty()) { add(base, art + " " + alb, cap); add(base, alb, cap); }
        }
        if (!fn[1].isEmpty() && !TextFold.fold(fn[1]).equals(TextFold.fold(ttl))) {
            add(base, (fn[0].isEmpty() ? art : fn[0]) + " " + fn[1], cap);
            add(base, fn[1], cap);
        }
        // Xen kẽ: câu có dấu rồi bản không dấu của chính nó, để mọi nguồn đều có cơ hội với cả hai dạng
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String q : base) {
            if (out.size() >= max) break;
            out.add(q);
            String f = TextFold.fold(q);
            if (!f.equals(q.toLowerCase()) && out.size() < max) out.add(f);
        }
        List<String> r = new ArrayList<>(out);
        return r.size() > max ? new ArrayList<>(r.subList(0, max)) : r;
    }

    /**
     * Độ khớp 0..100 giữa thứ cần tìm và một kết quả của nguồn (so không dấu/không hoa thường).
     * Album chiếm nhiều nhất khi biết album; nếu không thì dựa vào bài và nghệ sĩ.
     */
    static int score(String wantTitle, String wantArtist, String wantAlbum, String gotTitle, String gotArtist, String gotAlbum) {
        boolean hasAlb = !unknown(wantAlbum), hasArt = !unknown(wantArtist);
        double a = hasAlb ? Math.max(TextFold.coverage(wantAlbum, gotAlbum), TextFold.coverage(wantAlbum, gotTitle)) : 0;
        double t = TextFold.coverage(cleanName(wantTitle), gotTitle);
        double r = hasArt ? Math.max(TextFold.coverage(wantArtist, gotArtist), TextFold.coverage(wantArtist, gotTitle)) : 0;
        double s;
        if (hasAlb) s = 0.55 * a + 0.15 * t + (hasArt ? 0.30 * r : 0.30 * a);
        else s = 0.55 * t + (hasArt ? 0.45 * r : 0.45 * t);
        return (int) Math.round(Math.max(0, Math.min(1, s)) * 100);
    }
}
