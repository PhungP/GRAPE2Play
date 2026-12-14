package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class DeviceRecoveryTests {
    @Test public void allowsUpToMaxThenStops() {
        DeviceRecovery r = new DeviceRecovery();
        for (int i = 0; i < DeviceRecovery.MAX; i++) assertTrue("lần " + i, r.take());
        assertFalse(r.take());
        assertFalse(r.take());
    }
    @Test public void resetAllowsAgain() {
        DeviceRecovery r = new DeviceRecovery();
        while (r.take()) { }
        r.reset();
        assertEquals(0, r.used());
        assertTrue(r.take());
    }
    @Test public void flappingDeviceIsBounded() {
        DeviceRecovery r = new DeviceRecovery();
        int done = 0;
        for (int event = 0; event < 50; event++) if (r.take()) done++;
        assertEquals(DeviceRecovery.MAX, done);
    }
}
