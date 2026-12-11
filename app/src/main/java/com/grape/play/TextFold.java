package com.grape.play;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/** Chuẩn hoá chữ để so khớp: bỏ dấu tiếng Việt (đ → d), chữ thường, ký tự lạ thành khoảng trắng. Thuần Java, có test. */
final class TextFold {
    private TextFold() {}

    /** "Nguyễn Ánh 9 – Lặng Lẽ Tiếng Dương Cầm" → "nguyen anh 9 lang le tieng duong cam". */
    static String fold(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder(n.length());
        boolean sp = true;
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            int t = Character.getType(c);
            if (t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK || t == Character.ENCLOSING_MARK) continue;
            if (c == 'đ' || c == 'Đ') c = 'd';
            if (Character.isLetterOrDigit(c)) { b.append(Character.toLowerCase(c)); sp = false; }
            else if (!sp) { b.append(' '); sp = true; }
        }
        int e = b.length();
        if (e > 0 && b.charAt(e - 1) == ' ') b.setLength(e - 1);
        return b.toString();
    }

    static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        String f = fold(s);
        if (f.isEmpty()) return out;
        for (String t : f.split(" ")) if (!t.isEmpty()) out.add(t);
        return out;
    }

    /** Tỉ lệ từ của [want] xuất hiện trong [have] (0..1), không phân biệt dấu/hoa thường. want rỗng → 0. */
    static double coverage(String want, String have) {
        List<String> w = tokens(want);
        if (w.isEmpty()) return 0.0;
        List<String> h = tokens(have);
        int hit = 0;
        for (String t : w) if (h.contains(t)) hit++;
        return (double) hit / w.size();
    }
}
