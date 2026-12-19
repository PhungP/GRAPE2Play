package com.grape.play.wiim.api;

import com.grape.play.wiim.model.WiiMAudioInfo;
import com.grape.play.wiim.model.WiiMDeviceInfo;
import com.grape.play.wiim.model.WiiMPlaybackState;
import com.grape.play.wiim.model.WiiMPlaybackState.Status;
import com.grape.play.wiim.model.WiiMTrackMetadata;
import java.util.Map;

/**
 * Defensive parsers for httpapi.asp responses. Every method returns null (or UNKNOWN/EMPTY) on bad input and NEVER throws:
 * device text is untrusted (length-capped, control characters removed). Field names come from third-party sources until Phase 1 captures
 * real responses; see docs/WIIM_MODE_API_RESEARCH.md.
 */
public final class WiiMResponseParser {
    private WiiMResponseParser() {}
    static final int MAX_TEXT = 256;
    /** Heuristic from pywiim: positions at or above this are microseconds (streaming sources), below are milliseconds. UNVERIFIED. */
    static final long US_THRESHOLD = 36_000_000L;

    public static boolean isUnknownCommand(String body) { return body != null && body.trim().equalsIgnoreCase("unknown command"); }
    public static boolean isFailed(String body) {
        if (body == null) return false;
        String t = body.trim();
        if (t.equalsIgnoreCase("failed")) return true;
        Map<String, Object> o = MiniJson.asObject(MiniJson.tryParse(t));
        return o != null && "failed".equalsIgnoreCase(text(o, "status"));
    }
    public static boolean isOk(String body) {
        if (body == null) return false;
        String t = body.trim();
        if (t.equalsIgnoreCase("ok")) return true;
        Map<String, Object> o = MiniJson.asObject(MiniJson.tryParse(t));
        return o != null && "ok".equalsIgnoreCase(text(o, "status"));
    }

    /** Parses getPlayerStatus. Returns null if the body is not a JSON object. */
    public static WiiMPlaybackState parsePlayerStatus(String body) {
        Map<String, Object> o = MiniJson.asObject(MiniJson.tryParse(body));
        if (o == null) return null;
        return new WiiMPlaybackState(status(text(o, "status")),
                normMs(num(o, "curpos", -1)), normMs(num(o, "totlen", -1)),
                (int) clamp(num(o, "vol", -1), -1, 100), (int) clamp(num(o, "mute", -1), -1, 1),
                (int) clamp(num(o, "loop", -99), -99, 99), (int) clamp(num(o, "mode", -1), -1, 999),
                (int) clamp(num(o, "plicount", -1), -1, 1_000_000), (int) clamp(num(o, "plicurr", -1), -1, 1_000_000),
                sentinel(HexText.decodeOrSame(text(o, "Title"))), sentinel(HexText.decodeOrSame(text(o, "Artist"))), sentinel(HexText.decodeOrSame(text(o, "Album"))));
    }

    /** Parses getMetaInfo {"metaData":{...}} (also accepts the fields at top level). Null if not a JSON object. */
    public static WiiMTrackMetadata parseMetaInfo(String body) {
        Map<String, Object> o = MiniJson.asObject(MiniJson.tryParse(body));
        if (o == null) return null;
        Map<String, Object> m = MiniJson.asObject(o.get("metaData"));
        if (m == null) m = o;
        return new WiiMTrackMetadata(sentinel(text(m, "title")), sentinel(text(m, "artist")), sentinel(text(m, "album")), artUrl(text(m, "albumArtURI")));
    }

    public static WiiMAudioInfo parseAudioInfo(String body) {
        Map<String, Object> o = MiniJson.asObject(MiniJson.tryParse(body));
        if (o == null) return WiiMAudioInfo.UNKNOWN;
        Map<String, Object> m = MiniJson.asObject(o.get("metaData"));
        if (m == null) m = o;
        int depth = (int) clamp(num(m, "bitDepth", 0), 0, 64);
        // The Ultra reports 32 for 24-bit material (32-bit decode container; DIDL song:format_s is 32 too). The WiiM Home app and the track's own format
        // say 24, so show 24: no consumer file format carries real 32-bit integer PCM (FLAC tops out at 24).
        if (depth == 32) depth = 24;
        return new WiiMAudioInfo((int) clamp(num(m, "sampleRate", 0), 0, 1_000_000), depth, (int) clamp(num(m, "bitRate", 0), 0, 100_000));
    }

    public static WiiMDeviceInfo parseStatusEx(String body) {
        Map<String, Object> o = MiniJson.asObject(MiniJson.tryParse(body));
        if (o == null) return null;
        return new WiiMDeviceInfo(clean(text(o, "DeviceName")), clean(text(o, "uuid")), clean(text(o, "upnp_uuid")), clean(text(o, "firmware")),
                clean(text(o, "project")), clean(text(o, "hardware")), clean(text(o, "MAC")), clean(text(o, "group")));
    }

    // ---- helpers ----
    static Status status(String s) {
        switch (s.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "play": return Status.PLAY;
            case "pause": return Status.PAUSE;
            case "stop": return Status.STOP;
            case "load": case "loading": return Status.LOADING;
            case "none": return Status.NONE;   // observed on an idle WiiM Ultra (fw 5.2.836052)
            default: return Status.UNKNOWN;
        }
    }
    /** ms vs µs heuristic; negative/unknown stays -1. */
    static long normMs(long v) { return v < 0 ? -1 : (v >= US_THRESHOLD ? v / 1000 : v); }
    static long clamp(long v, long lo, long hi) { return v < lo ? lo : (v > hi ? hi : v); }
    static String text(Map<String, Object> o, String k) {
        Object v = o.get(k);
        if (v == null) return "";
        if (v instanceof Double) { double d = (Double) v; return d == Math.rint(d) && Math.abs(d) < 1e15 ? Long.toString((long) d) : Double.toString(d); }
        return v.toString();
    }
    static long num(Map<String, Object> o, String k, long def) {
        Object v = o.get(k);
        if (v instanceof Double) { double d = (Double) v; return Double.isNaN(d) || Double.isInfinite(d) ? def : (long) d; }
        if (v instanceof String) { try { return Long.parseLong(((String) v).trim()); } catch (NumberFormatException e) { return def; } }
        return def;
    }
    /** Removes control characters and caps length. */
    static String clean(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(Math.min(s.length(), MAX_TEXT));
        for (int i = 0; i < s.length() && b.length() < MAX_TEXT; i++) { char c = s.charAt(i); if (c >= 0x20 && c != 0x7f) b.append(c); }
        return b.toString().trim();
    }
    /** "unknow"/"un_known"/"unknown" sentinels become empty. */
    static String sentinel(String s) {
        String c = clean(s);
        String l = c.toLowerCase(java.util.Locale.ROOT);
        return (l.equals("unknow") || l.equals("un_known") || l.equals("unknown")) ? "" : c;
    }
    /** Only http/https URLs are kept (device-supplied; the UI must still validate the host). */
    static String artUrl(String s) {
        String c = s == null ? "" : s.trim();
        String l = c.toLowerCase(java.util.Locale.ROOT);
        return (c.length() <= 1024 && (l.startsWith("http://") || l.startsWith("https://")) && c.indexOf(' ') < 0) ? c : "";
    }
}
