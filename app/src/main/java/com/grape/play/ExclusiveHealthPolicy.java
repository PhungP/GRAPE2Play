package com.grape.play;

import java.util.ArrayDeque;

/**
 * P2.5: quyết định khi nào đường USB độc quyền phải tự lùi về AudioTrack vì luồng không ổn định.
 * Thuần Java (có test). Đếm trong cửa sổ trượt: [STALLS] lần khựng >= 300 ms (P2.6; ngưỡng ở native) hoặc [UNDERRUNS] đợt underrun trong [WINDOW_MS].
 * Một lần khựng đơn lẻ (máy chậm, chuyển app) KHÔNG đủ để lùi.
 */
public final class ExclusiveHealthPolicy {
    public static final long WINDOW_MS = 10 * 60_000L;
    public static final int STALLS = 3, UNDERRUNS = 5;
    private final ArrayDeque<Long> stalls = new ArrayDeque<>(), unders = new ArrayDeque<>();

    private static void trim(ArrayDeque<Long> q, long now) { while (!q.isEmpty() && now - q.peekFirst() > WINDOW_MS) q.removeFirst(); }

    /** Ghi một lần khựng; trả true nếu giờ phải lùi về AudioTrack. */
    public synchronized boolean onStall(long nowMs) { stalls.addLast(nowMs); return check(nowMs); }
    /** Ghi [events] đợt underrun mới; trả true nếu giờ phải lùi. */
    public synchronized boolean onUnderrun(long nowMs, int events) { for (int i = 0; i < events; i++) unders.addLast(nowMs); return check(nowMs); }
    public synchronized void reset() { stalls.clear(); unders.clear(); }

    private boolean check(long now) { trim(stalls, now); trim(unders, now); return stalls.size() >= STALLS || unders.size() >= UNDERRUNS; }
}
