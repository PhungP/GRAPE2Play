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

    /** action: 0=DOWN, 1=UP (theo KeyEvent). */
    public static synchronized void record(long uptimeMs, String origin, int deviceId, int vid, int pid,
                                           String key, int action, int repeat, boolean playing) {
        if (t0 < 0) t0 = uptimeMs;
        String line = String.format(Locale.US, "+%d.%03ds %s dev=%d %04x:%04x %s %s rep=%d phát=%s",
                (uptimeMs - t0) / 1000, (uptimeMs - t0) % 1000, origin, deviceId, vid & 0xffff, pid & 0xffff, key,
                action == 0 ? "DOWN" : action == 1 ? "UP" : "A" + action, repeat, playing ? "có" : "không");
        if (BUF.size() >= CAP) BUF.pollFirst();
        BUF.addLast(line);
    }

    /** Ghi một dòng sự kiện tự do (S0f): thiết bị âm thanh cắm/rút, playWhenReady đổi + lý do + nơi gọi. */
    public static synchronized void note(long uptimeMs, String text) {
        if (t0 < 0) t0 = uptimeMs;
        String line = String.format(Locale.US, "+%d.%03ds %s", (uptimeMs - t0) / 1000, (uptimeMs - t0) % 1000, text);
        if (BUF.size() >= CAP) BUF.pollFirst();
        BUF.addLast(line);
    }

    public static synchronized String dump() {
        StringBuilder sb = new StringBuilder("GRAPE2Play – nhật ký phím media + lệnh phát (S0d/S0f, trong bộ nhớ)\n");
        sb.append("Số dòng: ").append(BUF.size()).append(" (tối đa ").append(CAP).append(")\n");
        if (BUF.isEmpty()) sb.append("(chưa nhận phím media/âm lượng nào)\n");
        for (String s : BUF) sb.append(s).append('\n');
        return sb.toString();
    }

    public static synchronized void clear() { BUF.clear(); t0 = -1; }
}
