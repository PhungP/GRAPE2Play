package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class HidAttachQuarantineTests {
    @Test public void neverAttachedIsNotBlocked() { assertFalse(new HidAttachQuarantine().blocked(1000)); }
    @Test public void blockedRightAfterAttach() { HidAttachQuarantine q = new HidAttachQuarantine(); q.mark(1000); assertTrue(q.blocked(1000)); assertTrue(q.blocked(7000)); }
    @Test public void releasedAfterWindow() { HidAttachQuarantine q = new HidAttachQuarantine(); q.mark(1000); assertTrue(q.blocked(11000)); assertFalse(q.blocked(11001)); }
    @Test public void newAttachRestartsWindow() { HidAttachQuarantine q = new HidAttachQuarantine(); q.mark(1000); q.mark(9000); assertTrue(q.blocked(15000)); }
}
