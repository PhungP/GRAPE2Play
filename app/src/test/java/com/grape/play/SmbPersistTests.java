package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

import java.util.*;

/** P0 SMB: lưu tiến độ, lỗi thư mục con, ngắt/khôi phục, trạng thái nguồn (thuần Java, mô phỏng "đĩa" bằng bản sao danh sách). */
final class SmbPersistTests {
    private SmbPersistTests() {}
    static void run() { walk(); persist(); state(); p1(); }

    private static final java.util.function.Function<String, String> P = s -> s;
    private static List<String> names(String pfx, int from, int to) { List<String> l = new ArrayList<>(); for (int i = from; i < to; i++) l.add(pfx + i); return l; }

    /** Cây thư mục giả: key=thư mục, value=con. Thư mục có tên trong [bad] ném ngoại lệ khi liệt kê. */
    private static DriveWalker.Lister tree(Map<String, List<String>> t, Set<String> bad) {
        return dir -> {
            if (bad.contains(dir)) throw new java.io.IOException("STATUS_ACCESS_DENIED " + dir);
            List<DriveWalker.Item> out = new ArrayList<>();
            for (String c : t.getOrDefault(dir, Collections.emptyList())) {
                String id = dir.isEmpty() ? c : dir + "/" + c;
                out.add(new DriveWalker.Item(id, c, !c.contains("."), "", 0, 0));
            }
            return out;
        };
    }

    private static void walk() {
        Map<String, List<String>> t = new HashMap<>();
        t.put("", Arrays.asList("A", "B", "System Volume Information", "x.flac"));
        t.put("A", Arrays.asList("1.flac", "2.flac"));
        t.put("B", Arrays.asList("3.flac", "C"));
        t.put("B/C", Arrays.asList("4.flac"));
        List<String> got = new ArrayList<>();
        DriveWalker.Result r = null;
        try { r = DriveWalker.walk(tree(t, Collections.singleton("System Volume Information")), "", 1000, () -> false, (a, b) -> {}, i -> i.name.endsWith(".flac"), (x, d) -> got.add(x.id)); } catch (Exception e) { check(false, "SP-1 ném ngoại lệ"); return; }
        check(r.failed == 1 && got.size() == 5 && got.contains("B/C/4.flac"), "SP-1. thư mục con bị từ chối quyền: bỏ qua, các thư mục còn lại vẫn quét đủ (5 file), failed=1 → lần quét 'chưa đầy đủ'");
        boolean threw = false;
        try { DriveWalker.walk(tree(t, Collections.singleton("")), "", 1000, () -> false, (a, b) -> {}, i -> true, (x, d) -> {}); } catch (Exception e) { threw = true; }
        check(threw, "SP-2. thư mục GỐC lỗi (offline/sai mật khẩu) vẫn ném ngoại lệ → quét THẤT BẠI, giữ dữ liệu cũ");
        // Ngắt giữa chừng
        int[] n = {0};
        List<String> got2 = new ArrayList<>();
        DriveWalker.Result rc = null;
        try { rc = DriveWalker.walk(tree(t, Collections.emptySet()), "", 1000, () -> n[0] >= 2, (a, b) -> n[0]++, i -> i.name.endsWith(".flac"), (x, d) -> got2.add(x.id)); } catch (Exception e) {}
        check(rc != null && rc.cancelled && got2.size() < 5, "SP-3. dừng quét giữa chừng: kết quả đánh dấu cancelled, chỉ có một phần");
    }

    private static void persist() {
        // 1) PARTIAL (một thư mục lỗi) KHÔNG xoá bài cũ của thư mục lỗi và ĐƯỢC ghi
        List<String> old = names("a", 0, 100);
        List<String> fresh = names("a", 0, 60);
        ScanResult.Report rep = new ScanResult.Report("s1", 0); rep.error();
        ScanMerge.Reconciled<String> m = ScanMerge.reconcile(old, fresh, P, rep.result(60, 100, 1), null, null);
        check(m.persist && m.items.size() == 100, "SP-4. quét chưa đầy đủ (1 thư mục lỗi): ghi cache và giữ đủ 100 bài, không mất bài ở thư mục lỗi");
        // 2) FAILED giữ nguyên, không ghi
        ScanResult.Report f = new ScanResult.Report("s1", 0); f.failed = true;
        ScanMerge.Reconciled<String> mf = ScanMerge.reconcile(old, Collections.emptyList(), P, f.result(0, 100, 1), null, null);
        check(!mf.persist && mf.items.equals(old), "SP-5. NAS offline/sai mật khẩu (FAILED): cache cũ nguyên vẹn, không ghi");
        // 3) share rỗng nhưng cache có bài: không tin
        ScanResult.Report e = new ScanResult.Report("s1", 0);
        ScanMerge.Reconciled<String> me = ScanMerge.reconcile(old, Collections.emptyList(), P, e.result(0, 100, 1), null, null);
        check(!me.persist && me.items.size() == 100, "SP-6. liệt kê trả rỗng khi cache có 100 bài: không tin, giữ cache");
        ScanResult.Report e2 = new ScanResult.Report("s1", 0);
        ScanMerge.Reconciled<String> m0 = ScanMerge.reconcile(Collections.<String>emptyList(), Collections.<String>emptyList(), P, e2.result(0, 0, 1), null, null);
        check(m0.items.isEmpty(), "SP-7. share rỗng thật, chưa có cache: danh sách rỗng, không lỗi");
        // 4) Ngắt rồi ghi phần đã thấy: CANCELLED có bài mới → ghi; không có → không
        ScanResult.Report c = new ScanResult.Report("s1", 0); c.cancelled = true;
        ScanResult cr = c.result(30, 100, 1);
        ScanMerge.Reconciled<String> mc = ScanMerge.reconcile(old, names("n", 0, 30), P, cr, null, null);
        check(mc.items.size() == 130 && !mc.persist && ScanPolicy.persistRemote(cr.outcome, mc.persist, 30), "SP-8. dừng quét sau khi thấy 30 bài mới: ghi cả phần mới lẫn bản cũ (130, không bớt)");
        check(!ScanPolicy.persistRemote(cr.outcome, false, 0) && ScanPolicy.persistRemote(ScanResult.Outcome.COMPLETE, true, 0) && !ScanPolicy.persistRemote(ScanResult.Outcome.FAILED, false, 50), "SP-9. persistRemote: huỷ không thấy gì → không ghi; FAILED → không ghi; COMPLETE → ghi");
        // 5) Mô phỏng tiến trình bị giết giữa lần quét đầu: điểm lưu trên "đĩa" được phục hồi
        IncrementalView<String> view = new IncrementalView<>(Collections.<String>emptyList(), P, 0, 0);
        List<String> disk = new ArrayList<>(); long lastCk = 0; int since = 0; int ckpts = 0;
        for (int i = 0; i < 1000; i++) {
            view.offer("t" + i); since++;
            long now = (long) i * 100;                      // 100 ms/bài
            if (ScanPolicy.checkpointDue(now, lastCk, since, 50, 30_000L)) { disk = view.snapshot(now); lastCk = now; since = 0; ckpts++; }
        }
        // "kill" ở đây: chưa có commit cuối; đọc lại từ đĩa
        check(ckpts >= 2 && disk.size() >= 300 && disk.size() < 1000, "SP-10. quét lần đầu bị giết giữa chừng: điểm lưu giữ lại phần lớn bài đã quét (" + disk.size() + "/1000, " + ckpts + " lần ghi)");
        ScanResult.Report next = new ScanResult.Report("s1", 0);
        List<String> second = names("t", 0, 1000);
        ScanMerge.Reconciled<String> mr = ScanMerge.reconcile(disk, second, P, next.result(1000, disk.size(), 1), null, null);
        check(mr.persist && mr.items.size() == 1000, "SP-11. lần quét sau khôi phục từ điểm lưu và hoàn tất đủ 1000 bài");
        check(!ScanPolicy.checkpointDue(1000, 0, 100, 50, 30_000L) && !ScanPolicy.checkpointDue(40_000, 0, 10, 50, 30_000L) && ScanPolicy.checkpointDue(40_000, 0, 60, 50, 30_000L), "SP-12. không ghi điểm lưu quá dày (cần ≥30 s và ≥50 thay đổi)");
        // 6) File không đổi không bị xử lý lại: quy tắc tái dùng theo đường dẫn (hiện tại) giữ bản cũ
        IncrementalView<String> v2 = new IncrementalView<>(names("a", 0, 100), P, 0, 0);
        for (String s : names("a", 0, 100)) v2.offer(s);
        check(v2.pendingChanges() == 0, "SP-13. offer lại bản y hệt bản cũ không tính là thay đổi (không ghi lại vô ích)");
    }

    private static void state() {
        check(ScanState.classifyError("java.net.SocketTimeoutException", "timed out") == ScanState.State.OFFLINE
            && ScanState.classifyError("java.net.ConnectException", "Connection refused") == ScanState.State.OFFLINE
            && ScanState.classifyError("java.net.UnknownHostException", "nas.local") == ScanState.State.OFFLINE
            && ScanState.classifyError("com.hierynomus.protocol.transport.TransportException", "x") == ScanState.State.OFFLINE, "SP-14. mất mạng/timeout/không tìm thấy máy → Ngoại tuyến");
        check(ScanState.classifyError("com.hierynomus.mssmb2.SMBApiException", "STATUS_LOGON_FAILURE (0xc000006d)") == ScanState.State.AUTH_FAILED
            && ScanState.classifyError("java.io.IOException", "WebDAV lỗi 401") == ScanState.State.AUTH_FAILED, "SP-15. sai tài khoản/mật khẩu → AUTH_FAILED (tách khỏi offline)");
        check(ScanState.classifyError("java.lang.IllegalStateException", "boom") == ScanState.State.FAILED, "SP-16. lỗi khác → FAILED");
        check(ScanState.label(ScanState.State.OFFLINE, 120).contains("bản đã lưu") && ScanState.label(ScanState.State.IDLE, 0).equals("Chưa quét") && ScanState.label(ScanState.State.READY, 5).equals("Sẵn sàng"), "SP-17. nhãn: ngoại tuyến vẫn báo dùng bản đã lưu");
    }

    // ---------- P1: song song có giới hạn, loại trừ, tái dùng theo size/mtime ----------
    private static void p1() {
        Map<String, List<String>> t = new HashMap<>();
        List<String> top = new ArrayList<>();
        for (int a = 0; a < 6; a++) { String A = "A" + a; top.add(A); List<String> kids = new ArrayList<>();
            for (int b = 0; b < 5; b++) { String B = "B" + b; kids.add(B); List<String> files = new ArrayList<>(); for (int f = 0; f < 40; f++) files.add("f" + f + ".flac"); t.put(A + "/" + B, files); }
            t.put(A, kids); }
        t.put("", top);
        final int[] cur = {0}, max = {0};
        DriveWalker.Lister slow = dir -> {
            synchronized (cur) { cur[0]++; if (cur[0] > max[0]) max[0] = cur[0]; }
            try { Thread.sleep(2); } catch (InterruptedException e) {}
            synchronized (cur) { cur[0]--; }
            List<DriveWalker.Item> out = new ArrayList<>();
            for (String c : t.getOrDefault(dir, Collections.emptyList())) out.add(new DriveWalker.Item(dir.isEmpty() ? c : dir + "/" + c, c, !c.contains("."), "", 1, 1));
            return out;
        };
        try {
            Set<String> seq = new TreeSet<>(), par = new TreeSet<>();
            DriveWalker.Result r1 = DriveWalker.walkParallel(slow, "", 1000, 1, () -> false, (a, b) -> {}, i -> i.name.endsWith(".flac"), (x, d) -> seq.add(x.id));
            max[0] = 0;
            DriveWalker.Result r4 = DriveWalker.walkParallel(slow, "", 1000, 4, () -> false, (a, b) -> {}, i -> i.name.endsWith(".flac"), (x, d) -> { synchronized (par) { par.add(x.id); } });
            check(seq.size() == 6 * 5 * 40 && seq.equals(par) && r4.files == 1200 && r4.folders == r1.folders, "P1-1. liệt kê song song 4 luồng cho đúng cùng tập kết quả như tuần tự (1200 file, " + r4.folders + " thư mục)");
            check(max[0] <= 4 && max[0] >= 2, "P1-2. số lần liệt kê đồng thời không vượt giới hạn (tối đa quan sát được " + max[0] + " ≤ 4)");
            check(r4.failed == 0 && !r4.cancelled, "P1-3. không lỗi/huỷ giả");
        } catch (Exception e) { check(false, "P1-1..3 ngoại lệ " + e); }
        boolean threw = false;
        try { DriveWalker.walkParallel(dir -> { throw new java.io.IOException("offline"); }, "", 100, 3, () -> false, (a, b) -> {}, i -> true, (x, d) -> {}); } catch (Exception e) { threw = true; }
        check(threw, "P1-4. gốc lỗi (song song): ném ngoại lệ → quét thất bại");
        try {
            DriveWalker.Result rf = DriveWalker.walkParallel(dir -> { if (dir.equals("A0/B1")) throw new java.io.IOException("denied"); return slow.list(dir); }, "", 1000, 3, () -> false, (a, b) -> {}, i -> i.name.endsWith(".flac"), (x, d) -> {});
            check(rf.failed == 1 && rf.files == 1200 - 40, "P1-5. một thư mục con lỗi (song song): bỏ riêng nó, các thư mục khác đủ (" + rf.files + " file)");
        } catch (Exception e) { check(false, "P1-5 ngoại lệ " + e); }
        try {
            int[] seen = {0};
            DriveWalker.Result rc = DriveWalker.walkParallel(slow, "", 1000, 4, () -> seen[0] >= 3, (a, b) -> seen[0] = a, i -> i.name.endsWith(".flac"), (x, d) -> {});
            check(rc.cancelled && rc.files < 1200, "P1-6. huỷ giữa chừng khi song song: dừng sớm, có kết quả một phần");
        } catch (Exception e) { check(false, "P1-6 ngoại lệ " + e); }
        check(ScanFilter.excludedName("$RECYCLE.BIN") && ScanFilter.excludedName("System Volume Information") && ScanFilter.excludedName("@eaDir") && ScanFilter.excludedName("#recycle") && ScanFilter.excludedName(".Trash-1000") && ScanFilter.excludedName("lost+found")
            && !ScanFilter.excludedName("Music") && !ScanFilter.excludedName("Nhạc Vàng") && !ScanFilter.excludedName("System of a Down"), "P1-7. loại trừ thư mục hệ thống/rác của NAS và Windows, không loại thư mục nhạc");
        check(ScanFilter.clampParallel(0) == 1 && ScanFilter.clampParallel(99) == 4 && ScanFilter.clampDepth(0) == 1 && ScanFilter.clampDepth(99) == 24 && ScanFilter.depthOf("") == 0 && ScanFilter.depthOf("a") == 1 && ScanFilter.depthOf("a/b/c") == 3, "P1-8. giới hạn cấu hình và độ sâu");
        check(DriveRules.reuse(1000, 5, 1000, 5) && !DriveRules.reuse(1000, 5, 1001, 5) && !DriveRules.reuse(1000, 5, 1000, 6) && DriveRules.reuse(0, 0, 1000, 5), "P1-9. file không đổi dùng lại thẻ; đổi size hoặc mtime thì đọc lại; cache cũ (0/0) dùng lại và bổ sung size/mtime");
    }
}
