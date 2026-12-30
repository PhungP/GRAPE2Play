package com.grape.play;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class UsbLogShareTests {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test public void nothingToSend() {
        assertNull(UsbClaimProbe.INSTANCE.usbLogText$app_debug(tmp.getRoot(), 0L));
    }

    @Test public void p22LogAloneIsSent() throws Exception {
        File f = tmp.newFile("GRAPE2Play-usb-p22.txt");
        Files.write(f.toPath(), "dong log p22\n".getBytes(StandardCharsets.UTF_8));
        String text = UsbClaimProbe.INSTANCE.usbLogText$app_debug(tmp.getRoot(), 0L);
        assertNotNull(text);
        assertTrue(text.contains("dong log p22"));
    }
}
