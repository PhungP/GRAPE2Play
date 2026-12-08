package com.grape.play;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Duyệt cây thư mục đám mây (không đệ quy) an toàn: chống vòng lặp (shortcut trỏ về thư mục đã duyệt), loại file trùng id
 * (file xuất hiện cả ở "Được chia sẻ với tôi" lẫn trong thư mục cha), giới hạn số thư mục. Thuần Java, có test.
 * Hành vi lỗi giữ như cũ: lỗi ở thư mục ĐẦU TIÊN được ném ra; lỗi ở thư mục sau chỉ bị đếm và bỏ qua thư mục đó.
 */
public final class DriveWalker {
    private DriveWalker() {}

    /** Một mục đã được phân giải: shortcut đã đổi thành id/loại của ĐÍCH. */
    public static final class Item {
        public final String id, name, mime; public final boolean folder; public final long size, mtime;
        public Item(String id, String name, boolean folder, String mime, long size, long mtime) { this.id = id; this.name = name; this.folder = folder; this.mime = mime == null ? "" : mime; this.size = size; this.mtime = mtime; }
    }
    public interface Lister { List<Item> list(String folderId) throws Exception; }
    public interface Sink { void file(Item it, String dir); }

    public static final class Result {
        public int folders, files, failed, duplicateFiles, loopsSkipped; public boolean limitReached, cancelled;
    }

    public static Result walk(Lister lister, String rootId, int maxFolders, BooleanSupplier cancelled, BiConsumer<Integer, Integer> progress, Predicate<Item> isAudio, Sink sink) throws Exception {
        Result r = new Result();
        HashSet<String> seenFolders = new HashSet<>(), seenFiles = new HashSet<>();
        ArrayDeque<String[]> stack = new ArrayDeque<>();
        stack.addLast(new String[]{rootId, ""}); seenFolders.add(rootId);
        while (!stack.isEmpty()) {
            if (cancelled.getAsBoolean()) { r.cancelled = true; break; }
            if (r.folders > maxFolders) { r.limitReached = true; break; }
            String[] cur = stack.removeLast();
            List<Item> items;
            try { items = lister.list(cur[0]); } catch (Exception e) { if (r.folders == 0) throw e; r.failed++; continue; }
            r.folders++;
            for (Item x : items) {
                if (x.folder) {
                    if (seenFolders.add(x.id)) stack.addLast(new String[]{x.id, cur[1].isEmpty() ? x.name : cur[1] + "/" + x.name});
                    else r.loopsSkipped++;
                } else if (isAudio.test(x)) {
                    if (seenFiles.add(x.id)) { r.files++; sink.file(x, cur[1]); } else r.duplicateFiles++;
                }
            }
            progress.accept(r.folders, r.files);
        }
        return r;
    }
}
