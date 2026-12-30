package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class LibraryDeltaTests {
    @Test public void onlyNewOrChangedFilesNeedReading() {
        assertTrue(LibraryDelta.maybeChanged(null, 0, 10, 5));
        assertTrue(LibraryDelta.maybeChanged(9L, 5000, 10, 5));
        assertTrue(LibraryDelta.maybeChanged(10L, 5000, 10, 6));
        assertFalse(LibraryDelta.maybeChanged(10L, 5999, 10, 5));
    }

    @Test public void hiddenAndAppFoldersAreSkipped() {
        assertTrue(LibraryDelta.visible("/storage/emulated/0/Music/New/a.flac"));
        assertFalse(LibraryDelta.visible("/storage/emulated/0/Android/media/a.flac"));
        assertFalse(LibraryDelta.visible("/storage/emulated/0/.trash/a.flac"));
        assertFalse(LibraryDelta.visible("/storage/1234-ABCD/LOST.DIR/a.wav"));
    }

    @Test public void volumeRootOfInternalAndUsb() {
        assertEquals("/storage/emulated/0", LibraryDelta.volumeRoot("/storage/emulated/0/Music/a.flac"));
        assertEquals("/storage/1234-ABCD", LibraryDelta.volumeRoot("/storage/1234-ABCD/a.flac"));
        assertNull(LibraryDelta.volumeRoot("/data/a.flac"));
    }
}
