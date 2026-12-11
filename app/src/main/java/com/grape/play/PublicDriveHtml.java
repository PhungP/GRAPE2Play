package com.grape.play;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đọc trang "embeddedfolderview" của Google Drive (liệt kê thư mục công khai, không cần đăng nhập/khoá API).
 * Mỗi mục là một khối có id="entry-<id>", tên trong "flip-entry-title", thư mục nếu liên kết chứa "/folders/".
 * Định dạng này do Google quy định và có thể đổi: nếu không đọc được mục nào thì bên gọi báo lỗi rõ ràng thay vì coi là thư mục rỗng.
 */
final class PublicDriveHtml {
    private PublicDriveHtml() {}

    static final class Entry {
        final String id, name; final boolean folder;
        Entry(String id, String name, boolean folder) { this.id = id; this.name = name; this.folder = folder; }
    }

    private static final Pattern ENTRY = Pattern.compile("id=\"entry-([A-Za-z0-9_-]{10,})\"");
    private static final Pattern TITLE = Pattern.compile("flip-entry-title\"[^>]*>([^<]*)<");

    static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'").trim();
    }

    static List<Entry> parse(String html) {
        List<Entry> out = new ArrayList<>();
        if (html == null) return out;
        Matcher m = ENTRY.matcher(html);
        List<int[]> spans = new ArrayList<>(); List<String> ids = new ArrayList<>();
        while (m.find()) { spans.add(new int[] { m.start(), 0 }); ids.add(m.group(1)); }
        for (int i = 0; i < spans.size(); i++) {
            int from = spans.get(i)[0], to = i + 1 < spans.size() ? spans.get(i + 1)[0] : html.length();
            String block = html.substring(from, to);
            Matcher t = TITLE.matcher(block);
            if (!t.find()) continue;
            String name = unescape(t.group(1));
            if (name.isEmpty()) continue;
            boolean folder = block.contains("/folders/") && !block.contains("/file/d/");
            out.add(new Entry(ids.get(i), name, folder));
        }
        return out;
    }
}
