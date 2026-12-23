package com.grape.play;

import org.junit.Test;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LazyHintTests {
    @Test public void showsFolderCountOnlyWhileNothingIsLoaded() {
        assertTrue(LazyCloud.INSTANCE.hint(true, 0, 32, false).contains("32 thư mục"));
        assertTrue(LazyCloud.INSTANCE.hint(true, 0, 32, true).contains("32 folders"));
        assertNull(LazyCloud.INSTANCE.hint(true, 5, 32, false));
        assertNull(LazyCloud.INSTANCE.hint(false, 0, 32, false));
        assertNull(LazyCloud.INSTANCE.hint(true, 0, 0, false));
    }
}
