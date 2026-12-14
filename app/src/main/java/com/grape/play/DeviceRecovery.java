package com.grape.play;

/**
 * Giới hạn số lần app TỰ nạp lại bộ phát khi thiết bị âm thanh được cắm/rút sau một lỗi phát.
 * Dongle chập chờn sinh nhiều cặp thêm/rút liên tiếp: không được lặp vô hạn. Đặt lại khi phát ổn định hoặc người dùng tự bấm Phát.
 */
public final class DeviceRecovery {
    public static final int MAX = 3;
    private int used;

    /** @return true nếu còn được phép tự khôi phục lần này (và tính một lần). */
    public synchronized boolean take() {
        if (used >= MAX) return false;
        used++;
        return true;
    }

    public synchronized void reset() { used = 0; }

    public synchronized int used() { return used; }
}
