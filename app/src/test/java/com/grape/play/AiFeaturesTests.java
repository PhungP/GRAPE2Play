package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

import java.util.*;

/** P2: danh mục tính năng AI minh bạch (mô tả, ví dụ, khoá API, dữ liệu gửi đi, không hứa cải thiện âm thanh). */
final class AiFeaturesTests {
    private AiFeaturesTests() {}
    static void run() {
        List<AiFeatures.Feature> all = AiFeatures.ALL;
        check(all.size() == 10 && all.get(0).id.equals("quick"), "AF-1. 1 mục cục bộ + 9 chức năng AI theo lợi ích");
        List<String> order = Arrays.asList("search", "playlist", "dj", "suggest", "forgot", "testset", "cleanup", "info", "lyrics");
        boolean ord = true; for (int i = 0; i < 9; i++) ord &= all.get(i + 1).id.equals(order.get(i));
        check(ord, "AF-2. đúng 9 nhóm và thứ tự: tìm nhạc, playlist, DJ, gợi ý, album bỏ quên, thử dàn, dọn dẹp, giới thiệu, lời bài hát");
        boolean full = true;
        for (AiFeatures.Feature f : all) full &= !f.titleVi.isEmpty() && !f.titleEn.isEmpty() && f.whatVi.length() > 20 && f.whatEn.length() > 20 && !f.exampleVi.isEmpty() && !f.exampleEn.isEmpty() && !f.sendsVi.isEmpty() && !f.sendsEn.isEmpty() && !f.page.isEmpty();
        check(full, "AF-3. mỗi mục có mô tả, ví dụ, mục dữ liệu gửi đi (cả tiếng Việt và Anh)");
        check(!all.get(0).needsKey && all.get(0).sendsVi.contains("Không gửi"), "AF-4. tìm nhanh cục bộ KHÔNG cần khoá và không gửi gì");
        boolean keys = true; for (int i = 1; i < all.size(); i++) keys &= all.get(i).needsKey;
        check(keys, "AF-5. mọi chức năng AI đều ghi rõ cần khoá API");
        check(AiFeatures.byId("dj").needsConsent && AiFeatures.byId("lyrics").needsConsent && !AiFeatures.byId("info").needsConsent, "AF-6. AI DJ (chạy lặp) và lời bài hát (gửi toàn bộ lời) cần xác nhận lần đầu");
        check(AiFeatures.byId("lyrics").sendsVi.contains("TOÀN BỘ lời") && AiFeatures.byId("lyrics").sendsEn.contains("WHOLE lyrics"), "AF-7. công khai việc gửi toàn bộ lời bài hát");
        check(AiFeatures.byId("cleanup").sendsVi.contains("không ghi vào file nhạc") && AiFeatures.byId("cleanup").whatVi.contains("duyệt"), "AF-8. dọn dẹp: duyệt từng đề xuất, không ghi vào file nhạc");
        boolean noClaim = true;
        for (AiFeatures.Feature f : all) { String s = (f.whatVi + f.whatEn + f.exampleVi + f.exampleEn).toLowerCase(Locale.ROOT); noClaim &= !s.contains("bit-perfect") && !s.contains("cải thiện chất") && !s.contains("improve audio") && !s.contains("improves the sound"); }
        check(noClaim && AiFeatures.NO_AUDIO_VI.contains("KHÔNG cải thiện") && AiFeatures.NO_AUDIO_EN.contains("NOT improve") && AiFeatures.NO_AUDIO_VI.contains("bit-perfect"), "AF-9. không mô tả nào hứa cải thiện âm thanh/bit-perfect; có câu phủ nhận rõ ràng");
        check(AiFeatures.COST_VI.contains("khoá API CỦA BẠN") && AiFeatures.COST_VI.contains("hạn mức") && AiFeatures.COST_VI.contains("tính phí") && AiFeatures.INTRO_VI.contains("tuỳ chọn") && AiFeatures.PRIVACY_VI.contains("KHÔNG bao giờ"), "AF-10. nêu hạn mức/chi phí, AI tuỳ chọn, quyền riêng tư");
    }
}
