package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

import java.util.*;

/** 3.1.6: duyệt Drive (shortcut, vòng lặp, trùng), phân loại lỗi, so khớp cache, phân loại ổ lưu trữ, quy tắc ghi cache. Thuần logic — KHÔNG thay cho thử trên Drive/USB thật. */
final class DriveStorageTests {
    private DriveStorageTests() {}
    private static DriveWalker.Item f(String id, String name) { return new DriveWalker.Item(id, name, false, "audio/flac", 100, 5); }
    private static DriveWalker.Item d(String id, String name) { return new DriveWalker.Item(id, name, true, DriveRules.FOLDER, 0, 0); }

    static void run() {
        driveRules(); walker(); multiRoot(); storage(); cacheRule();
    }

    private static void driveRules() {
        check(DriveRules.childrenQuery("").equals("'root' in parents and trashed=false") && DriveRules.childrenQuery("root").equals("'root' in parents and trashed=false"), "DR-1. truy vấn My Drive giữ nguyên như cũ");
        check(DriveRules.childrenQuery("abc").equals("'abc' in parents and trashed=false"), "DR-2. truy vấn theo id thư mục");
        check(DriveRules.childrenQuery(DriveRules.SHARED_WITH_ME).equals("sharedWithMe=true and trashed=false"), "DR-3. 'Được chia sẻ với tôi' dùng sharedWithMe=true");
        check(DriveRules.childrenQuery("sd:XYZ").equals("'XYZ' in parents and trashed=false") && DriveRules.corporaParams("sd:XYZ").equals("&corpora=drive&driveId=XYZ") && DriveRules.corporaParams("abc").isEmpty(), "DR-4. gốc Shared Drive có corpora=drive&driveId; thư mục thường không thêm tham số");
        check(DriveRules.childrenQuery("a'b").equals("'a\\'b' in parents and trashed=false"), "DR-5. id có dấu nháy được escape (không phá truy vấn)");
        check(DriveRules.isShortcut(DriveRules.SHORTCUT) && !DriveRules.isShortcut("audio/flac"), "DR-6. nhận ra shortcut theo mimeType");
        DriveRules.Target t = DriveRules.resolveShortcut("T1", DriveRules.FOLDER);
        check(t != null && t.id.equals("T1") && t.folder, "DR-7. shortcut → thư mục đích (id đích, không phải id shortcut)");
        DriveRules.Target tf = DriveRules.resolveShortcut("T2", "audio/flac");
        check(tf != null && !tf.folder && tf.mime.equals("audio/flac"), "DR-8. shortcut → file nhạc đích");
        check(DriveRules.resolveShortcut("", DriveRules.FOLDER) == null && DriveRules.resolveShortcut(null, null) == null, "DR-9. shortcut hỏng (mất đích/quyền) → null, không crash");
        String[] sh = DriveRules.oneDriveShared("b!XYZ|01ABC!123");
        check(sh != null && sh[0].equals("b!XYZ") && sh[1].equals("01ABC!123") && DriveRules.oneDriveSharedId("d", "i").equals("d|i"), "OD-1. mã mục OneDrive chia sẻ '<driveId>|<itemId>' tách đúng (id có dấu ! vẫn nguyên)");
        check(DriveRules.oneDriveShared("01ABC!123") == null && DriveRules.oneDriveShared("") == null && DriveRules.oneDriveShared(null) == null && DriveRules.oneDriveShared("|x") == null && DriveRules.oneDriveShared("x|") == null, "OD-2. mục của chính mình/rỗng/sai dạng → null (đi đường /me/drive như cũ)");
        check(DriveRules.reuse(0, 0, 100, 5) && DriveRules.reuse(100, 5, 0, 0) && DriveRules.reuse(100, 5, 100, 5), "DR-10. cache: chưa biết size/mtime (cache cũ, OneDrive) hoặc trùng → dùng lại");
        check(!DriveRules.reuse(100, 5, 100, 6) && !DriveRules.reuse(100, 5, 101, 5), "DR-11. cache: size hoặc mtime đổi → đọc lại thẻ");
        String b403 = "{\"error\":{\"code\":403,\"errors\":[{\"reason\":\"downloadQuotaExceeded\"}]}}";
        check(DriveRules.classify(403, b403) == DriveRules.Kind.DOWNLOAD_QUOTA, "DR-12. 403 downloadQuotaExceeded");
        check(DriveRules.classify(403, "{\"error\":{\"errors\":[{\"reason\":\"userRateLimitExceeded\"}]}}") == DriveRules.Kind.RATE_LIMIT, "DR-13. 403 userRateLimitExceeded = giới hạn tốc độ (thử lại)");
        check(DriveRules.classify(403, "{\"error\":{\"errors\":[{\"reason\":\"cannotDownloadAbusiveFile\"}]}}") == DriveRules.Kind.ABUSIVE, "DR-14. 403 cannotDownloadAbusiveFile");
        check(DriveRules.classify(403, "{\"error\":{\"errors\":[{\"reason\":\"forbidden\"}]}}") == DriveRules.Kind.NO_PERMISSION && DriveRules.classify(403, "") == DriveRules.Kind.NO_PERMISSION, "DR-15. 403 khác = không có quyền (chủ sở hữu thu hồi)");
        check(DriveRules.classify(404, "") == DriveRules.Kind.NOT_FOUND && DriveRules.classify(401, "") == DriveRules.Kind.AUTH && DriveRules.classify(503, "") == DriveRules.Kind.SERVER && DriveRules.classify(429, "") == DriveRules.Kind.RATE_LIMIT && DriveRules.classify(400, "x") == DriveRules.Kind.OTHER, "DR-16. 404/401/5xx/429/400");
        check(DriveRules.retryable(DriveRules.Kind.RATE_LIMIT) && DriveRules.retryable(DriveRules.Kind.SERVER) && DriveRules.retryable(DriveRules.Kind.AUTH)
            && !DriveRules.retryable(DriveRules.Kind.NO_PERMISSION) && !DriveRules.retryable(DriveRules.Kind.NOT_FOUND) && !DriveRules.retryable(DriveRules.Kind.DOWNLOAD_QUOTA), "DR-17. chỉ thử lại lỗi tạm thời; không thử lại thiếu quyền/không tìm thấy/hết quota tải");
    }

    private static DriveWalker.Result run(Map<String, List<DriveWalker.Item>> tree, String root, int max, List<String> out, List<String> dirs) throws Exception {
        return DriveWalker.walk(id -> { List<DriveWalker.Item> l = tree.get(id); if (l == null) throw new java.io.IOException("403 " + id); return l; }, root, max, () -> false, (a, b) -> { }, x -> x.name.endsWith(".flac"), (it, dir) -> { out.add(it.id); dirs.add(dir); });
    }

    private static void walker() {
        try {
            // cây nhiều cấp
            Map<String, List<DriveWalker.Item>> t = new HashMap<>();
            t.put("R", Arrays.asList(f("1", "a.flac"), d("A", "Album"), f("x", "note.txt")));
            t.put("A", Arrays.asList(f("2", "b.flac"), d("B", "Disc1")));
            t.put("B", Arrays.asList(f("3", "c.flac")));
            List<String> out = new ArrayList<>(), dirs = new ArrayList<>();
            DriveWalker.Result r = run(t, "R", 100, out, dirs);
            check(r.files == 3 && r.folders == 3 && out.containsAll(Arrays.asList("1", "2", "3")) && dirs.contains("Album/Disc1") && dirs.contains(""), "DW-1. duyệt nhiều cấp: đủ file nhạc, đúng đường dẫn thư mục, bỏ file không phải nhạc");
            // shortcut thư mục trỏ về chính thư mục đã duyệt (vòng lặp) → không lặp vô hạn
            t.put("B", Arrays.asList(f("3", "c.flac"), d("R", "LoopBack"), d("A", "LoopA")));
            out.clear(); dirs.clear(); r = run(t, "R", 100, out, dirs);
            check(r.loopsSkipped == 2 && r.files == 3 && r.folders == 3, "DW-2. shortcut/thư mục trỏ về thư mục đã duyệt: bỏ qua (không lặp vô hạn), đếm số vòng lặp");
            // file trùng id (vừa ở Shared with me vừa trong thư mục cha) chỉ tính một lần
            Map<String, List<DriveWalker.Item>> s = new HashMap<>();
            s.put("S", Arrays.asList(d("F", "Chia sẻ"), f("9", "z.flac")));
            s.put("F", Arrays.asList(f("9", "z.flac"), f("8", "y.flac")));
            out.clear(); dirs.clear(); r = run(s, "S", 100, out, dirs);
            check(r.files == 2 && r.duplicateFiles == 1 && new HashSet<>(out).size() == 2, "DW-3. file trùng id chỉ được thêm một lần");
            // lỗi ở thư mục gốc → ném; lỗi ở thư mục con → bỏ qua thư mục đó, đếm
            boolean threw = false; try { run(new HashMap<>(), "NOPE", 100, new ArrayList<>(), new ArrayList<>()); } catch (Exception e) { threw = true; }
            check(threw, "DW-4. lỗi ở thư mục gốc được ném ra (quét thất bại, giữ cache cũ)");
            Map<String, List<DriveWalker.Item>> e = new HashMap<>();
            e.put("R", Arrays.asList(d("GONE", "MấtQuyền"), d("OK", "Tốt")));
            e.put("OK", Arrays.asList(f("5", "ok.flac")));
            out.clear(); dirs.clear(); r = run(e, "R", 100, out, dirs);
            check(r.failed == 1 && r.files == 1, "DW-5. thư mục con mất quyền/bị xoá: bỏ qua thư mục đó, các thư mục khác vẫn quét");
            // giới hạn số thư mục
            Map<String, List<DriveWalker.Item>> big = new HashMap<>();
            List<DriveWalker.Item> kids = new ArrayList<>(); for (int i = 0; i < 20; i++) { kids.add(d("k" + i, "k" + i)); big.put("k" + i, Collections.emptyList()); }
            big.put("R", kids);
            r = run(big, "R", 5, new ArrayList<>(), new ArrayList<>());
            check(r.limitReached && r.folders <= 7, "DW-6. đạt giới hạn thư mục thì dừng và báo");
            // hủy
            int[] calls = {0};
            r = DriveWalker.walk(id -> { calls[0]++; return Arrays.asList(d("n" + calls[0], "n")); }, "R", 100, () -> calls[0] >= 3, (a, b) -> { }, x -> true, (it, dir) -> { });
            check(r.cancelled && calls[0] == 3, "DW-7. huỷ giữa chừng dừng ngay");
        } catch (Exception ex) { check(false, "DW-0. ngoại lệ không mong đợi: " + ex); }
    }

    private static void multiRoot() {
        check(DriveRules.splitRoots("root\nabc").equals(java.util.Arrays.asList("root", "abc")) && DriveRules.splitRoots("a\na").size() == 1, "MR-1. tách nhiều thư mục gốc, bỏ trùng");
        check(DriveRules.splitRoots("").equals(java.util.Arrays.asList("")) && DriveRules.splitRoots("x").equals(java.util.Arrays.asList("x")), "MR-2. một gốc (kể cả rỗng = toàn bộ) giữ nguyên như cũ");
        check(DriveRules.joinRoots(java.util.Arrays.asList("root", "sharedWithMe")).equals("root\nsharedWithMe") && DriveRules.displayPaths("/\nNhạc/FLAC").equals("/ · Nhạc/FLAC"), "MR-3. ghép và hiển thị");
    }

    private static void storage() {
        check(StorageRules.classify(true, "", 0, 0) == StorageRules.Kind.TV && StorageRules.classify(true, "SD card", 2, 2) == StorageRules.Kind.TV, "SR-1. ổ trong luôn là TV");
        check(StorageRules.classify(false, "SD card", 1, 0) == StorageRules.Kind.SD && StorageRules.classify(false, "  Thẻ SD ", 1, 0) == StorageRules.Kind.SD, "SR-2. mô tả chung 'SD card' → thẻ nhớ");
        check(StorageRules.classify(false, "USB drive", 2, 0) == StorageRules.Kind.USB && StorageRules.classify(false, "USB storage", 1, 1) == StorageRules.Kind.USB, "SR-3. mô tả chung 'USB drive' → USB");
        check(StorageRules.classify(false, "SD_MUSIC", 1, 1) != StorageRules.Kind.SD, "SR-4. NHÃN do người dùng đặt (có chữ SD) KHÔNG được hiểu là thẻ SD");
        check(StorageRules.classify(false, "MUSIC", 1, 1) == StorageRules.Kind.USB, "SR-5. nhãn tuỳ ý, đúng một ổ tháo rời và có USB lưu trữ đang cắm → USB (suy luận)");
        check(StorageRules.classify(false, "MUSIC", 1, 0) == StorageRules.Kind.EXTERNAL, "SR-6. nhãn tuỳ ý, không có USB lưu trữ đang cắm (có thể là thẻ SD) → ổ ngoài trung tính, không đoán");
        check(StorageRules.classify(false, "MUSIC", 2, 1) == StorageRules.Kind.EXTERNAL && StorageRules.classify(false, null, 3, 3) == StorageRules.Kind.EXTERNAL, "SR-7. nhiều ổ tháo rời và không có mô tả chung → ổ ngoài trung tính");
        check(StorageRules.size(12L * 1073741824L + 322122547L, true).equals("12,3 GB") && StorageRules.size(64L * 1073741824L, false).equals("64.0 GB") && StorageRules.size(2L * 1099511627776L, false).equals("2.0 TB"), "SR-8. định dạng dung lượng (GB/TB, dấu thập phân theo ngôn ngữ)");
    }

    private static void cacheRule() {
        check(!ScanPolicy.shouldWriteCache(true, true, 0, 0, 0, 1000, 1000, false), "CW-1. quét không đổi, cache còn: KHÔNG ghi lại");
        check(ScanPolicy.shouldWriteCache(true, false, 0, 0, 0, 1000, 1000, false), "CW-2. thiếu file cache: luôn ghi");
        check(ScanPolicy.shouldWriteCache(true, true, 1, 0, 0, 1000, 1001, false) && ScanPolicy.shouldWriteCache(true, true, 0, 1, 0, 1000, 1000, false) && ScanPolicy.shouldWriteCache(true, true, 0, 0, 1, 1000, 999, false), "CW-3. có file mới/đổi/xoá: ghi");
        check(ScanPolicy.shouldWriteCache(true, true, 0, 0, 0, 1000, 999, false) && ScanPolicy.shouldWriteCache(true, true, 0, 0, 0, 1000, 1000, true), "CW-4. số bài khác hoặc có lỗi đọc: ghi");
        check(!ScanPolicy.shouldWriteCache(false, false, 5, 5, 5, 0, 10, false), "CW-5. quét không đáng tin (persist=false): không ghi, như cũ");
    }
}
