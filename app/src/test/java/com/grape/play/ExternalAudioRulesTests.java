package com.grape.play;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ExternalAudioRulesTests {
    private static final String PKG = "com.grape.play";

    @Test public void extensionFromNameWins() {
        assertEquals("flac", ExternalAudioRules.extOf("Song.FLAC", "application/octet-stream"));
        assertEquals("dsf", ExternalAudioRules.extOf("a.b.dsf", null));
    }
    @Test public void mimeUsedOnlyWhenNameHasNoExtension() {
        assertEquals("mp3", ExternalAudioRules.extOf("document:1234", "audio/mpeg"));
        assertEquals("wav", ExternalAudioRules.extOf("", "audio/x-wav"));
        assertEquals("mp3", ExternalAudioRules.extOf("01. Intro to the song", "audio/mpeg"));
    }
    @Test public void unsupportedFormatsRejected() {
        assertNull(ExternalAudioRules.extOf("x.aiff", "audio/x-aiff"));
        assertNull(ExternalAudioRules.extOf("x.txt", "audio/mpeg"));
        assertNull(ExternalAudioRules.extOf("noext", "audio/amr"));
        assertNull(ExternalAudioRules.extOf(null, null));
    }
    @Test public void ownPrivateDataRejected() {
        assertTrue(ExternalAudioRules.isOwnData("file", null, "/data/data/com.grape.play/files/a.mp3", PKG));
        assertTrue(ExternalAudioRules.isOwnData("file", null, "/sdcard/../data/user/0/com.grape.play/files/a.mp3", PKG));
        assertTrue(ExternalAudioRules.isOwnData("content", "com.grape.play.fileprovider", "/x", PKG));
        assertTrue(ExternalAudioRules.isOwnData("file", null, "/proc/self/fd/3", PKG));
        assertFalse(ExternalAudioRules.isOwnData("file", null, "/storage/emulated/0/Music/a.mp3", PKG));
        assertFalse(ExternalAudioRules.isOwnData("content", "com.android.externalstorage.documents", "/x", PKG));
    }
    @Test public void reopeningQueuedFilesDoesNotDuplicate() {
        assertEquals(1, ExternalAudioRules.alreadyQueued(Arrays.asList("a", "b", "c"), Arrays.asList("b", "c")));
        assertEquals(-1, ExternalAudioRules.alreadyQueued(Arrays.asList("a", "b"), Arrays.asList("b", "z")));
        assertEquals(-1, ExternalAudioRules.alreadyQueued(Arrays.asList("a"), Arrays.<String>asList()));
    }
}
