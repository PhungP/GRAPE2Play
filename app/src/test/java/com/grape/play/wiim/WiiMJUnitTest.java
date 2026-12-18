package com.grape.play.wiim;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WiiMJUnitTest {
    @Test public void wiimParsers() {
        java.util.List<String> f = WiiMTests.runAll();
        assertTrue("WiiM test failures: " + f, f.isEmpty());
    }
}
