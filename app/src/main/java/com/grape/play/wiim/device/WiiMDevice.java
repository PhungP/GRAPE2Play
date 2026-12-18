package com.grape.play.wiim.device;

/** A WiiM/LinkPlay device known to the app. Identity = [uuid] (from getStatusEx); [host] is a cached attribute that may change with DHCP. Immutable. */
public final class WiiMDevice {
    public final String uuid, name, host, firmware, project, certSha256;
    /** UPnP device-description URL. Non-empty = a generic UPnP/DLNA renderer (JBL, Yamaha MusicCast...) controlled through AVTransport; empty = WiiM/LinkPlay. */
    public final String location;
    public final long lastSeenMs;
    public WiiMDevice(String uuid, String name, String host, String firmware, String project, String certSha256, long lastSeenMs) {
        this(uuid, name, host, firmware, project, certSha256, lastSeenMs, "");
    }
    public WiiMDevice(String uuid, String name, String host, String firmware, String project, String certSha256, long lastSeenMs, String location) {
        this.uuid = uuid; this.name = name; this.host = host; this.firmware = firmware; this.project = project; this.certSha256 = certSha256; this.lastSeenMs = lastSeenMs;
        this.location = location == null ? "" : location;
    }
    public boolean isUpnp() { return !location.isEmpty(); }
    public WiiMDevice withHost(String h, long now) { return new WiiMDevice(uuid, name, h, firmware, project, certSha256, now, location); }
    public WiiMDevice withCert(String c) { return new WiiMDevice(uuid, name, host, firmware, project, c, lastSeenMs, location); }
    @Override public String toString() { return name + " [" + project + " " + firmware + "] " + host; }
}
