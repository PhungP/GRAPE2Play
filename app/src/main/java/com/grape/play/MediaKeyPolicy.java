package com.grape.play;

/**
 * Phím media tự lặp (giữ phím, hoặc thiết bị HID của DAC/tai nghe báo phím bị kẹt) KHÔNG được coi là nhiều lần bấm:
 * mỗi lần lặp mà đảo Phát/Dừng thì âm thanh chập chờn và không điều khiển được. Chỉ lần nhấn đầu (repeatCount == 0) có tác dụng.
 */
public final class MediaKeyPolicy {
    private MediaKeyPolicy() {}
    public static boolean accept(int repeatCount) { return repeatCount == 0; }
}
