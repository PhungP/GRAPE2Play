package com.grape.play;

/**
 * Phím media từ HID của USB DAC: chỉ một cú bấm NGẮN (DOWN lần đầu, không lặp, rồi UP trong MAX_CLICK_MS) mới được coi là bấm thật.
 * Phím bị kẹt/giữ (DAC báo "đang nhấn" liên tục lúc cắm tai nghe) sinh DOWN lặp rất lâu: không bao giờ thành lệnh Phát/Dừng.
 */
public final class HidKeyGate {
    public static final long MAX_CLICK_MS = 700;
    private long downAt = -1;
    private boolean sawRepeat;

    public synchronized void down(long nowMs, int repeat) {
        if (repeat == 0) { downAt = nowMs; sawRepeat = false; } else sawRepeat = true;
    }

    /** @return true nếu đây là một cú bấm ngắn hợp lệ. */
    public synchronized boolean up(long nowMs) {
        boolean ok = downAt >= 0 && !sawRepeat && nowMs - downAt <= MAX_CLICK_MS;
        downAt = -1; sawRepeat = false;
        return ok;
    }
}
