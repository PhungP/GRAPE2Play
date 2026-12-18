package com.grape.play.wiim.control;

import com.grape.play.wiim.api.UpnpAvClient;

/** [PlaybackControl] over standard UPnP AVTransport/RenderingControl. Repeat is not part of the standard and reports UNSUPPORTED. */
public final class UpnpPlaybackController implements PlaybackControl {
    private final UpnpAvClient c;
    public UpnpPlaybackController(UpnpAvClient c) { this.c = c; }
    @Override public WiiMCommandResult resume() { return c.play(); }
    @Override public WiiMCommandResult pause() { return c.pause(); }
    @Override public WiiMCommandResult next() { return c.next(); }
    @Override public WiiMCommandResult previous() { return c.previous(); }
    @Override public WiiMCommandResult setVolume(int percent) { return c.setVolume(percent); }
    @Override public WiiMCommandResult setLoopRaw(int raw) { return WiiMCommandResult.UNSUPPORTED; }
    @Override public WiiMCommandResult setMute(boolean on) { return c.setMute(on); }
    @Override public WiiMCommandResult seekToMs(long positionMs, long durationMs) {
        long p = Math.max(0, positionMs);
        if (durationMs > 0) p = Math.min(p, Math.max(0, durationMs - 1000));
        return c.seekMs(p);
    }
}
