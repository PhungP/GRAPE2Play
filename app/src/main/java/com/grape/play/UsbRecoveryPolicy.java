package com.grape.play;

/**
 * P2.1: quyết định có tự phục hồi DAC (sau khi lần chạy USB trước bị ngắt đột ngột) hay không. Hàm thuần, không phụ thuộc Android → kiểm thử được trên JVM.
 * Nguyên tắc: không bao giờ claim DAC khi đang có nhạc (sẽ cắt tiếng đang phát); xin quyền USB tối đa một lần mỗi tiến trình; thử lại có giới hạn.
 */
public final class UsbRecoveryPolicy {
    public enum Action { NONE, RUN, ASK_PERMISSION, WAIT }
    public static final int MAX_ATTEMPTS = 3;
    private UsbRecoveryPolicy() {}

    public static Action decide(boolean flagPresent, boolean running, boolean devicePresent, boolean hasPermission,
                                boolean musicActive, boolean alreadyAsked, int attempts) {
        if (!flagPresent) return Action.NONE;            // không có gì để phục hồi
        if (attempts >= MAX_ATTEMPTS) return Action.NONE; // bỏ cuộc; cờ giữ nguyên để nút tay vẫn dùng được
        if (running) return Action.WAIT;
        if (!devicePresent) return Action.NONE;           // thử lại khi DAC được cắm
        if (musicActive) return Action.WAIT;
        if (!hasPermission) return alreadyAsked ? Action.WAIT : Action.ASK_PERMISSION;
        return Action.RUN;
    }
}
