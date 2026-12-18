package com.grape.play.wiim.model;

/** Identity from getStatusEx. Empty string = absent. [group]: "0" master/standalone, "1" slave, "" unknown. */
public final class WiiMDeviceInfo {
    public final String name, uuid, upnpUuid, firmware, project, hardware, mac, group;
    public WiiMDeviceInfo(String name, String uuid, String upnpUuid, String firmware, String project, String hardware, String mac, String group) {
        this.name = name; this.uuid = uuid; this.upnpUuid = upnpUuid; this.firmware = firmware; this.project = project;
        this.hardware = hardware; this.mac = mac; this.group = group;
    }
    public boolean hasIdentity() { return !uuid.isEmpty() || !upnpUuid.isEmpty() || !mac.isEmpty(); }
}
