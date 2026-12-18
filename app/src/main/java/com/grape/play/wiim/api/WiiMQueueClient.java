package com.grape.play.wiim.api;

import com.grape.play.wiim.model.WiiMQueue;

/** Reads the device's play queue via the PlayQueue UPnP service (plain HTTP :49152, `BrowseQueue`, read-only). Blocking; never throws (null on any failure). */
public final class WiiMQueueClient {
    public static final String SERVICE = "urn:schemas-wiimu-com:service:PlayQueue:1", CONTROL = "/upnp/control/PlayQueue1";
    private final String host; private final int port;
    public WiiMQueueClient(String host) { this(host, 49152); }
    public WiiMQueueClient(String host, int port) { this.host = host; this.port = port; }
    public WiiMQueue fetch() {
        try { return WiiMQueueParser.parse(JdkPlainHttp.soap(host, port, CONTROL, SERVICE, "BrowseQueue", "<QueueName>CurrentQueue</QueueName>", 4000, 2 * 1024 * 1024)); }
        catch (Exception e) { return null; }
    }
}
