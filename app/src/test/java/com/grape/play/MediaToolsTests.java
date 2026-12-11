package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

import java.util.*;

/** Công cụ ảnh bìa/lời bài hát (không AI): chuẩn hoá không dấu, dựng câu tìm, chấm điểm khớp, link Drive công khai, làm sạch lời. */
final class MediaToolsTests {
    private MediaToolsTests() {}
    static void run() {
        check(TextFold.fold("Nguyễn Ánh 9 – Lặng Lẽ Tiếng Dương Cầm").equals("nguyen anh 9 lang le tieng duong cam"), "MT-1. bỏ dấu tiếng Việt, đ→d, bỏ ký tự lạ");
        check(TextFold.fold("Đặng Thái Sơn").equals("dang thai son") && TextFold.fold("  ").isEmpty() && TextFold.fold(null).isEmpty(), "MT-2. Đ/đ, chuỗi rỗng/null");
        check(TextFold.coverage("tình khúc chiều mưa", "Tinh Khuc Chieu Mua (Remastered)") == 1.0 && TextFold.coverage("", "x") == 0.0, "MT-3. coverage không phân biệt dấu/hoa thường");

        check(MediaQuery.cleanName("02 - Tình Khúc Chiều Mưa.flac").equals("Tình Khúc Chiều Mưa"), "MT-4. tên file: bỏ số thứ tự và đuôi");
        check(MediaQuery.cleanName("05_Xin_Lam_Nguoi_Xa_La [FLAC 24bit].flac").equals("Xin Lam Nguoi Xa La"), "MT-5. bỏ _ và ghi chú [FLAC 24bit]");
        check(Arrays.equals(MediaQuery.splitArtistTitle("Hương Giang - Tình Khúc Chiều Mưa"), new String[] { "Hương Giang", "Tình Khúc Chiều Mưa" }) && MediaQuery.splitArtistTitle("Chỉ Bài")[0].isEmpty(), "MT-6. tách 'Ca sĩ - Bài'");
        check(MediaQuery.unknown("Không rõ nghệ sĩ") && MediaQuery.unknown("") && MediaQuery.unknown("Various Artists") && !MediaQuery.unknown("Hương Giang"), "MT-7. nghệ sĩ/album không rõ");

        List<String> q = MediaQuery.queries("Tình Khúc Chiều Mưa", "Hương Giang", "Nguyễn Ánh 9", "02 - Tình Khúc Chiều Mưa.flac", true, 6);
        check(q.size() <= 6 && q.get(0).equals("Hương Giang Nguyễn Ánh 9") && q.contains("huong giang nguyen anh 9"), "MT-8. câu tìm có cả bản có dấu và không dấu, album trước");
        check(new HashSet<>(q).size() == q.size(), "MT-9. không trùng câu tìm");
        List<String> q2 = MediaQuery.queries("", "Không rõ nghệ sĩ", "", "07 - Hương Giang - Chiều Mưa Biên Giới.mp3", false, 6);
        check(q2.contains("Hương Giang Chiều Mưa Biên Giới") && q2.contains("Chiều Mưa Biên Giới") && q2.stream().noneMatch(s -> s.toLowerCase().contains("không rõ")), "MT-10. chỉ có tên file: lấy ca sĩ/bài từ tên file, bỏ 'Không rõ'");
        check(MediaQuery.queries("", "", "", "", true, 6).isEmpty(), "MT-11. không có gì để tìm thì không có câu tìm");

        int hit = MediaQuery.score("Tình Khúc Chiều Mưa", "Hương Giang", "Nguyễn Ánh 9", "Nguyen Anh 9 - Lang Le Tieng Duong Cam", "Huong Giang", "Nguyen Anh 9");
        int miss = MediaQuery.score("Tình Khúc Chiều Mưa", "Hương Giang", "Nguyễn Ánh 9", "Greatest Hits", "Someone Else", "Greatest Hits");
        check(hit >= 70 && miss <= 20 && hit > miss, "MT-12. chấm điểm: đúng album không dấu cao, album khác thấp (" + hit + "/" + miss + ")");
        check(MediaQuery.score("Chiều Mưa", "", "", "Chieu Mua", "x", "y") >= 55, "MT-13. chỉ có tên bài vẫn chấm được");

        check(DriveLink.folderIds("https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQrStUvWxYz012345?usp=sharing").equals(Arrays.asList("1AbCdEfGhIjKlMnOpQrStUvWxYz012345")), "MT-14. link thư mục dạng /drive/folders/ID?usp=sharing");
        check(DriveLink.folderIds("https://drive.google.com/drive/u/1/folders/1AbCdEfGhIjKlMnOpQ").equals(Arrays.asList("1AbCdEfGhIjKlMnOpQ")) && DriveLink.folderIds("https://drive.google.com/open?id=1AbCdEfGhIjKlMnOpQ").equals(Arrays.asList("1AbCdEfGhIjKlMnOpQ")) && DriveLink.folderIds("https://drive.google.com/folderview?id=1AbCdEfGhIjKlMnOpQ&usp=sharing").equals(Arrays.asList("1AbCdEfGhIjKlMnOpQ")), "MT-15. các dạng link /u/N/folders, open?id, folderview?id");
        check(DriveLink.folderIds("a\n https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQ \nhttps://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQ\n1ZyXwVuTsRqPoNmLkJiHgFe").size() == 2, "MT-16. nhiều link: bỏ trùng, nhận id trần");
        check(DriveLink.folderIds("https://example.com/folders/1AbCdEfGhIjKlMnOpQ").isEmpty() && DriveLink.folderIds("").isEmpty() && DriveLink.folderIds(null).isEmpty(), "MT-17. link không phải Drive / rỗng → không có id");
        check(DriveLink.hasFileLink("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQ/view") && !DriveLink.hasFileLink("https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQ"), "MT-18. nhận ra link FILE để báo người dùng dán link thư mục");

        String html = "<div class=\"flip-entry\" id=\"entry-1FileAAAAAAAAAA\"><a href=\"https://drive.google.com/file/d/1FileAAAAAAAAAA/view?usp=embed_facebook\"><div class=\"flip-entry-title\">01 - Bài &amp; Hát.flac</div></a></div>"
            + "<div class=\"flip-entry\" id=\"entry-1FolderBBBBBBBB\"><a href=\"https://drive.google.com/drive/folders/1FolderBBBBBBBB?usp=embed_facebook\"><div class=\"flip-entry-title\">Album 2</div></a></div>";
        List<PublicDriveHtml.Entry> es = PublicDriveHtml.parse(html);
        check(es.size() == 2 && es.get(0).name.equals("01 - Bài & Hát.flac") && !es.get(0).folder && es.get(1).folder && es.get(1).id.equals("1FolderBBBBBBBB"), "MT-19. đọc trang liệt kê thư mục công khai (file/thư mục, giải mã &amp;)");
        check(PublicDriveHtml.parse("<html>Not found</html>").isEmpty() && PublicDriveHtml.parse(null).isEmpty(), "MT-20. trang lạ → không có mục (bên gọi báo lỗi, không coi là rỗng)");

        String lrc = "[ar:Hương Giang]\n[00:12.30]Dòng một\n[00:15.00]Dòng hai\n\n\n\n[01:02.5]Dòng ba\r\n";
        check(LyricsText.clean(lrc).equals("Dòng một\nDòng hai\n\nDòng ba"), "MT-21. làm sạch LRC: bỏ nhãn giờ, thẻ [ar:], gộp dòng trống");
        check(LyricsText.preview(lrc, 2).equals("Dòng một\nDòng hai") && LyricsText.lineCount(lrc) == 3, "MT-22. xem trước 2 dòng đầu, đếm 3 dòng có chữ");
        check(LyricsText.durationClose(300_000, 303.0, 5) && !LyricsText.durationClose(300_000, 340.0, 5) && LyricsText.durationClose(0, 340.0, 5), "MT-23. so thời lượng bài với kết quả (±5 s; chưa biết thì cho qua)");
    }
}
