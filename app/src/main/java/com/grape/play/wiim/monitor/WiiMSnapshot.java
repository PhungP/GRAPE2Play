package com.grape.play.wiim.monitor;

import com.grape.play.wiim.model.WiiMAudioInfo;
import com.grape.play.wiim.model.WiiMPlaybackState;
import com.grape.play.wiim.model.WiiMTrackMetadata;

/** Immutable view of one device for the UI. [playback] is null until the first successful poll. */
public final class WiiMSnapshot {
    public enum Connection { CONNECTING, ONLINE, DEGRADED, OFFLINE }
    public static final WiiMSnapshot INITIAL = new WiiMSnapshot(Connection.CONNECTING, null, WiiMTrackMetadata.EMPTY, WiiMAudioInfo.UNKNOWN, 0, 0, 0);
    public final Connection connection;
    public final WiiMPlaybackState playback;
    public final WiiMTrackMetadata track;      // already merged: getMetaInfo first, then decoded getPlayerStatus text
    public final WiiMAudioInfo audio;
    public final int consecutiveFailures;
    public final long polledAtMs, lastOkAtMs;
    public WiiMSnapshot(Connection c, WiiMPlaybackState p, WiiMTrackMetadata t, WiiMAudioInfo a, int failures, long polledAt, long lastOk) {
        connection = c; playback = p; track = t; audio = a; consecutiveFailures = failures; polledAtMs = polledAt; lastOkAtMs = lastOk;
    }
    /** Position extrapolated between polls (only while playing); clamped to the duration. -1 if unknown. */
    public long estimatedPositionMs(long nowMs) {
        if (playback == null || playback.positionMs < 0) return -1;
        long p = playback.positionMs;
        if (playback.isPlaying() && connection != Connection.OFFLINE) p += Math.max(0, nowMs - polledAtMs);
        return playback.durationMs > 0 ? Math.min(p, playback.durationMs) : p;
    }
}
