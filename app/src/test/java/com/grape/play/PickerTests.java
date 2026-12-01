package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Hộp chọn bài (PickerSel), tính lượt nghe (PlayCount), ngày thêm (AddedDate), quy mô 100 / 1.000 / 10.000+ bài. */
final class PickerTests {
    private PickerTests() {}

    private static List<String> paths(int n) { List<String> l = new ArrayList<>(); for (int i = 0; i < n; i++) l.add("/m/" + i + ".flac"); return l; }

    static void run() {
        // --- PickerSel
        Set<String> already = new HashSet<>(paths(3));
        PickerSel s = new PickerSel(already);
        check(!s.toggle("/m/0.flac") && s.size() == 0, "PK1. bài đã có trong playlist không chọn được");
        check(s.toggle("/m/9.flac") && s.size() == 1 && !s.toggle("/m/9.flac") && s.size() == 0, "PK2. bấm lần nữa thì bỏ chọn");
        check(s.addAll(paths(10)) == 7 && s.size() == 7 && s.addAll(paths(10)) == 0, "PK3. chọn nhiều: bỏ bài đã có, không chọn trùng");
        check(s.removeAll(paths(6)) == 3 && s.size() == 4 && s.hiddenCount(new HashSet<>(paths(6))) == 4, "PK4. bỏ chọn theo nhóm; bài chọn nằm ngoài kết quả đang hiện được đếm");
        s.clear(); check(s.size() == 0, "PK5. bỏ chọn hết");

        for (int n : new int[]{100, 1000, 12000}) {
            List<String> all = paths(n);
            PickerSel big = new PickerSel(new HashSet<>());
            check(big.addAll(all) == n && big.size() == n && big.list().size() == n, "PK6(" + n + "). chọn hết " + n + " bài (không cắt ở 300/500)");
            check(big.selectable(all) == 0, "PK7(" + n + "). sau khi chọn hết không còn bài để chọn thêm");
        }
        // Tìm kiếm: "chọn hết kết quả" phải lấy MỌI bài khớp, kể cả khi hơn 500.
        int N = 12000; List<String[]> fields = new ArrayList<>(); List<String> ps = paths(N);
        for (int i = 0; i < N; i++) fields.add(new String[]{"Bài " + i, i % 2 == 0 ? "Alpha" : "Beta", "Album " + (i % 50), ""});
        SearchIndex idx = new SearchIndex(fields);
        int[] hit = idx.search("alpha", Integer.MAX_VALUE);
        List<String> hitPaths = new ArrayList<>(); for (int i : hit) hitPaths.add(ps.get(i));
        PickerSel q = new PickerSel(new HashSet<>());
        check(hit.length == N / 2 && q.addAll(hitPaths) == N / 2, "PK8. chọn hết kết quả tìm: đủ " + N / 2 + " bài khớp (không chỉ 500)");
        int[] hit2 = idx.search("beta", Integer.MAX_VALUE); List<String> p2 = new ArrayList<>(); for (int i : hit2) p2.add(ps.get(i));
        check(q.addAll(p2) == N / 2 && q.size() == N, "PK9. đổi từ khoá vẫn giữ lựa chọn cũ, cộng dồn kết quả mới");
        check(q.hiddenCount(new HashSet<>(p2)) == N / 2, "PK10. đếm đúng số bài đã chọn đang bị từ khoá che");
        long t0 = System.nanoTime(); for (int i = 0; i < 20; i++) idx.search("album 7", Integer.MAX_VALUE); long ms = (System.nanoTime() - t0) / 20_000_000L;
        check(ms < 400, "PK11. tìm trong 12.000 bài trung bình < 400 ms (đo " + ms + " ms)");

        // --- PlayCount
        check(PlayCount.threshold(300_000) == 30_000 && PlayCount.threshold(40_000) == 20_000 && PlayCount.threshold(4_000) == 5_000 && PlayCount.threshold(0) == 30_000, "PC1. ngưỡng: 30 s, bài ngắn thì nửa thời lượng (tối thiểu 5 s)");
        PlayCount pc = new PlayCount(); pc.start("/a", 200_000);
        check(pc.listen(5000) == null && pc.listen(20_000) == null, "PC2. mới nghe 25 s: chưa tính");
        check("/a".equals(pc.listen(5000)) && pc.listen(60_000) == null, "PC3. đủ 30 s: tính đúng một lần, nghe tiếp không tính thêm");
        pc.start("/a", 200_000); check(pc.listen(29_000) == null, "PC4. phát lại cùng bài: đếm lại từ đầu");
        pc.start("/b", 200_000); pc.listen(10_000); pc.start("/c", 200_000);
        check(pc.listen(25_000) == null, "PC5. chuyển bài sớm: bài trước không được tính, bài mới đếm từ 0");
        PlayCount none = new PlayCount(); check(none.listen(60_000) == null, "PC6. chưa bắt đầu bài nào: không tính");

        // --- AddedDate
        check(AddedDate.effective(500, 100) == 500 && AddedDate.effective(0, 100) == 100 && AddedDate.effective(0, 0) == 0, "AD1. ưu tiên lần đầu thấy, rồi ngày sửa file, 0 = không biết");
        Map<String, Long> known = new HashMap<>();
        check(AddedDate.observe(known, paths(5), 1000, true) == 5 && known.get("/m/0.flac") == 0L, "AD2. lần đầu: bài có sẵn không bị gán ngày giả (0)");
        List<String> more = paths(8);
        check(AddedDate.observe(known, more, 2000, false) == 3 && known.get("/m/7.flac") == 2000L && known.get("/m/0.flac") == 0L, "AD3. bài mới sau đó nhận ngày thật, bài cũ giữ nguyên");
        check(AddedDate.observe(known, paths(2), 3000, false) == 0 && known.size() == 8, "AD4. bài tạm vắng không bị xoá; quay lại giữ ngày cũ");
        // Mới thêm dùng ngày hiệu lực: bài nguồn từ xa mới thấy được xếp, không bị loại.
        SmartLists.T[] a = {
            new SmartLists.T("A", "x", 1, "/old", "flac", 16, 44100, 100, 0),
            new SmartLists.T("A", "x", 2, "/new-remote", "mp3", 0, 0, AddedDate.effective(9000, 0), 0),
            new SmartLists.T("A", "x", 3, "/edited-old", "flac", 16, 44100, AddedDate.effective(0, 0), 0),
        };
        int[] r = SmartLists.added(a);
        check(r.length == 2 && r[0] == 1 && r[1] == 0, "AD5. Mới thêm: bài từ xa mới thấy được xếp đầu; bài không có ngày bị loại và được đếm riêng");
        check(SmartLists.undated(a) == 1, "AD6. đếm số bài chưa có ngày để báo cho người dùng");

        // --- Nhân đôi playlist
        java.util.List<String> names = java.util.Arrays.asList("Rock");
        check("Rock (bản sao)".equals(PlaylistOps.copyName(names, "Rock")), "PO1. tên bản sao");
        check("Rock (bản sao 3)".equals(PlaylistOps.copyName(java.util.Arrays.asList("Rock", "rock (bản sao)", "Rock (bản sao 2)"), "Rock")), "PO2. tên bản sao không trùng, không phân biệt hoa thường");
        StringBuilder lg = new StringBuilder(); for (int i = 0; i < 70; i++) lg.append('x');
        check(PlaylistOps.copyName(java.util.Arrays.asList(lg.toString().substring(0, 60)), lg.toString()).length() <= PlaylistOps.MAX_NAME, "PO3. tên dài vẫn ≤ 60 ký tự");

        // --- quy mô cho Smart list
        for (int n : new int[]{100, 1000, 10000}) {
            SmartLists.T[] big = new SmartLists.T[n]; for (int i = 0; i < n; i++) big[i] = new SmartLists.T("A" + i % 40, "b" + i % 90, i, "/p" + i, i % 11 == 0 ? "dsf" : "flac", i % 3 == 0 ? 24 : 16, 44100, 1000 + i, i % 4);
            long t = System.nanoTime();
            int h = SmartLists.hires(big).length, u = SmartLists.unplayed(big).length, ad = SmartLists.added(big).length, tp = SmartLists.top(big).length, rd = SmartLists.random(big, 3).length;
            long m = (System.nanoTime() - t) / 1_000_000L;
            check(u == (n + 3) / 4 && ad == Math.min(100, n) && tp == Math.min(100, n * 3 / 4 + 0 > 100 ? 100 : n * 3 / 4) && rd == Math.min(50, n) && h > 0 && m < 2000, "PK12(" + n + "). Smart list " + n + " bài: số lượng đúng, " + m + " ms");
        }
    }
}
