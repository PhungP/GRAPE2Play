package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class HidKeyGateTests {
    @Test public void shortClickCounts() { HidKeyGate g = new HidKeyGate(); g.down(1000, 0); assertTrue(g.up(1120)); }
    @Test public void clickWithoutDownIgnored() { assertFalse(new HidKeyGate().up(5)); }
    @Test public void heldWithRepeatsIgnored() {
        HidKeyGate g = new HidKeyGate(); g.down(0, 0);
        for (int r = 1; r < 800; r++) g.down(r * 50L, r);
        assertFalse(g.up(60000));
    }
    @Test public void midHoldStartIgnored() { HidKeyGate g = new HidKeyGate(); g.down(0, 529); assertFalse(g.up(100)); }
    @Test public void longHoldWithoutRepeatIgnored() { HidKeyGate g = new HidKeyGate(); g.down(0, 0); assertFalse(g.up(HidKeyGate.MAX_CLICK_MS + 1)); }
    @Test public void nextClickAfterStuckWorks() {
        HidKeyGate g = new HidKeyGate(); g.down(0, 0); g.down(500, 1); assertFalse(g.up(900));
        g.down(2000, 0); assertTrue(g.up(2100));
    }
}
