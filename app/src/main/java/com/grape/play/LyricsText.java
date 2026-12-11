package com.grape.play;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Làm sạch lời bài hát (bỏ nhãn thời gian LRC, thẻ [ar:], dòng trống thừa) và dựng bản xem trước. Thuần Java, có test. */
final class LyricsText {
    private LyricsText() {}

    private static final Pattern TAG = Pattern.compile("\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?]");
    private static final Pattern META = Pattern.compile("^\\[[A-Za-z]+:.*]$");
    private static final Pattern BLANKS = Pattern.compile("\n{3,}");

    static String clean(String raw) {
        if (raw == null) return "";
        StringBuilder b = new StringBuilder();
        for (String line : raw.replace("\r", "").split("\n", -1)) {
            if (META.matcher(line.trim()).matches()) continue;
            b.append(TAG.matcher(line).replaceAll("").trim()).append('\n');
        }
        return BLANKS.matcher(b.toString()).replaceAll("\n\n").trim();
    }

    /** Vài dòng đầu có nội dung (để người dùng kiểm tra trước khi xác nhận). */
    static String preview(String text, int lines) {
        List<String> out = new ArrayList<>();
        for (String l : clean(text).split("\n")) {
            if (l.trim().isEmpty()) continue;
            out.add(l.trim());
            if (out.size() >= lines) break;
        }
        return String.join("\n", out);
    }

    static int lineCount(String text) {
        int n = 0;
        for (String l : clean(text).split("\n")) if (!l.trim().isEmpty()) n++;
        return n;
    }

    /** Thời lượng gần khớp (±[tolSec] giây) hay không; một trong hai chưa biết (≤ 0) thì coi là khớp. */
    static boolean durationClose(long wantMs, double gotSec, int tolSec) {
        if (wantMs <= 0 || gotSec <= 0) return true;
        return Math.abs(wantMs / 1000.0 - gotSec) <= tolSec;
    }
}
