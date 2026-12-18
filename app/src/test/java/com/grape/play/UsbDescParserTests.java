package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class UsbDescParserTests {
    private static byte[] h(String s) { s = s.replace(" ", ""); byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }

    @Test public void uac1Streaming() {
        String dev = "12 01 00 02 00 00 00 40 34 12 78 56 00 01 00 00 00 01";
        String ac = "09 04 00 00 00 01 01 00 00" + " 09 24 01 00 01 09 00 01 01";
        String as = "09 04 01 01 01 01 02 00 00"
                + " 07 24 01 01 01 01 00"
                + " 0e 24 02 01 02 03 18 02 80 bb 00 00 77 01"
                + " 09 05 01 09 c8 00 01 00 00";
        String s = UsbDescParser.summarize(h(dev + " " + ac + " " + as));
        assertTrue(s, s.contains("UAC1"));
        assertTrue(s, s.contains("VID=1234 PID=5678"));
        assertTrue(s, s.contains("bitResolution=24"));
        assertTrue(s, s.contains("48000 96000".substring(0, 5)));
        assertTrue(s, s.contains("isochronous"));
        assertTrue(s, s.contains("sync=adaptive"));
    }

    @Test public void shortAndCorruptAreSafe() {
        assertTrue(UsbDescParser.summarize(null).contains("quá ngắn"));
        assertTrue(UsbDescParser.summarize(new byte[5]).contains("quá ngắn"));
        byte[] d = h("12 01 00 02 00 00 00 40 34 12 78 56 00 01 00 00 00 01 ff 04 00");
        assertNotNull(UsbDescParser.summarize(d));
    }

    @Test public void uac2ClockHidAndIad() {
        String dev = "12 01 00 02 ef 02 01 40 cb 06 94 15 00 00 00 00 00 01";
        String iad = "08 0b 00 02 01 00 20 00";
        String ac = "09 04 00 00 00 01 01 00 20"
                + " 09 24 01 00 02 08 00 00 00"
                + " 08 24 0a 05 01 05 00 00"
                + " 0a 24 06 02 01 0f 00 00 00 00";
        String hid = "09 04 03 00 01 03 00 00 00 " + "09 21 11 01 00 01 22 34 00 " + "07 05 83 03 04 00 0a";
        String s = UsbDescParser.summarize(h(dev + " " + iad + " " + ac + " " + hid));
        assertTrue(s, s.contains("UAC2"));
        assertTrue(s, s.contains("IAD:"));
        assertTrue(s, s.contains("Clock source id=5: internal fixed"));
        assertTrue(s, s.contains("chỉ đọc"));
        assertTrue(s, s.contains("Feature unit id=2"));
        assertTrue(s, s.contains("HID (class=3"));
        assertTrue(s, s.contains("độ dài report descriptor=52"));
        assertTrue(s, s.contains("interrupt"));
    }
}
