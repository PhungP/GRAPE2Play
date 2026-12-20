package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class ExclusiveHealthPolicyTests {
    @Test public void singleStallDoesNotDegrade() { ExclusiveHealthPolicy p = new ExclusiveHealthPolicy(); assertFalse(p.onStall(0)); }
    @Test public void threeStallsInWindowDegrade() { ExclusiveHealthPolicy p = new ExclusiveHealthPolicy(); assertFalse(p.onStall(0)); assertFalse(p.onStall(60_000)); assertTrue(p.onStall(120_000)); }
    @Test public void stallsOutsideWindowAreForgotten() {
        ExclusiveHealthPolicy p = new ExclusiveHealthPolicy(); p.onStall(0); p.onStall(1000);
        assertFalse("hai lần cũ đã hết hạn", p.onStall(ExclusiveHealthPolicy.WINDOW_MS + 5000));
    }
    @Test public void underrunBurstDegrades() { ExclusiveHealthPolicy p = new ExclusiveHealthPolicy(); assertFalse(p.onUnderrun(0, 4)); assertTrue(p.onUnderrun(1000, 1)); }
    @Test public void resetClears() { ExclusiveHealthPolicy p = new ExclusiveHealthPolicy(); p.onStall(0); p.onStall(1); p.reset(); assertFalse(p.onStall(2)); }
}
