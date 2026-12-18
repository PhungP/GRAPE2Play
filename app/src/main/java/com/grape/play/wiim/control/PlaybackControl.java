package com.grape.play.wiim.control;

/** What the screen needs from a device controller, whatever the family (WiiM/LinkPlay or generic UPnP). Blocking; call from a worker thread. Never throws. */
public interface PlaybackControl {
    WiiMCommandResult resume();
    WiiMCommandResult pause();
    WiiMCommandResult next();
    WiiMCommandResult previous();
    WiiMCommandResult setVolume(int percent);
    WiiMCommandResult setLoopRaw(int raw);
    WiiMCommandResult setMute(boolean on);
    WiiMCommandResult seekToMs(long positionMs, long durationMs);
}
