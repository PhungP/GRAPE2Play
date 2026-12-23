package com.grape.play;

import static org.junit.Assert.*;
import static com.grape.play.UsbSessionState.S.*;

import org.junit.Test;

public class UsbSessionStateTests {
    private UsbSessionState happy(long t) {
        UsbSessionState s = new UsbSessionState(t);
        assertTrue(s.to(DEVICE_DETECTED, t)); assertTrue(s.to(USB_PERMISSION_GRANTED, t)); assertTrue(s.to(DESCRIPTORS_PARSED, t));
        assertTrue(s.to(INTERFACE_CLAIMED, t)); assertTrue(s.to(CLOCK_CONFIGURED, t)); assertTrue(s.to(READY, t));
        return s;
    }

    @Test public void fullLifecycle() {
        UsbSessionState s = happy(0);
        assertTrue(s.to(STREAMING, 1000)); assertTrue(s.to(READY, 4000)); assertTrue(s.to(STREAMING, 5000));
        assertTrue(s.to(STOPPING, 9000)); assertTrue(s.to(RELEASED, 9100));
        assertEquals(RELEASED, s.current());
        assertEquals(2000L, s.silentMs(9100));   // READY: 0..1000 và 4000..5000
        assertEquals(3000L + 4000L, s.streamingMs(9100));
    }

    @Test public void cannotSkipStepsOrInitTwice() {
        UsbSessionState s = new UsbSessionState(0);
        assertFalse(s.to(INTERFACE_CLAIMED, 1));            // không nhảy cóc
        assertEquals(DISCONNECTED, s.current());
        UsbSessionState r = happy(0);
        assertFalse(r.to(CLOCK_CONFIGURED, 5));             // khởi tạo lặp khi đã READY là bất hợp lệ
        assertFalse(r.to(INTERFACE_CLAIMED, 5));
        assertEquals(READY, r.current());
    }

    @Test public void errorFromAnywhereThenOnlyStopOrRelease() {
        UsbSessionState s = happy(0);
        assertTrue(s.to(ERROR, 10));
        assertEquals(1, s.errors());
        assertFalse(s.to(STREAMING, 11));
        assertFalse(s.to(READY, 11));
        assertTrue(s.to(STOPPING, 12)); assertTrue(s.to(RELEASED, 13));
        assertTrue(s.to(DEVICE_DETECTED, 20));              // phiên mới sau khi nhả hoàn toàn
    }

    @Test public void silentTimeAccumulatesWhileReadyIsOpen() {
        UsbSessionState s = happy(0);
        assertEquals(30_000L, s.silentMs(30_000));          // READY chưa phát: 30 s DAC vẫn nhận gói im lặng
        assertEquals(0L, s.streamingMs(30_000));
    }
}
