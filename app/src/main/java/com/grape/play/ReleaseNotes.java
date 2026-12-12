package com.grape.play;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ghi chú phát hành song ngữ: phần trước dòng đánh dấu (&lt;!-- EN --&gt;, "--- EN ---" hoặc tiêu đề "English") là tiếng Việt, phần sau là English.
 * Bản chỉ có tiếng Việt vẫn hiện nguyên văn (kèm một dòng báo khi giao diện là English). Thuần Java để test được.
 */
final class ReleaseNotes {
    private ReleaseNotes() {}
    private static final Pattern MARK = Pattern.compile("(?im)^\\s*(?:<!--\\s*EN\\s*-->|-{2,}\\s*EN\\s*-{2,}|#{1,3}\\s*English\\s*)$");
    static final String VI_ONLY = "(These release notes are available in Vietnamese only.)";

    static String pick(String body, boolean en) {
        if (body == null) return "";
        Matcher m = MARK.matcher(body);
        if (!m.find()) return (en && !body.trim().isEmpty()) ? VI_ONLY + "\n" + body : body;
        String vi = body.substring(0, m.start()).trim(), eng = body.substring(m.end()).trim();
        if (en) return eng.isEmpty() ? vi : eng;
        return vi.isEmpty() ? eng : vi;
    }
}
