package com.grape.play;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class OutputTagTests {
    @Test public void exclusiveSessionOverridesHiResSetting() {
        assertEquals("USB độc quyền · PCM 24-bit 48 kHz", OutputPageKt.outputTag(true, "PCM 24-bit 48 kHz"));
        assertEquals("USB độc quyền · PCM 16-bit 44,1 kHz", OutputPageKt.outputTag(false, "PCM 16-bit 44,1 kHz"));
        assertEquals("Yêu cầu đầu ra float 32-bit", OutputPageKt.outputTag(true, null));
        assertEquals("PCM 16-bit", OutputPageKt.outputTag(false, null));
    }

    @Test public void levelProcessorPublishesAndClearsExclusiveFormat() {
        LevelProcessor p = new LevelProcessor();
        assertNull(p.getExclusiveFmt().getValue());
        p.exclusiveSession(48000, 24);
        assertEquals(p.getFmt().getValue(), p.getExclusiveFmt().getValue());
        p.exclusiveEnded();
        assertNull(p.getExclusiveFmt().getValue());
    }
}
