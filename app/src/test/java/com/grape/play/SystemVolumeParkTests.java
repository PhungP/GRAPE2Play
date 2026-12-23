package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class SystemVolumeParkTests {
    @Test public void middleLevelParksAtItself() {
        assertEquals(3, SystemVolumePark.park(3, 15));
        assertFalse(SystemVolumePark.needsRestore(3, 15));
        assertEquals(1, SystemVolumePark.park(1, 15));
        assertEquals(14, SystemVolumePark.park(14, 15));
    }
    @Test public void extremesParkInside() {
        assertEquals(1, SystemVolumePark.park(0, 15));
        assertTrue(SystemVolumePark.needsRestore(0, 15));
        assertEquals(14, SystemVolumePark.park(15, 15));
        assertTrue(SystemVolumePark.needsRestore(15, 15));
    }
    @Test public void tinyScale() {
        assertEquals(1, SystemVolumePark.park(1, 1));
        assertEquals(0, SystemVolumePark.park(0, 1));
    }
}
