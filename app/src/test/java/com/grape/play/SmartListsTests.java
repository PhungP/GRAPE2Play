package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

import java.util.Arrays;

/** Danh sách thông minh: Mới thêm, Nghe nhiều, Chưa nghe bao giờ, Hi-res, DSD, Ngẫu nhiên; và kiểm tên playlist trùng. */
final class SmartListsTests {
    private SmartListsTests() {}
    private static SmartLists.T t(String artist, String album, int no, String path, String ext, int bits, int sr, long mtime, int plays) {
        return new SmartLists.T(artist, album, no, path, ext, bits, sr, mtime, plays);
    }

    static void run() {
        SmartLists.T[] a = {
            t("B", "x", 1, "/a", "flac", 16, 44100, 100, 0),        // 0
            t("A", "y", 2, "/b", "flac", 24, 96000, 300, 5),        // 1 hi-res, nghe 5
            t("A", "y", 1, "/c", "dsf", 1, 2822400, 200, 2),        // 2 DSD (hi-res)
            t("C", "z", 1, "/d", "mp3", 0, 0, 0, 0),                // 3 nguồn từ xa: không có ngày, chưa nghe
            t("A", "w", 1, "/e", "wav", 16, 48000, 400, 9),         // 4 nghe nhiều nhất
        };
        check(Arrays.equals(SmartLists.added(a), new int[]{4, 1, 2, 0}), "SL1. Mới thêm: theo ngày sửa giảm dần, bỏ bài không có ngày (nguồn từ xa)");
        check(Arrays.equals(SmartLists.top(a), new int[]{4, 1, 2}), "SL2. Nghe nhiều: theo số lần nghe giảm dần, chỉ bài đã nghe ≥ 1 lần");
        check(Arrays.equals(SmartLists.unplayed(a), new int[]{0, 3}), "SL3. Chưa nghe bao giờ: chỉ bài 0 lần, sắp theo nghệ sĩ (B trước C)");
        check(Arrays.equals(SmartLists.hires(a), new int[]{2, 1}), "SL4. Hi-res: ≥24 bit, >48 kHz hoặc DSD; sắp nghệ sĩ → album → số bài (A/y#1 trước A/y#2); 16/48 và 16/44,1 không có");
        check(Arrays.equals(SmartLists.dsd(a), new int[]{2}), "SL5. DSD: chỉ dsf/dff");
        int[] r1 = SmartLists.random(a, 7), r2 = SmartLists.random(a, 7);
        check(Arrays.equals(r1, r2) && r1.length == a.length && Arrays.stream(r1).distinct().count() == r1.length, "SL6. Ngẫu nhiên: cùng seed cùng kết quả, không trùng bài, tối đa 50 (ở đây đủ 5)");
        SmartLists.T[] big = new SmartLists.T[300]; for (int i = 0; i < big.length; i++) big[i] = t("A", "b", i, "/p" + i, "flac", 16, 44100, 1000 + i, i % 3);
        check(SmartLists.random(big, 1).length == 50 && SmartLists.added(big).length == 100 && SmartLists.top(big).length == 100, "SL7. giới hạn: Ngẫu nhiên 50, Mới thêm 100, Nghe nhiều 100");
        check(SmartLists.added(new SmartLists.T[0]).length == 0 && SmartLists.random(new SmartLists.T[0], 1).length == 0 && SmartLists.unplayed(new SmartLists.T[0]).length == 0, "SL8. thư viện rỗng: mọi danh sách rỗng, không lỗi");
        check(Arrays.equals(SmartLists.compute("dsd", a, 0), new int[]{2}) && Arrays.equals(SmartLists.compute("top", a, 0), new int[]{4, 1, 2}), "SL9. compute theo mã danh sách");
        boolean bad = false; try { SmartLists.compute("nope", a, 0); } catch (IllegalArgumentException e) { bad = true; }
        check(bad, "SL10. mã danh sách lạ → lỗi rõ ràng");
        boolean same = true; for (SmartLists.T[] arr : new SmartLists.T[][]{a, big, new SmartLists.T[0]})
            for (String id : new String[]{"added", "top", "unplayed", "hires", "dsd", "random"}) same &= SmartLists.count(id, arr) == SmartLists.compute(id, arr, 3).length;
        check(same, "SL12. count() = compute().length cho mọi danh sách (số trên thẻ không cần sắp xếp)");
        check(PlaylistOps.nameTaken(Arrays.asList("Jazz", " Nhạc Trịnh "), "jazz", null) && PlaylistOps.nameTaken(Arrays.asList("Jazz"), "  JAZZ  ", null) && !PlaylistOps.nameTaken(Arrays.asList("Jazz"), "Pop", null) && !PlaylistOps.nameTaken(Arrays.asList("Jazz"), "jazz", "Jazz") && !PlaylistOps.nameTaken(Arrays.<String>asList(), "x", null),
            "SL11. tên playlist trùng (không phân biệt hoa thường/khoảng trắng); đổi tên chính nó thì không coi là trùng");
    }
}
