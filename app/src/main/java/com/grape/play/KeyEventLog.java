package com.grape.play;

import java.util.ArrayDeque;
import java.util.Locale;

/**
 * Spike S0d (nhánh thử nghiệm): vòng đệm trong bộ nhớ ghi các phím media/âm lượng đến app, kèm nguồn (deviceId, VID/PID).
 * Chỉ ghi để chẩn đoán; KHÔNG ảnh hưởng xử lý phím. Không lưu tên thiết bị. Tối đa CAP dòng, mất khi tắt app.
 */
public final class KeyEventLog {
    private KeyEventLog() {}
    static final int CAP = 300;
    private static final ArrayDeque<String> BUF = new ArrayDeque<>();
    private static long t0 = -1;
    // Gộp các DOWN lặp liên tiếp cùng nguồn/phím vào một dòng (tránh đẩy mất các dòng đầu khỏi vòng đệm).
    private static String aggId = null; private static int aggFirst, aggLast, aggCount; private static long aggT1, aggT2; private static boolean aggTail = false;

    /** action: 0=DOWN, 1=UP (theo KeyEvent). */
    public static synchronized void record(long uptimeMs, String origin, int deviceId, int vid, int pid,
                                           String key, int action, int repeat, boolean playing) {
        if (t0 < 0) t0 = uptimeMs;
        String id = origin + "|" + deviceId + "|" + vid + "|" + pid + "|" + key;
        if (action == 0 && repeat > 0) {
            if (aggTail && id.equals(aggId)) { BUF.pollLast(); aggLast = repeat; aggCount++; aggT2 = uptimeMs; }
            else { aggId = id; aggFirst = aggLast = repeat; aggCount = 1; aggT1 = aggT2 = uptimeMs; }
            String line = String.format(Locale.US, "+%s..+%s %s dev=%d %04x:%04x %s DOWN-LẶP rep=%d..%d (%d lần) phát=%s",
                    sec(aggT1), sec(aggT2), origin, deviceId, vid & 0xffff, pid & 0xffff, key, aggFirst, aggLast, aggCount, playing ? "có" : "không");
            add(line); aggTail = true; return;
        }
        String line = String.format(Locale.US, "+%s %s dev=%d %04x:%04x %s %s rep=%d phát=%s",
                sec(uptimeMs), origin, deviceId, vid & 0xffff, pid & 0xffff, key,
                action == 0 ? "DOWN" : action == 1 ? "UP" : "A" + action, repeat, playing ? "có" : "không");
        add(line); aggTail = false;
    }

    private static String sec(long uptimeMs) { return String.format(Locale.US, "%d.%03ds", (uptimeMs - t0) / 1000, (uptimeMs - t0) % 1000); }
    private static void add(String line) { if (BUF.size() >= CAP) BUF.pollFirst(); BUF.addLast(line); }

    /** Ghi một dòng sự kiện tự do (S0f): thiết bị âm thanh cắm/rút, playWhenReady đổi + lý do + nơi gọi. */
    public static synchronized void note(long uptimeMs, String text) {
        if (t0 < 0) t0 = uptimeMs;
        add("+" + sec(uptimeMs) + " " + text); aggTail = false;
    }

    public static synchronized String dump() {
        StringBuilder sb = new StringBuilder("GRAPE2Play – nhật ký phím media + lệnh phát (S0d/S0f, trong bộ nhớ)\n");
        sb.append("Số dòng: ").append(BUF.size()).append(" (tối đa ").append(CAP).append(")\n");
        if (BUF.isEmpty()) sb.append("(chưa nhận phím media/âm lượng nào)\n");
        for (String s : BUF) sb.append(s).append('\n');
        return sb.toString();
    }

    public static synchronized void clear() { BUF.clear(); t0 = -1; aggTail = false; aggId = null; }
}
