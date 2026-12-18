package com.grape.play.wiim.monitor;

import com.grape.play.wiim.api.WiiMEndpointResolver;
import com.grape.play.wiim.api.WiiMHttpTransport;
import com.grape.play.wiim.api.WiiMResponseParser;
import com.grape.play.wiim.model.WiiMAudioInfo;
import com.grape.play.wiim.model.WiiMPlaybackState;
import com.grape.play.wiim.model.WiiMTrackMetadata;
import java.util.function.LongSupplier;

/**
 * One poll cycle and the back-off policy, with no threads. getPlayerStatus every cycle; getMetaInfo only while PLAY/PAUSE/LOADING and when the track changed,
 * metadata is still missing, or every [META_REFRESH] cycles (an idle Ultra answers getMetaInfo with "Failed", so it is skipped). Not thread-safe: use from one thread.
 */
public final class WiiMPollEngine implements Poller {
    public static final int META_REFRESH = 15, OFFLINE_AFTER = 3, INCOMPLETE_RETRIES = 5;
    public static final long PLAYING_MS = 1000, IDLE_MS = 3000, BACKOFF_BASE_MS = 2000, BACKOFF_MAX_MS = 30000;
    private final WiiMHttpTransport t; private final LongSupplier clock;
    private WiiMSnapshot snap = WiiMSnapshot.INITIAL;
    private WiiMTrackMetadata meta = WiiMTrackMetadata.EMPTY; private WiiMAudioInfo audio = WiiMAudioInfo.UNKNOWN;
    private String trackKey = ""; private int sinceMeta = 0; private int incompleteTries = 0; private int failures = 0; private long lastOk = 0;

    public WiiMPollEngine(WiiMHttpTransport t, LongSupplier clock) { this.t = t; this.clock = clock; }
    public WiiMSnapshot snapshot() { return snap; }

    /** Runs one cycle and returns the new snapshot. Never throws. */
    @Override public WiiMSnapshot poll() {
        long now = clock.getAsLong();
        WiiMPlaybackState p = null;
        try { p = WiiMResponseParser.parsePlayerStatus(t.get(WiiMEndpointResolver.request(WiiMEndpointResolver.GET_PLAYER_STATUS))); } catch (Exception ignored) { }
        if (p == null) {
            failures++;
            snap = new WiiMSnapshot(failures >= OFFLINE_AFTER ? WiiMSnapshot.Connection.OFFLINE : WiiMSnapshot.Connection.DEGRADED,
                    snap.playback, snap.track, snap.audio, failures, now, lastOk);
            return snap;
        }
        failures = 0; lastOk = now;
        boolean active = p.status == WiiMPlaybackState.Status.PLAY || p.status == WiiMPlaybackState.Status.PAUSE || p.status == WiiMPlaybackState.Status.LOADING;
        if (!active) { meta = WiiMTrackMetadata.EMPTY; audio = WiiMAudioInfo.UNKNOWN; trackKey = ""; sinceMeta = 0; incompleteTries = 0; }
        else {
            String key = p.title + "|" + p.artist + "|" + p.album + "|" + p.durationMs;
            boolean changed = !key.equals(trackKey);
            if (changed) incompleteTries = 0;
            // right after a track change the device may report bitrate/format as 0 for a moment: re-ask quickly (bounded) instead of waiting META_REFRESH
            boolean incomplete = !meta.isEmpty() && (audio.sampleRateHz <= 0 || audio.bitDepth <= 0 || audio.bitRateKbps <= 0) && incompleteTries < INCOMPLETE_RETRIES;
            if (changed || meta.isEmpty() || incomplete || ++sinceMeta >= META_REFRESH) {
                if (incomplete && !changed) incompleteTries++;
                trackKey = key; sinceMeta = 0;
                try {
                    String body = t.get(WiiMEndpointResolver.request(WiiMEndpointResolver.GET_META_INFO));
                    WiiMTrackMetadata m = WiiMResponseParser.parseMetaInfo(body);
                    if (m != null) { meta = m; audio = WiiMResponseParser.parseAudioInfo(body); }
                    else if (changed) { meta = WiiMTrackMetadata.EMPTY; audio = WiiMAudioInfo.UNKNOWN; }
                } catch (Exception ignored) { }
            }
        }
        WiiMTrackMetadata merged = active ? meta.orElse(p.title, p.artist, p.album) : WiiMTrackMetadata.EMPTY;
        snap = new WiiMSnapshot(WiiMSnapshot.Connection.ONLINE, p, merged, audio, 0, now, now);
        return snap;
    }

    /** Delay before the next cycle: fast while playing, slower idle, exponential back-off after failures. */
    @Override public long nextDelayMs() {
        if (failures > 0) return Math.min(BACKOFF_MAX_MS, BACKOFF_BASE_MS << Math.min(failures - 1, 5));
        return snap.playback != null && snap.playback.isPlaying() ? PLAYING_MS : IDLE_MS;
    }
}
