package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class UsbClockProbeTests {
    private static byte[] h(String s) { s = s.replace(" ", ""); byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }

    @Test public void findsUac2Clocks() {
        String dev = "12 01 00 02 ef 02 01 40 cb 06 94 15 00 00 00 00 00 01";
        String ac = "09 04 00 00 00 01 01 00 20" + " 09 24 01 00 02 08 00 00 00"
                + " 08 24 0a 09 01 07 00 00" + " 08 24 0a 0a 01 07 00 00";
        int[] r = UsbClockProbe.findClocks(h(dev + " " + ac));
        assertArrayEquals(new int[]{0, 9, 10}, r);
        assertEquals(0x0901, UsbClockProbe.wIndex(9, 1));
        assertEquals(0x0100, UsbClockProbe.wValue());
    }

    @Test public void uac1HasNoClocks() {
        String dev = "12 01 00 02 00 00 00 40 34 12 78 56 00 01 00 00 00 01";
        String ac = "09 04 00 00 00 01 01 00 00" + " 09 24 01 00 01 09 00 01 01";
        assertEquals(0, UsbClockProbe.findClocks(h(dev + " " + ac)).length);
        assertEquals(0, UsbClockProbe.findClocks(null).length);
    }

    @Test public void rangeParsing() {
        // 2 subrange: 44100 và 48000-96000 bước 4000
        String r = "02 00" + " 44 ac 00 00 44 ac 00 00 00 00 00 00" + " 80 bb 00 00 00 77 01 00 a0 0f 00 00";
        String s = UsbClockProbe.summarizeRange(h(r));
        assertTrue(s, s.contains("2 subrange"));
        assertTrue(s, s.contains("44100 Hz"));
        assertTrue(s, s.contains("48000-96000 Hz (bước 4000)"));
        assertEquals("48000 Hz", UsbClockProbe.summarizeCur(h("80 bb 00 00")));
        assertTrue(UsbClockProbe.summarizeRange(h("02 00 44")).contains("cắt"));
        assertEquals(-1, UsbClockProbe.rangeCount(null));
    }

    @Test public void findsFeatureUnits() {
        String dev = "12 01 00 02 ef 02 01 40 cb 06 94 15 00 00 00 00 00 01";
        String ac = "09 04 00 00 00 01 01 00 20" + " 09 24 01 00 02 08 00 00 00"
                + " 08 24 0a 09 01 07 00 00" + " 0a 24 06 02 01 03 00 00 00 00" + " 0a 24 06 05 04 03 00 00 00 00";
        int[][] r = UsbClockProbe.featureUnits(h(dev + " " + ac));
        assertEquals(2, r.length);
        assertArrayEquals(new int[]{2, 1}, r[0]);
        assertArrayEquals(new int[]{5, 4}, r[1]);
        assertEquals(0, UsbClockProbe.featureUnits(null).length);
    }

    @Test public void volumeMayBeDeclaredPerChannelOnly() {
        // Feature Unit id=2: master chỉ mute (0x03), kênh 1 và 2 có volume (0x0C)
        byte[] fu = h("12 24 06 02 01 03 00 00 00 0c 00 00 00 0c 00 00 00 00");
        org.junit.Assert.assertArrayEquals(new int[]{1, 2}, UsbClockProbe.volumeChannels(fu, 2));
        assertEquals(0, UsbClockProbe.volumeChannels(fu, 5).length);
        String dev = "12 01 00 02 00 00 00 40 34 12 78 56 00 01 00 00 00 01";
        String head = "09 04 00 00 00 01 01 20 00 09 24 01 00 02 08 3c 00 00";   // AC interface + header UAC2
        String text = UsbDescParser.summarize(h(dev + " " + head + " 12 24 06 02 01 03 00 00 00 0c 00 00 00 0c 00 00 00 00"));
        assertTrue(text, text.contains("kênh 1: mute: không, volume: có"));
    }

    @Test public void decodesVolumeInDecibels() {
        assertEquals("-15.00 dB", UsbClockProbe.volumeDb(h("00 f1"), 0));
        assertEquals("-inf", UsbClockProbe.volumeDb(h("00 80"), 0));
        assertEquals("-64.00 dB .. 0.00 dB bước 0.50 dB", UsbClockProbe.volumeRange(h("01 00 00 c0 00 00 80 00"), 8));
        assertEquals("không đọc được", UsbClockProbe.volumeRange(h("01 00"), -1));
    }
}
