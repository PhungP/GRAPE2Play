package com.grape.play;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Danh sách thông minh (theo cách tổ chức của Kutit): tính tại chỗ từ thư viện và lịch sử nghe, không lưu gì.
 * Trả về CHỈ SỐ của các bài trong mảng đầu vào (thuần Java, có test).
 */
public final class SmartLists {
    private SmartLists() {}

    public static final String ADDED = "added", TOP = "top", UNPLAYED = "unplayed", HIRES = "hires", DSD = "dsd", RANDOM = "random";
    public static final int ADDED_MAX = 100, TOP_MAX = 100, RANDOM_COUNT = 50;

    /** Thuộc tính của một bài cần cho việc lọc/sắp xếp. [plays] = số lần đã bắt đầu phát (0 = chưa nghe bao giờ). */
    public static final class T {
        public final String artist, album, path, ext; public final int no, bits, sr, plays; public final long mtime;
        public T(String artist, String album, int no, String path, String ext, int bits, int sr, long mtime, int plays) {
            this.artist = artist == null ? "" : artist; this.album = album == null ? "" : album; this.no = no; this.path = path == null ? "" : path;
            this.ext = ext == null ? "" : ext; this.bits = bits; this.sr = sr; this.mtime = mtime; this.plays = plays;
        }
    }

    private static String lc(String s) { return s.toLowerCase(Locale.ROOT); }

    /** Nghệ sĩ → album → số bài → đường dẫn (không phân biệt hoa thường). */
    private static Comparator<Integer> byArtist(final T[] a) {
        return (x, y) -> {
            T p = a[x], q = a[y]; int c = lc(p.artist).compareTo(lc(q.artist)); if (c != 0) return c;
            c = lc(p.album).compareTo(lc(q.album)); if (c != 0) return c;
            c = Integer.compare(p.no <= 0 ? Integer.MAX_VALUE : p.no, q.no <= 0 ? Integer.MAX_VALUE : q.no); if (c != 0) return c;
            return lc(p.path).compareTo(lc(q.path));
        };
    }

    private static int[] sortedBy(T[] a, List<Integer> idx, Comparator<Integer> cmp, int limit) {
        Collections.sort(idx, cmp);
        int n = limit > 0 ? Math.min(limit, idx.size()) : idx.size();
        int[] out = new int[n]; for (int i = 0; i < n; i++) out[i] = idx.get(i); return out;
    }

    /** Số bài chưa biết ngày thêm (không xếp được vào "Mới thêm"): để báo cho người dùng thay vì loại âm thầm. */
    public static int undated(T[] a) { int n = 0; for (T t : a) if (t.mtime <= 0) n++; return n; }

    /** 100 bài mới nhất theo ngày thêm ([T.mtime] = ngày hiệu lực, xem [AddedDate]). Bài chưa biết ngày (0) không xếp được; số này được báo qua [undated]. */
    public static int[] added(final T[] a) {
        List<Integer> idx = new ArrayList<>(); for (int i = 0; i < a.length; i++) if (a[i].mtime > 0) idx.add(i);
        return sortedBy(a, idx, (x, y) -> { int c = Long.compare(a[y].mtime, a[x].mtime); return c != 0 ? c : lc(a[x].path).compareTo(lc(a[y].path)); }, ADDED_MAX);
    }
    /** 100 bài nghe nhiều nhất (cần ≥ 1 lần nghe), nhiều lần nghe trước. */
    public static int[] top(final T[] a) {
        List<Integer> idx = new ArrayList<>(); for (int i = 0; i < a.length; i++) if (a[i].plays >= 1) idx.add(i);
        return sortedBy(a, idx, (x, y) -> { int c = Integer.compare(a[y].plays, a[x].plays); return c != 0 ? c : lc(a[x].path).compareTo(lc(a[y].path)); }, TOP_MAX);
    }
    /** Mọi bài chưa nghe lần nào, sắp theo nghệ sĩ/album/số bài. */
    public static int[] unplayed(T[] a) {
        List<Integer> idx = new ArrayList<>(); for (int i = 0; i < a.length; i++) if (a[i].plays <= 0) idx.add(i);
        return sortedBy(a, idx, byArtist(a), 0);
    }
    public static int[] hires(T[] a) {
        List<Integer> idx = new ArrayList<>(); for (int i = 0; i < a.length; i++) if (PlaylistFilter.isHiRes(a[i].bits, a[i].sr, a[i].ext)) idx.add(i);
        return sortedBy(a, idx, byArtist(a), 0);
    }
    public static int[] dsd(T[] a) {
        List<Integer> idx = new ArrayList<>(); for (int i = 0; i < a.length; i++) if (PlaylistFilter.isDsd(a[i].ext)) idx.add(i);
        return sortedBy(a, idx, byArtist(a), 0);
    }
    /** 50 bài ngẫu nhiên (không trùng); cùng [seed] cho cùng kết quả (mỗi lần mở dùng seed mới). */
    public static int[] random(T[] a, long seed) {
        int[] all = new int[a.length]; for (int i = 0; i < all.length; i++) all[i] = i;
        Random r = new Random(seed);
        for (int i = all.length - 1; i > 0; i--) { int j = r.nextInt(i + 1); int t = all[i]; all[i] = all[j]; all[j] = t; }
        return Arrays.copyOf(all, Math.min(RANDOM_COUNT, all.length));
    }

    /**
     * Số bài của danh sách = đúng [compute]().length nhưng không sắp xếp, không cấp phát (chỉ để hiện số trên thẻ). Có test đối chiếu.
     */
    public static int count(String id, T[] a) {
        int n = 0;
        switch (id) {
            case ADDED: for (T t : a) if (t.mtime > 0) n++; return Math.min(n, ADDED_MAX);
            case TOP: for (T t : a) if (t.plays >= 1) n++; return Math.min(n, TOP_MAX);
            case UNPLAYED: for (T t : a) if (t.plays <= 0) n++; return n;
            case HIRES: for (T t : a) if (PlaylistFilter.isHiRes(t.bits, t.sr, t.ext)) n++; return n;
            case DSD: for (T t : a) if (PlaylistFilter.isDsd(t.ext)) n++; return n;
            case RANDOM: return Math.min(RANDOM_COUNT, a.length);
            default: throw new IllegalArgumentException("unknown smart list: " + id);
        }
    }

    public static int[] compute(String id, T[] a, long seed) {
        switch (id) {
            case ADDED: return added(a); case TOP: return top(a); case UNPLAYED: return unplayed(a);
            case HIRES: return hires(a); case DSD: return dsd(a); case RANDOM: return random(a, seed);
            default: throw new IllegalArgumentException("unknown smart list: " + id);
        }
    }
}
