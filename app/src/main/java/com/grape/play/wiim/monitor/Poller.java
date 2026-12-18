package com.grape.play.wiim.monitor;

/** One poll cycle plus the delay policy; implemented per device family (LinkPlay, generic UPnP). Used from one thread. */
public interface Poller {
    WiiMSnapshot poll();
    long nextDelayMs();
}
