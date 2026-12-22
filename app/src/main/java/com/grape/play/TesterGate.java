package com.grape.play;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Cổng "chế độ thử nghiệm": chỉ để ẩn các nút test khỏi người dùng thường, KHÔNG phải biện pháp bảo mật
 * (mã nguồn công khai, mã 6 số dò được). Lưu băm SHA-256 thay vì mã dạng chữ.
 */
public final class TesterGate {
    private TesterGate() {}
    public static final int LENGTH = 6;
    private static final String HASH = "99d8b1673973b76ec5da639a1886d0c1652044f277f643c902913fff20c4a729";

    public static boolean matches(String code) {
        if (code == null || code.length() != LENGTH) return false;
        return HASH.equals(sha256(code));
    }

    static String sha256(String s) {
        try {
            StringBuilder b = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))) b.append(String.format("%02x", x & 255));
            return b.toString();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
