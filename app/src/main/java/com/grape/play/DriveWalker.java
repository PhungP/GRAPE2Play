package com.grape.play;

import java.util.ArrayDeque;
import java.util.ArrayList;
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

    /**
     * Như [walk] nhưng liệt kê tối đa [parallel] thư mục cùng lúc (parallel <= 1 → chạy tuần tự y như [walk]). Ngữ nghĩa lỗi giữ nguyên:
     * lỗi ở thư mục GỐC ném ra; lỗi thư mục khác chỉ bị đếm. [sink] và [progress] được gọi từ nhiều luồng → phải an toàn đa luồng.
     * Thứ tự kết quả không xác định khi song song. Không bao giờ có quá [parallel] lần [Lister.list] đang chạy cùng lúc.
     */
    public static Result walkParallel(Lister lister, String rootId, int maxFolders, int parallel, BooleanSupplier cancelled, BiConsumer<Integer, Integer> progress, Predicate<Item> isAudio, Sink sink) throws Exception {
        if (parallel <= 1) return walk(lister, rootId, maxFolders, cancelled, progress, isAudio, sink);
        final Result r = new Result();
        final Object mon = new Object();
        final HashSet<String> seenFolders = new HashSet<>(), seenFiles = new HashSet<>();
        final ArrayDeque<String[]> stack = new ArrayDeque<>();
        final int[] inFlight = {0};
        final boolean[] stop = {false};
        final Throwable[] fatal = {null};
        stack.addLast(new String[]{rootId, ""}); seenFolders.add(rootId);
        Runnable worker = () -> {
            while (true) {
                String[] cur;
                synchronized (mon) {
                    while (true) {
                        if (stop[0]) return;
                        if (cancelled.getAsBoolean()) { r.cancelled = true; stop[0] = true; mon.notifyAll(); return; }
                        if (r.folders > maxFolders) { r.limitReached = true; stop[0] = true; mon.notifyAll(); return; }
                        if (!stack.isEmpty()) { cur = stack.removeLast(); inFlight[0]++; break; }
                        if (inFlight[0] == 0) { stop[0] = true; mon.notifyAll(); return; }
                        try { mon.wait(200); } catch (InterruptedException e) { stop[0] = true; fatal[0] = e; mon.notifyAll(); return; }
                    }
                }
                List<Item> items = null; Exception err = null;
                try { items = lister.list(cur[0]); } catch (Exception e) { err = e; }
                ArrayList<Object[]> emit = new ArrayList<>();
                int fo, fi;
                synchronized (mon) {
                    if (err != null) {
                        if (cur[0].equals(rootId) && r.folders == 0 && cur[1].isEmpty()) { fatal[0] = err; stop[0] = true; }
                        else r.failed++;
                    } else {
                        r.folders++;
                        for (Item x : items) {
                            if (x.folder) {
                                if (seenFolders.add(x.id)) stack.addLast(new String[]{x.id, cur[1].isEmpty() ? x.name : cur[1] + "/" + x.name});
                                else r.loopsSkipped++;
                            } else if (isAudio.test(x)) {
                                if (seenFiles.add(x.id)) { r.files++; emit.add(new Object[]{x, cur[1]}); } else r.duplicateFiles++;
                            }
                        }
                    }
                    fo = r.folders; fi = r.files;
                }
                try {
                    for (Object[] e : emit) sink.file((Item) e[0], (String) e[1]);
                    if (err == null) progress.accept(fo, fi);
                } catch (Throwable t) { synchronized (mon) { fatal[0] = t; stop[0] = true; } }
                synchronized (mon) { inFlight[0]--; mon.notifyAll(); }
            }
        };
        Thread[] ts = new Thread[parallel];
        for (int i = 0; i < parallel; i++) { ts[i] = new Thread(worker, "DriveWalker-" + i); ts[i].setDaemon(true); ts[i].start(); }
        for (Thread t : ts) t.join();
        if (fatal[0] instanceof Exception) throw (Exception) fatal[0];
        if (fatal[0] instanceof Error) throw (Error) fatal[0];
        if (fatal[0] != null) throw new RuntimeException(fatal[0]);
        return r;
    }
}
