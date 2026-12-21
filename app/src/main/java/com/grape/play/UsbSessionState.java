package com.grape.play;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Máy trạng thái thuần (không phụ thuộc Android) cho vòng đời một phiên USB độc quyền P2.2. Mục đích: ghi log từng giai đoạn
 * khởi tạo/phát/dừng và phát hiện thứ tự bất hợp lệ (vd khởi tạo lặp), để báo cáo nóng thiết bị có dấu vết rõ. KHÔNG điều khiển phần cứng.
 * Lỗi luôn được phép từ mọi trạng thái; sau ERROR chỉ đi tiếp tới STOPPING hoặc RELEASED.
 */
public final class UsbSessionState {
    public enum S { DISCONNECTED, DEVICE_DETECTED, USB_PERMISSION_GRANTED, DESCRIPTORS_PARSED, INTERFACE_CLAIMED, CLOCK_CONFIGURED, READY, STREAMING, STOPPING, RELEASED, ERROR }

    private static final Map<S, Set<S>> NEXT = new EnumMap<>(S.class);
    static {
        NEXT.put(S.DISCONNECTED, EnumSet.of(S.DEVICE_DETECTED));
        NEXT.put(S.DEVICE_DETECTED, EnumSet.of(S.USB_PERMISSION_GRANTED, S.DISCONNECTED));
        NEXT.put(S.USB_PERMISSION_GRANTED, EnumSet.of(S.DESCRIPTORS_PARSED, S.STOPPING));
        NEXT.put(S.DESCRIPTORS_PARSED, EnumSet.of(S.INTERFACE_CLAIMED, S.STOPPING));
        NEXT.put(S.INTERFACE_CLAIMED, EnumSet.of(S.CLOCK_CONFIGURED, S.STOPPING));
        NEXT.put(S.CLOCK_CONFIGURED, EnumSet.of(S.READY, S.STOPPING));
        NEXT.put(S.READY, EnumSet.of(S.STREAMING, S.STOPPING));
        NEXT.put(S.STREAMING, EnumSet.of(S.READY, S.STOPPING));      // READY = đang giữ im lặng (tạm dừng) nhưng luồng URB vẫn chạy
        NEXT.put(S.STOPPING, EnumSet.of(S.RELEASED));
        NEXT.put(S.RELEASED, EnumSet.of(S.DEVICE_DETECTED, S.DISCONNECTED));
        NEXT.put(S.ERROR, EnumSet.of(S.STOPPING, S.RELEASED));
    }

    private S cur = S.DISCONNECTED;
    private long sinceMs;
    private long silentMs, streamingMs;   // cộng dồn thời gian ở READY (im lặng nhưng DAC vẫn nhận gói) và STREAMING
    private int errors;

    public UsbSessionState(long nowMs) { sinceMs = nowMs; }

    public synchronized S current() { return cur; }
    public synchronized int errors() { return errors; }
    public synchronized long silentMs(long nowMs) { return silentMs + (cur == S.READY ? nowMs - sinceMs : 0); }
    public synchronized long streamingMs(long nowMs) { return streamingMs + (cur == S.STREAMING ? nowMs - sinceMs : 0); }

    /** Chuyển trạng thái. Trả true nếu hợp lệ. Bất hợp lệ: vẫn không đổi trạng thái (trừ khi [to]==ERROR) và trả false. */
    public synchronized boolean to(S next, long nowMs) {
        if (next == cur) return true;
        if (next != S.ERROR && !NEXT.get(cur).contains(next)) return false;
        if (cur == S.READY) silentMs += nowMs - sinceMs;
        if (cur == S.STREAMING) streamingMs += nowMs - sinceMs;
        if (next == S.ERROR) errors++;
        cur = next; sinceMs = nowMs;
        return true;
    }
}
