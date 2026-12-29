package com.grape.play;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ExclusiveLevelTests {
    @Test public void clampsToRange() {
        assertEquals(-15, ExclusiveLevel.clamp(0));
        assertEquals(-50, ExclusiveLevel.clamp(-90));
        assertEquals(-15, ExclusiveLevel.step(-16, 2));
    }

    @Test public void comingDownFromTheCapReturnsToTheDefault() {
        int db = ExclusiveLevel.MAX_DB;
        db = ExclusiveLevel.step(db, -2);
        assertEquals(-16, db);
        while (db > ExclusiveLevel.DEFAULT_DB) db = ExclusiveLevel.step(db, -2);
        assertEquals(-40, db);
    }

    @Test public void hardwareVolumeNeverExceedsTheCap() {
        assertEquals(0, ExclusiveLevel.clampHw(6));
        assertEquals(-74, ExclusiveLevel.clampHw(-90));
        assertEquals(-37, (ExclusiveLevel.HW_MIN_DB + ExclusiveLevel.HW_MAX_DB) / 2);
        assertEquals(ExclusiveLevel.HW_DEFAULT_DB, -37);
        assertEquals(-74, ExclusiveLevel.clampHw(-127));
        org.junit.Assert.assertArrayEquals(new byte[]{0, 0}, ExclusiveLevel.hwBytes(6));
        org.junit.Assert.assertArrayEquals(new byte[]{0, (byte) 0xd8}, ExclusiveLevel.hwBytes(-40));
    }

    @Test public void volumeIndexRoundTrips() {
        assertEquals(18, ExclusiveLevel.STEPS);
        assertEquals(ExclusiveLevel.STEPS, ExclusiveLevel.indexOf(-15));
        assertEquals(0, ExclusiveLevel.indexOf(-50));
        assertEquals(-15, ExclusiveLevel.dbAt(ExclusiveLevel.STEPS));
        for (int i = 0; i <= ExclusiveLevel.STEPS; i++) assertEquals(i, ExclusiveLevel.indexOf(ExclusiveLevel.dbAt(i)));
    }
}
