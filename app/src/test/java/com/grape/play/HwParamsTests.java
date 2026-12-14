package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class HwParamsTests {
    static final String OPEN = "access: RW_INTERLEAVED\nformat: S24_3LE\nsubformat: STD\nchannels: 2\nrate: 96000 (96000/1)\nperiod_size: 192\nbuffer_size: 1536\n";
    @Test public void parsesOpenStream() {
        HwParams h = HwParams.parse(OPEN);
        assertNotNull(h);
        assertEquals("S24_3LE", h.format); assertEquals(96000, h.rate); assertEquals(2, h.channels); assertEquals(24, h.validBits());
    }
    @Test public void closedIsNull() { assertNull(HwParams.parse("closed\n")); }
    @Test public void nullAndGarbageAreNull() { assertNull(HwParams.parse(null)); assertNull(HwParams.parse("rate: abc\nformat: S16_LE\n")); }
    @Test public void bitsOfFormats() {
        assertEquals(16, HwParams.parse("format: S16_LE\nchannels: 2\nrate: 44100 (44100/1)\n").validBits());
        assertEquals(24, HwParams.parse("format: S24_LE\nchannels: 2\nrate: 44100 (44100/1)\n").validBits());
        assertEquals(32, HwParams.parse("format: S32_LE\nchannels: 2\nrate: 44100 (44100/1)\n").validBits());
    }
    @Test public void rateComparison() {
        HwParams h = HwParams.parse(OPEN);
        assertTrue(h.compareRate(96000).contains("khớp"));
        assertTrue(h.compareRate(44100).contains("KHÁC"));
        assertTrue(h.compareRate(0).contains("không có"));
    }
}
