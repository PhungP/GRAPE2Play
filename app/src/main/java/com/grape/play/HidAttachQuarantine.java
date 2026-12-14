package com.grape.play;

/**
 * Sau khi một USB DAC vừa được cắm, HID của nó có thể phát phím media "ma" (kẹt hoặc nhấp nháy ngắn) trong vài giây.
 * Trong QUARANTINE_MS sau lần cắm gần nhất, phím media từ USB DAC bị bỏ qua.
 */
public final class HidAttachQuarantine {
    public static final long QUARANTINE_MS = 10_000;
    private long attachedAt = -1;

    public synchronized void mark(long nowMs) { attachedAt = nowMs; }

    public synchronized boolean blocked(long nowMs) {
        return attachedAt >= 0 && nowMs - attachedAt <= QUARANTINE_MS;
    }
}
