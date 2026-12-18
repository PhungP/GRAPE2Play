package com.grape.play.wiim.device;

/** A WiiM/LinkPlay device known to the app. Identity = [uuid] (from getStatusEx); [host] is a cached attribute that may change with DHCP. Immutable. */
public final class WiiMDevice {
    public final String uuid, name, host, firmware, project, certSha256;
    public final long lastSeenMs;
    public WiiMDevice(String uuid, String name, String host, String firmware, String project, String certSha256, long lastSeenMs) {
        this.uuid = uuid; this.name = name; this.host = host; this.firmware = firmware; this.project = project; this.certSha256 = certSha256; this.lastSeenMs = lastSeenMs;
    }
    public WiiMDevice withHost(String h, long now) { return new WiiMDevice(uuid, name, h, firmware, project, certSha256, now); }
    public WiiMDevice withCert(String c) { return new WiiMDevice(uuid, name, host, firmware, project, c, lastSeenMs); }
    @Override public String toString() { return name + " [" + project + " " + firmware + "] " + host; }
}
