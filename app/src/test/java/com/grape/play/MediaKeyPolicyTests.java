package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class MediaKeyPolicyTests {
    @Test public void firstPressIsAccepted() { assertTrue(MediaKeyPolicy.accept(0)); }
    @Test public void autoRepeatIsIgnored() { for (int r = 1; r <= 200; r++) assertFalse("repeat " + r, MediaKeyPolicy.accept(r)); }
    @Test public void negativeIsIgnored() { assertFalse(MediaKeyPolicy.accept(-1)); }
}
