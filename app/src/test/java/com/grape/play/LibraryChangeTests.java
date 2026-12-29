package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class LibraryChangeTests {
    private static final long T = 100_000_000L;

    @Test public void newOrChangedFileTriggersRescan() {
        String a = LibraryChange.signature(1, LibraryChange.add(0, "/m/a.flac", 10, 5));
        long two = LibraryChange.add(LibraryChange.add(0, "/m/a.flac", 10, 5), "/m/b.wav", 20, 6);
        assertTrue(LibraryChange.rescanDue(a, LibraryChange.signature(2, two), T - 1000, T));
        assertTrue(LibraryChange.rescanDue(a, LibraryChange.signature(1, LibraryChange.add(0, "/new/a.flac", 10, 5)), T - 1000, T));
    }

    @Test public void unchangedLibraryIsNotRescannedUntilOld() {
        assertFalse(LibraryChange.rescanDue("1:2", "1:2", T - 1000, T));
        assertTrue(LibraryChange.rescanDue("1:2", "1:2", T - LibraryChange.MAX_AGE_MS, T));
    }

    @Test public void firstCheckRescansUnlessJustScanned() {
        assertTrue(LibraryChange.rescanDue(null, "1:2", T - LibraryChange.FRESH_MS, T));
        assertFalse(LibraryChange.rescanDue(null, "1:2", T - 1000, T));
        assertTrue(LibraryChange.rescanDue(null, null, 0, T));
    }

    @Test public void signatureDoesNotDependOnOrder() {
        long ab = LibraryChange.add(LibraryChange.add(0, "a", 1, 2), "b", 3, 4);
        long ba = LibraryChange.add(LibraryChange.add(0, "b", 3, 4), "a", 1, 2);
        assertEquals(ab, ba);
    }
}
