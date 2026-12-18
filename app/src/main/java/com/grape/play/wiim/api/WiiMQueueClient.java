package com.grape.play.wiim.api;

import com.grape.play.wiim.control.WiiMCommandResult;
import com.grape.play.wiim.model.WiiMQueue;
import java.io.IOException;

/** Reads the device's play queue and starts a queue entry via the PlayQueue UPnP service (plain HTTP :49152). Blocking; never throws. */
public final class WiiMQueueClient {
    public static final String SERVICE = "urn:schemas-wiimu-com:service:PlayQueue:1", CONTROL = "/upnp/control/PlayQueue1";
    private final String host; private final int port; private final boolean requireLan;
    public WiiMQueueClient(String host) { this(host, 49152, true); }
    /** Loopback fake for tests only (private-LAN guard off). */
    public static WiiMQueueClient forTest(String host, int port) { return new WiiMQueueClient(host, port, false); }
    private WiiMQueueClient(String host, int port, boolean requireLan) { this.host = host; this.port = port; this.requireLan = requireLan; }

    /** Current queue, or null on any failure. */
    public WiiMQueue fetch() {
        try { return WiiMQueueParser.parse(JdkPlainHttp.soap(host, port, CONTROL, SERVICE, "BrowseQueue", "<QueueName>CurrentQueue</QueueName>", 4000, 2 * 1024 * 1024, requireLan)); }
        catch (Exception e) { return null; }
    }

    /**
     * Plays the 1-based queue entry [index] (PlayQueueWithIndex). UNVERIFIED on real hardware: the argument names and the index base come from the
     * published WiiM/LinkPlay UPnP description and the BrowseQueue data (LastPlayIndex is 1-based). HTTP error replies -> FAILED, network errors -> UNREACHABLE.
     */
    public WiiMCommandResult play(int index) {
        if (index < 1 || index > WiiMQueueParser.MAX_TRACKS) return WiiMCommandResult.FAILED;
        try { JdkPlainHttp.soap(host, port, CONTROL, SERVICE, "PlayQueueWithIndex", "<QueueName>CurrentQueue</QueueName><Index>" + index + "</Index>", 4000, 64 * 1024, requireLan); return WiiMCommandResult.OK; }
        catch (IOException e) { String m = String.valueOf(e.getMessage()); return m.startsWith("HTTP ") || m.equals("not allowed") ? WiiMCommandResult.FAILED : WiiMCommandResult.UNREACHABLE; }
        catch (RuntimeException e) { return WiiMCommandResult.FAILED; }
    }
}
