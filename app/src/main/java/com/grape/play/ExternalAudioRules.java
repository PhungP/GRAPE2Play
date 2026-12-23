package com.grape.play;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Quy tắc thuần (test được trên JVM) cho file âm thanh mở từ ứng dụng khác. */
public final class ExternalAudioRules {
    private ExternalAudioRules() {}
    public static final int MAX_FILES = 500;

    /** Đúng tập đuôi file mà thư viện/bộ phát đang hỗ trợ ([AUDIO_EXTS]). AIFF không có trong danh sách vì bộ phát không giải mã được. */
    private static final List<String> EXTS = Arrays.asList("mp3", "flac", "wav", "m4a", "aac", "ogg", "oga", "opus", "dsf", "dff");

    /** Đuôi file suy từ tên hiển thị, nếu không có thì từ MIME; null = không hỗ trợ. */
    public static String extOf(String name, String mime) {
        String n = name == null ? "" : name;
        int dot = n.lastIndexOf('.');
        String e = dot >= 0 ? n.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        if (EXTS.contains(e)) return e;
        // Tên có đuôi âm thanh/đuôi khác rõ ràng (aiff, txt, mp4…) → không đoán theo MIME
        if (!e.isEmpty() && e.length() <= 4 && e.matches("[a-z0-9]*[a-z][a-z0-9]*")) return null;
        return fromMime(mime);
    }

    static String fromMime(String mime) {
        if (mime == null) return null;
        switch (mime.toLowerCase(Locale.ROOT)) {
            case "audio/flac": case "audio/x-flac": return "flac";
            case "audio/wav": case "audio/x-wav": case "audio/wave": case "audio/vnd.wave": return "wav";
            case "audio/mpeg": case "audio/mp3": return "mp3";
            case "audio/mp4": case "audio/m4a": case "audio/x-m4a": return "m4a";
            case "audio/aac": case "audio/aac-adts": return "aac";
            case "audio/ogg": case "application/ogg": return "ogg";
            case "audio/opus": return "opus";
            case "audio/dsf": case "audio/x-dsf": return "dsf";
            case "audio/dff": case "audio/x-dff": return "dff";
            default: return null;
        }
    }

    /** Không nhận URI trỏ vào dữ liệu riêng của chính app (ứng dụng khác gửi vào để dò/đẩy file của ta). */
    public static boolean isOwnData(String scheme, String authority, String path, String pkg) {
        if ("content".equals(scheme)) return authority != null && (authority.equals(pkg) || authority.startsWith(pkg + "."));
        if ("file".equals(scheme)) {
            if (path == null) return true;
            String p = normalize(path);
            return (p.startsWith("/data/") && (p.contains("/" + pkg + "/") || p.endsWith("/" + pkg))) || p.startsWith("/proc/");
        }
        return false;
    }

    static String normalize(String path) {
        java.util.ArrayDeque<String> out = new java.util.ArrayDeque<>();
        for (String s : path.split("/")) {
            if (s.isEmpty() || s.equals(".")) continue;
            if (s.equals("..")) out.pollLast(); else out.addLast(s);
        }
        return "/" + String.join("/", out);
    }

    /** Chỉ số bài đầu tiên của [wanted] đã có trong hàng đợi, -1 nếu chưa có (mở lại file đang trong danh sách thì không chèn trùng). */
    public static int alreadyQueued(List<String> queuePaths, List<String> wanted) {
        if (wanted.isEmpty() || !queuePaths.containsAll(wanted)) return -1;
        return queuePaths.indexOf(wanted.get(0));
    }
}
