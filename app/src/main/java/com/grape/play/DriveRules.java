package com.grape.play;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Quy tắc thuần cho Google Drive v3 (truy vấn, shortcut, phân loại lỗi, so khớp cache). Có test. */
public final class DriveRules {
    private DriveRules() {}
    public static final String FOLDER = "application/vnd.google-apps.folder";
    public static final String SHORTCUT = "application/vnd.google-apps.shortcut";
    /** Mã thư mục ảo ở bước chọn nguồn. */
    public static final String SHARED_WITH_ME = "sharedWithMe", SHARED_DRIVES = "drives", DRIVE_PREFIX = "sd:";

    /** Truy vấn q cho con trực tiếp của một thư mục ("" hoặc "root" = My Drive; SHARED_WITH_ME = mục được chia sẻ trực tiếp). */
    public static String childrenQuery(String folderId) {
        if (SHARED_WITH_ME.equals(folderId)) return "sharedWithMe=true and trashed=false";
        String id = folderId.startsWith(DRIVE_PREFIX) ? folderId.substring(DRIVE_PREFIX.length()) : folderId;
        return "'" + (id.isEmpty() ? "root" : id.replace("\\", "\\\\").replace("'", "\\'")) + "' in parents and trashed=false";
    }
    /** Tham số thêm cho thư mục gốc của một Shared Drive ("sd:<driveId>"); rỗng cho trường hợp khác. */
    public static String corporaParams(String folderId) {
        return folderId.startsWith(DRIVE_PREFIX) ? "&corpora=drive&driveId=" + folderId.substring(DRIVE_PREFIX.length()) : "";
    }

    /** Kết quả phân giải shortcut: id/loại của ĐÍCH. null nếu shortcut hỏng (không có đích — đã xoá hoặc mất quyền). */
    public static final class Target { public final String id, mime; public final boolean folder; Target(String id, String mime) { this.id = id; this.mime = mime; this.folder = FOLDER.equals(mime); } }
    public static boolean isShortcut(String mime) { return SHORTCUT.equals(mime); }
    public static Target resolveShortcut(String targetId, String targetMime) {
        if (targetId == null || targetId.isEmpty()) return null;
        return new Target(targetId, targetMime == null ? "" : targetMime);
    }

    /** OneDrive: mục trong OneDrive của người khác có mã "<driveId>|<itemId>". Trả {driveId, itemId}; null nếu là mục của chính mình. */
    public static String[] oneDriveShared(String id) {
        if (id == null) return null;
        int bar = id.indexOf('|');
        if (bar <= 0 || bar == id.length() - 1) return null;
        return new String[]{id.substring(0, bar), id.substring(bar + 1)};
    }
    /** Một nguồn đám mây có thể có NHIỀU thư mục gốc (vd. thư mục nhạc trong Drive của tôi + thư mục được chia sẻ): lưu ghép bằng xuống dòng. */
    public static java.util.List<String> splitRoots(String joined) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (joined == null) return out;
        for (String x : joined.split("\n", -1)) if (!out.contains(x)) out.add(x);
        return out;
    }
    public static String joinRoots(java.util.List<String> roots) { return String.join("\n", roots); }
    /** Nhãn hiển thị các đường dẫn đã chọn ("/" = toàn bộ). */
    public static String displayPaths(String joinedPaths) { return joinedPaths == null ? "" : joinedPaths.replace("\n", " · "); }

    public static String oneDriveSharedId(String driveId, String itemId) { return driveId + "|" + itemId; }

    /** Dùng lại thẻ đã cache? Chưa biết (0/0) ở một trong hai phía → dùng lại (tương thích cache cũ và OneDrive); biết cả hai thì phải khớp. */
    public static boolean reuse(long oldSize, long oldMtime, long newSize, long newMtime) {
        if ((oldSize == 0 && oldMtime == 0) || (newSize == 0 && newMtime == 0)) return true;
        return oldSize == newSize && oldMtime == newMtime;
    }

    public enum Kind { AUTH, RATE_LIMIT, DOWNLOAD_QUOTA, ABUSIVE, NO_PERMISSION, NOT_FOUND, SERVER, OTHER }
    private static final Pattern REASON = Pattern.compile("\"reason\"\\s*:\\s*\"([^\"]+)\"");
    public static String reason(String body) { if (body == null) return ""; Matcher m = REASON.matcher(body); return m.find() ? m.group(1) : ""; }

    public static Kind classify(int http, String body) {
        String r = reason(body);
        if (http == 401) return Kind.AUTH;
        if (http == 404) return Kind.NOT_FOUND;
        if (http == 429 || r.equals("rateLimitExceeded") || r.equals("userRateLimitExceeded")) return Kind.RATE_LIMIT;
        if (http >= 500) return Kind.SERVER;
        if (r.equals("downloadQuotaExceeded")) return Kind.DOWNLOAD_QUOTA;
        if (r.equals("cannotDownloadAbusiveFile")) return Kind.ABUSIVE;
        if (http == 403) return Kind.NO_PERMISSION;
        return Kind.OTHER;
    }
    /** Có nên thử lại (sau khi chờ)? 401 được xử lý riêng (làm mới token rồi thử lại). */
    public static boolean retryable(Kind k) { return k == Kind.RATE_LIMIT || k == Kind.SERVER || k == Kind.AUTH; }
}
