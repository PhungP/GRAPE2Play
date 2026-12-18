package com.grape.play.wiim.monitor;

import com.grape.play.wiim.api.UpnpAvClient;
import com.grape.play.wiim.model.WiiMAudioInfo;
import com.grape.play.wiim.model.WiiMPlaybackState;
import com.grape.play.wiim.model.WiiMTrackMetadata;
import java.util.function.LongSupplier;

/** Poll cycle for a generic UPnP renderer: transport state every cycle, position/metadata while active, volume/mute every few cycles. Not thread-safe. */
public final class UpnpPollEngine implements Poller {
    public static final int OFFLINE_AFTER = 3, VOLUME_EVERY = 3;
    public static final long PLAYING_MS = 1000, IDLE_MS = 3000, BACKOFF_BASE_MS = 2000, BACKOFF_MAX_MS = 30000;
    private final UpnpAvClient c; private final LongSupplier clock;
    private WiiMSnapshot snap = WiiMSnapshot.INITIAL; private int failures = 0, cycle = 0, volume = -1, mute = -1; private long lastOk = 0;

    public UpnpPollEngine(UpnpAvClient c, LongSupplier clock) { this.c = c; this.clock = clock; }

    @Override public WiiMSnapshot poll() {
        long now = clock.getAsLong();
        String st = c.transportState();
        if (st == null) {
            failures++;
            snap = new WiiMSnapshot(failures >= OFFLINE_AFTER ? WiiMSnapshot.Connection.OFFLINE : WiiMSnapshot.Connection.DEGRADED, snap.playback, snap.track, snap.audio, failures, now, lastOk);
            return snap;
        }
        failures = 0; lastOk = now;
        WiiMPlaybackState.Status status = status(st);
        boolean active = status == WiiMPlaybackState.Status.PLAY || status == WiiMPlaybackState.Status.PAUSE || status == WiiMPlaybackState.Status.LOADING;
        if (volume < 0 || cycle++ % VOLUME_EVERY == 0) { int v = c.volume(); if (v >= 0) { volume = v; mute = c.mute(); } }
        UpnpAvClient.Position p = active ? c.position(st) : null;
        WiiMTrackMetadata track = p == null ? WiiMTrackMetadata.EMPTY : p.track;
        WiiMAudioInfo audio = p == null ? WiiMAudioInfo.UNKNOWN : p.audio;
        long pos = p == null ? -1 : p.relMs, dur = p == null ? -1 : p.durMs;
        WiiMPlaybackState ps = new WiiMPlaybackState(status, pos, dur, volume, mute, -99, -1, -1, -1, track.title, track.artist, track.album);
        snap = new WiiMSnapshot(WiiMSnapshot.Connection.ONLINE, ps, track, audio, 0, now, now);
        return snap;
    }

    static WiiMPlaybackState.Status status(String s) {
        switch (s.toUpperCase(java.util.Locale.ROOT)) {
            case "PLAYING": return WiiMPlaybackState.Status.PLAY;
            case "PAUSED_PLAYBACK": case "PAUSED_RECORDING": return WiiMPlaybackState.Status.PAUSE;
            case "TRANSITIONING": return WiiMPlaybackState.Status.LOADING;
            case "STOPPED": return WiiMPlaybackState.Status.STOP;
            case "NO_MEDIA_PRESENT": return WiiMPlaybackState.Status.NONE;
            default: return WiiMPlaybackState.Status.UNKNOWN;
        }
    }

    @Override public long nextDelayMs() {
        if (failures > 0) return Math.min(BACKOFF_MAX_MS, BACKOFF_BASE_MS << Math.min(failures - 1, 5));
        return snap.playback != null && snap.playback.isPlaying() ? PLAYING_MS : IDLE_MS;
    }
}
