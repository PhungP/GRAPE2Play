package com.grape.play.wiim.control;

import com.grape.play.wiim.api.WiiMEndpointResolver;
import com.grape.play.wiim.api.WiiMHttpTransport;
import com.grape.play.wiim.api.WiiMResponseParser;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Transport + volume commands for ONE device (commands named in the official PDF's link list; argument syntax confirmed against a device only if
 * docs/WIIM_MODE_API_RESEARCH.md says so). Blocking: call from a worker thread, serially. Never throws. Repeat/shuffle are deliberately absent until calibrated.
 */
public final class WiiMPlaybackController implements PlaybackControl {
    public static final int VOLUME_STEP = 5;
    private final WiiMHttpTransport t;
    private final Set<String> unsupported = Collections.synchronizedSet(new HashSet<String>());

    public WiiMPlaybackController(WiiMHttpTransport t) { this.t = t; }

    public WiiMCommandResult resume() { return send(WiiMEndpointResolver.resume()); }
    public WiiMCommandResult pause() { return send(WiiMEndpointResolver.pause()); }
    public WiiMCommandResult togglePause() { return send(WiiMEndpointResolver.togglePause()); }
    public WiiMCommandResult next() { return send(WiiMEndpointResolver.next()); }
    public WiiMCommandResult previous() { return send(WiiMEndpointResolver.prev()); }
    public WiiMCommandResult setVolume(int percent) { return send(WiiMEndpointResolver.volume(percent)); }
    /** Sends loopmode N (-1..5). Only 1 (and 5) are hardware-confirmed as repeat-one; see docs. Out of range → FAILED, nothing sent. */
    public WiiMCommandResult setLoopRaw(int raw) { if (raw < -1 || raw > 5) return WiiMCommandResult.FAILED; return send(WiiMEndpointResolver.loopMode(raw)); }
    public WiiMCommandResult setMute(boolean on) { return send(WiiMEndpointResolver.mute(on)); }

    /** Seeks to [positionMs] (rounded down to whole seconds, clamped to [0, durationMs] when the duration is known). */
    public WiiMCommandResult seekToMs(long positionMs, long durationMs) {
        long p = Math.max(0, positionMs);
        if (durationMs > 0) p = Math.min(p, Math.max(0, durationMs - 1000));
        return send(WiiMEndpointResolver.seekSeconds(p / 1000));
    }

    /** Capability key = command without its argument, e.g. "setPlayerCmd:seek". */
    static String key(String command) {
        String[] p = command.split(":");
        return p.length >= 2 && p[0].equals("setPlayerCmd") ? p[0] + ":" + p[1] : p[0];
    }
    public boolean isUnsupported(String command) { return unsupported.contains(key(command)); }

    WiiMCommandResult send(String command) {
        String k = key(command);
        if (unsupported.contains(k)) return WiiMCommandResult.UNSUPPORTED;
        String body;
        try { body = t.get(WiiMEndpointResolver.request(command)); } catch (Exception e) { return WiiMCommandResult.UNREACHABLE; }
        if (WiiMResponseParser.isOk(body)) return WiiMCommandResult.OK;
        if (WiiMResponseParser.isUnknownCommand(body)) { unsupported.add(k); return WiiMCommandResult.UNSUPPORTED; }
        return WiiMCommandResult.FAILED;
    }
}
