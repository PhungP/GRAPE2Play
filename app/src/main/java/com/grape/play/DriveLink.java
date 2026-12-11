package com.grape.play;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Nhận diện link thư mục Google Drive được chia sẻ công khai ("bất kỳ ai có đường liên kết"). Thuần Java, có test. */
final class DriveLink {
    private DriveLink() {}

    private static final Pattern FOLDER = Pattern.compile("drive\\.google\\.com/(?:drive/(?:u/\\d+/)?folders/|folderview\\?(?:[^\\s]*&)?id=|open\\?(?:[^\\s]*&)?id=|embeddedfolderview\\?(?:[^\\s]*&)?id=)([A-Za-z0-9_-]{10,})");
    private static final Pattern FILE = Pattern.compile("drive\\.google\\.com/(?:file/d/|uc\\?(?:[^\\s]*&)?id=)([A-Za-z0-9_-]{10,})");
    private static final Pattern BARE = Pattern.compile("^[A-Za-z0-9_-]{20,}$");

    /** Mọi id thư mục trong văn bản dán vào (mỗi dòng/khoảng trắng một link, hoặc id trần dài ≥ 20 ký tự). Không trùng, giữ thứ tự. */
    static List<String> folderIds(String text) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        if (text == null) return new ArrayList<>();
        for (String part : text.split("[\\s,;]+")) {
            if (part.isEmpty()) continue;
            Matcher m = FOLDER.matcher(part);
            if (m.find()) { ids.add(m.group(1)); continue; }
            if (!part.contains("/") && !part.contains(".") && BARE.matcher(part).matches()) ids.add(part);
        }
        return new ArrayList<>(ids);
    }

    /** True nếu có link tới FILE (không phải thư mục): để báo người dùng dán link thư mục. */
    static boolean hasFileLink(String text) {
        return text != null && FILE.matcher(text).find() && folderIds(text).isEmpty();
    }

    static String url(String folderId) { return "https://drive.google.com/drive/folders/" + folderId; }
}
