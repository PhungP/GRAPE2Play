package com.grape.play;

import static com.grape.play.UsbRecoveryPolicy.Action.*;
import static org.junit.Assert.*;
import org.junit.Test;

public class UsbRecoveryPolicyTests {
    private static UsbRecoveryPolicy.Action d(boolean flag, boolean running, boolean dev, boolean perm, boolean music, boolean asked, int n) {
        return UsbRecoveryPolicy.decide(flag, running, dev, perm, music, asked, n);
    }
    @Test public void noFlagNeverActs() { assertEquals(NONE, d(false, false, true, true, false, false, 0)); assertEquals(NONE, d(false, true, true, true, true, true, 0)); }
    @Test public void runsWhenEverythingReady() { assertEquals(RUN, d(true, false, true, true, false, false, 0)); }
    @Test public void neverClaimsWhileMusicPlays() { assertEquals(WAIT, d(true, false, true, true, true, false, 0)); assertEquals(WAIT, d(true, false, true, false, true, false, 0)); }
    @Test public void noDeviceWaitsForAttach() { assertEquals(NONE, d(true, false, false, false, false, false, 0)); }
    @Test public void asksPermissionOnlyOncePerProcess() { assertEquals(ASK_PERMISSION, d(true, false, true, false, false, false, 0)); assertEquals(WAIT, d(true, false, true, false, false, true, 0)); }
    @Test public void doesNotOverlapAnotherRun() { assertEquals(WAIT, d(true, true, true, true, false, false, 0)); }
    @Test public void givesUpAfterMaxAttempts() { assertEquals(RUN, d(true, false, true, true, false, false, 2)); assertEquals(NONE, d(true, false, true, true, false, false, 3)); }
}
