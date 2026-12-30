package com.grape.play;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class OutputDockTests {
    @Test public void unknownDeviceShowsNothing() {
        assertNull(OutputDock.INSTANCE.device(0, "", "", false));
    }

    @Test public void externalDeviceShowsProductThenType() {
        OutLabel l = OutputDock.INSTANCE.device(8, "Bluetooth", "Loa A", true);
        assertEquals("Loa A", l.getName());
        assertEquals("Bluetooth", l.getDetail());
    }

    @Test public void builtInSpeakerHidesPhoneModel() {
        OutLabel l = OutputDock.INSTANCE.device(2, "Loa dien thoai", "Model X", true);
        assertEquals("Loa dien thoai", l.getName());
    }

    @Test public void unpluggedDeviceSaysSo() {
        OutLabel l = OutputDock.INSTANCE.device(11, "USB audio", "DAC B", false);
        assertEquals("DAC B", l.getName());
        assertEquals("Ch\u01b0a k\u1ebft n\u1ed1i", l.getDetail());
    }

    @Test public void defaultRoutePrefersExternalDevices() {
        assertEquals(8, OutputDock.INSTANCE.defaultType(java.util.Arrays.asList(2, 11, 8)));
        assertEquals(11, OutputDock.INSTANCE.defaultType(java.util.Arrays.asList(2, 11)));
        assertEquals(2, OutputDock.INSTANCE.defaultType(java.util.Arrays.asList(1, 2)));
        assertEquals(0, OutputDock.INSTANCE.defaultType(java.util.Collections.emptyList()));
    }

    @Test public void networkPlayerShowsProtocol() {
        assertEquals("UPnP", OutputDock.INSTANCE.network("Streamer", "upnp").getDetail());
        assertEquals("Google Cast", OutputDock.INSTANCE.network("Speaker", "cast").getDetail());
    }
}
