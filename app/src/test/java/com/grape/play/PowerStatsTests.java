package com.grape.play;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class PowerStatsTests {
    private static PowerStats.Sample s(String state, long sec, int current) { return new PowerStats.Sample(state, sec * 1000, current, false, false); }

    @Test public void ignoresSettlingScreenOnChargingAndMissingReadings() {
        List<PowerStats.Row> r = PowerStats.summarize(Arrays.asList(
            s("a", 5, -999), s("a", 30, -100), s("a", 35, -300), s("a", 40, -200),
            new PowerStats.Sample("a", 45_000, -5, true, false), new PowerStats.Sample("a", 50_000, -5, false, true),
            s("a", 55, PowerStats.NO_READING)));
        assertEquals(1, r.size());
        assertEquals(3, r.get(0).used);
        assertEquals(4, r.get(0).skipped);
        assertEquals(-200, r.get(0).median);
        assertEquals(-200, r.get(0).mean);
        assertEquals(-300, r.get(0).min);
        assertEquals(-100, r.get(0).max);
    }

    @Test public void keepsStatesSeparateInFirstSeenOrder() {
        List<PowerStats.Row> r = PowerStats.summarize(Arrays.asList(s("b", 31, 10), s("a", 31, 20), s("b", 36, 20), s("c", 1, 5)));
        assertEquals("b", r.get(0).state);
        assertEquals(15, r.get(0).median);
        assertEquals("a", r.get(1).state);
        assertEquals(0, r.get(2).used);
    }

    @Test public void silentWavIsValidAndAllZero() {
        byte[] w = PowerStats.silentWav(1);
        assertEquals(44 + 176400, w.length);
        assertEquals("RIFF", new String(w, 0, 4));
        assertEquals("data", new String(w, 36, 4));
        for (int i = 44; i < w.length; i++) assertEquals(0, w[i]);
    }
}
