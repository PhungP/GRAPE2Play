package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

import java.util.Arrays;

/** Trang Danh sách phát: lọc theo thể loại, ca sĩ, DSD, Hi-res. */
final class PlaylistFilterTests {
    private PlaylistFilterTests() {}

    static void run() {
        PlaylistFilter.Q none = PlaylistFilter.Q.NONE;
        check(none.isEmpty() && PlaylistFilter.trackMatches(none, "", "", "", 0, 0) && PlaylistFilter.trackMatches(null, "x", "y", "flac", 16, 44100), "PF1. bộ lọc rỗng khớp mọi bài");
        check(PlaylistFilter.playlistMatches(none, new boolean[0]) && PlaylistFilter.playlistMatches(null, new boolean[]{false}), "PF2. bộ lọc rỗng: mọi playlist hiện, kể cả playlist rỗng");
        PlaylistFilter.Q jazz = new PlaylistFilter.Q(" jazz ", "", false, false);
        check(PlaylistFilter.trackMatches(jazz, "Jazz", "A", "flac", 16, 44100) && PlaylistFilter.trackMatches(jazz, "JAZZ", "A", "mp3", 0, 0) && !PlaylistFilter.trackMatches(jazz, "Jazz Fusion", "A", "flac", 16, 44100) && !PlaylistFilter.trackMatches(jazz, "", "A", "flac", 16, 44100),
            "PF3. thể loại: khớp chính xác, không phân biệt hoa thường/khoảng trắng; 'Jazz Fusion' và rỗng KHÔNG khớp 'Jazz'");
        PlaylistFilter.Q art = new PlaylistFilter.Q("", "Ngọc Lan", false, false);
        check(PlaylistFilter.trackMatches(art, "x", "ngọc lan", "flac", 16, 44100) && !PlaylistFilter.trackMatches(art, "x", "Ngọc Lan & Đón Hồ", "flac", 16, 44100), "PF4. ca sĩ: khớp chính xác tên (không khớp một phần)");
        check(PlaylistFilter.isDsd("dsf") && PlaylistFilter.isDsd("dff") && !PlaylistFilter.isDsd("flac") && !PlaylistFilter.isDsd(""), "PF5. nhận diện DSD theo đuôi dsf/dff");
        check(!PlaylistFilter.isHiRes(16, 44100, "flac") && !PlaylistFilter.isHiRes(16, 48000, "flac") && !PlaylistFilter.isHiRes(20, 48000, "flac") && PlaylistFilter.isHiRes(24, 44100, "flac") && PlaylistFilter.isHiRes(16, 96000, "wav") && PlaylistFilter.isHiRes(1, 2822400, "dsf") && PlaylistFilter.isHiRes(0, 0, "dff") && !PlaylistFilter.isHiRes(0, 0, "mp3"),
            "PF6. Hi-res: ≥24 bit hoặc >48 kHz hoặc DSD; CD 16/44,1, 16/48 và 20-bit/48 KHÔNG phải; thiếu thông tin (0/0) không phải");
        PlaylistFilter.Q dsd = new PlaylistFilter.Q("", "", true, false), hr = new PlaylistFilter.Q("", "", false, true);
        check(PlaylistFilter.trackMatches(dsd, "", "", "dsf", 1, 2822400) && !PlaylistFilter.trackMatches(dsd, "", "", "flac", 24, 96000) && PlaylistFilter.trackMatches(hr, "", "", "flac", 24, 96000) && PlaylistFilter.trackMatches(hr, "", "", "dsf", 1, 2822400),
            "PF7. bật DSD chỉ nhận DSD; bật Hi-res nhận FLAC 24/96 và DSD");
        PlaylistFilter.Q combo = new PlaylistFilter.Q("Jazz", "", false, true);
        check(PlaylistFilter.trackMatches(combo, "Jazz", "A", "flac", 24, 96000) && !PlaylistFilter.trackMatches(combo, "Jazz", "A", "flac", 16, 44100) && !PlaylistFilter.trackMatches(combo, "Pop", "A", "flac", 24, 96000), "PF8. nhiều điều kiện: phải thoả TẤT CẢ (Jazz VÀ Hi-res)");
        boolean[] some = {false, true, false}, none3 = {false, false, false};
        check(PlaylistFilter.playlistMatches(jazz, some) && !PlaylistFilter.playlistMatches(jazz, none3) && !PlaylistFilter.playlistMatches(jazz, new boolean[0]), "PF9. playlist khớp khi có ≥ 1 bài khớp; playlist rỗng không khớp khi có bộ lọc");
        check(PlaylistFilter.countMatches(jazz, some) == 1 && PlaylistFilter.countMatches(jazz, none3) == 0 && PlaylistFilter.countMatches(none, some) == -1, "PF10. đếm số bài khớp; bộ lọc rỗng trả -1 (không cần đếm)");
        check(PlaylistFilter.distinctSorted(Arrays.asList("Jazz", "jazz ", "", null, "Blues", "  ", "Pop")).equals(Arrays.asList("Blues", "Jazz", "Pop")), "PF11. danh sách chọn: bỏ rỗng/trùng (không phân biệt hoa thường), sắp A-Z");
    }
}
