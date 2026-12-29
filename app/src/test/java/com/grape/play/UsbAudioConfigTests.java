package com.grape.play;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import org.junit.Test;

public class UsbAudioConfigTests {
    private static void d(ByteArrayOutputStream o, int type, int... body) { o.write(body.length + 2); o.write(type); for (int b : body) o.write(b); }
    private static void itf(ByteArrayOutputStream o, int num, int alt, int sub) { d(o, 0x04, num, alt, 0, 1, sub, 0x20, 0); }
    private static void format(ByteArrayOutputStream o, int terminal, int subslot, int bits) {
        d(o, 0x24, 0x01, terminal, 0, 1, 1, 0, 0, 0, 2, 3, 0, 0, 0, 0);   // AS_GENERAL: PCM, 2 kênh
        d(o, 0x24, 0x02, 1, subslot, bits);
    }
    private static void ep(ByteArrayOutputStream o, int addr, int attr, int max, int interval) { d(o, 0x05, addr, attr, max & 255, max >> 8, interval); }

    private static void control(ByteArrayOutputStream o, int clockOfTerminal) {
        itf(o, 0, 0, 1);
        d(o, 0x24, 0x01, 0, 2, 0, 0, 0, 0);                                    // header UAC2
        d(o, 0x24, 0x0a, 9, 3, 7, 0, 0);                                       // clock source 9
        d(o, 0x24, 0x02, 1, 1, 1, 0, clockOfTerminal, 2, 3, 0, 0, 0, 0, 0, 0, 0); // input terminal 1 (17 byte theo UAC2)
        d(o, 0x24, 0x06, 2, 1, 0, 0, 0, 0);                                    // feature unit 2 <- terminal 1
    }

    /** Giống CX31993: đồng bộ, không phản hồi. */
    @Test public void synchronousDac() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        control(o, 9);
        itf(o, 1, 0, 2);
        itf(o, 1, 1, 2); format(o, 1, 2, 16); ep(o, 0x01, 0x0d, 192, 1);
        itf(o, 1, 2, 2); format(o, 1, 3, 24); ep(o, 0x01, 0x0d, 288, 1);
        UsbAudioConfig.Config c = UsbAudioConfig.parse(o.toByteArray());
        assertEquals(0, c.acIf);
        UsbAudioConfig.Alt a = c.alt(3);
        assertEquals(2, a.alt); assertEquals(1, a.asIf); assertEquals(1, a.endpoint); assertEquals(288, a.maxPacket); assertEquals(0, a.fbEndpoint);
        assertEquals(9, c.clockOf(a)); assertTrue(c.isClockSource(9)); assertNull(c.selectorPins(9)); assertEquals(2, c.featureOf(a));
    }

    @Test public void asyncDacWithFeedbackAndClockSelector() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        control(o, 40);
        d(o, 0x24, 0x0a, 10, 1, 7, 0, 0);
        d(o, 0x24, 0x0b, 40, 2, 9, 10, 3, 0);                                  // selector 40: clock 9, 10
        itf(o, 2, 1, 2); format(o, 1, 3, 24); ep(o, 0x02, 0x05, 294, 1); ep(o, 0x82, 0x11, 4, 4);
        UsbAudioConfig.Config c = UsbAudioConfig.parse(o.toByteArray());
        UsbAudioConfig.Alt a = c.alt(3);
        assertEquals(2, a.asIf); assertEquals(0x82, a.fbEndpoint); assertNull(c.alt(2));
        assertArrayEquals(new int[]{9, 10}, c.selectorPins(c.clockOf(a)));
    }

    @Test public void rejectsWhatThePathCannotPlay() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        control(o, 9);
        itf(o, 1, 1, 2); format(o, 1, 3, 24); ep(o, 0x01, 0x05, 294, 1);       // bất đồng bộ, không có phản hồi
        itf(o, 1, 2, 2); format(o, 1, 4, 24); ep(o, 0x01, 0x0d, 392, 1);       // 24-bit trong khung 4 byte
        itf(o, 1, 3, 2); format(o, 1, 2, 16); ep(o, 0x01, 0x0d, 192, 4);       // 1 gói mỗi 1 ms
        UsbAudioConfig.Config c = UsbAudioConfig.parse(o.toByteArray());
        assertNull(c.alt(2)); assertNull(c.alt(3));
        assertNull(UsbAudioConfig.parse(new byte[]{9, 4, 0, 0, 0, 1, 1, 0, 0}));   // không phải UAC2
        assertNull(UsbAudioConfig.parse(new byte[]{50, 4, 0}));
    }
}
