package com.grape.play;

import static org.junit.Assert.*;

import org.junit.Test;

public class ColorTuneTests {
    @Test public void raisesContrastAndSaturationKeepingAlpha() {
        assertEquals(0xff000000, ColorTune.tune(0xff000000));
        assertEquals(0xffffffff, ColorTune.tune(0xffffffff));
        int c = ColorTune.tune(0x40EAC25C);
        assertEquals(0x40, c >>> 24);
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        assertTrue(r > 0xEA && g >= 0xC2 && b < 0x5C);
    }
}
