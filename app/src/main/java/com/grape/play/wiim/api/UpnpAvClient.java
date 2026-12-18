package com.grape.play.wiim.api;

import com.grape.play.wiim.control.WiiMCommandResult;
import com.grape.play.wiim.discovery.DeviceDescriptionParser;
import com.grape.play.wiim.model.WiiMAudioInfo;
import com.grape.play.wiim.model.WiiMTrackMetadata;
import java.io.IOException;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal standard UPnP AV control point for ONE renderer (AVTransport + optional RenderingControl), used for non-LinkPlay devices such as JBL or
 * Yamaha MusicCast. Read: transport state, position/duration, track metadata (DIDL-Lite), volume, mute. Control: play/pause/next/previous/seek/volume/mute.
 * Blocking, never throws (read methods return null/-1, commands return a [WiiMCommandResult]). Plain HTTP on the private LAN only.
 */
public final class UpnpAvClient {
    /** Seam for the SOAP call (tests use a fake). */
    public interface Soap { String call(String serviceType, String controlPath, String action, String bodyXml) throws IOException; }

    /** One reading of AVTransport state. Times in ms, -1 unknown. */
    public static final class Position {
        public final String state; public final long relMs, durMs; public final WiiMTrackMetadata track; public final WiiMAudioInfo audio;
        Position(String state, long relMs, long durMs, WiiMTrackMetadata track, WiiMAudioInfo audio) { this.state = state; this.relMs = relMs; this.durMs = durMs; this.track = track; this.audio = audio; }
    }

    private static final int TIMEOUT = 3000, MAX = 512 * 1024;
    private static final int F = Pattern.DOTALL | Pattern.CASE_INSENSITIVE;
    private final Soap soap; private final String avtType, avtPath, rcType, rcPath;

    UpnpAvClient(Soap soap, String avtType, String avtPath, String rcType, String rcPath) { this.soap = soap; this.avtType = avtType; this.avtPath = avtPath; this.rcType = rcType; this.rcPath = rcPath; }
    public static UpnpAvClient forTest(Soap soap, String avtType, String avtPath, String rcType, String rcPath) { return new UpnpAvClient(soap, avtType, avtPath, rcType, rcPath); }

    /** Builds a client from a parsed description fetched at [location]. Null if the device has no AVTransport or its control URLs do not stay on the same host. */
    public static UpnpAvClient create(String location, DeviceDescriptionParser.Description d) {
        try {
            final URL base = new URL(d.urlBase.isEmpty() ? location : d.urlBase), loc = new URL(location);
            String at = d.serviceType(":service:AVTransport:"), rt = d.serviceType(":service:RenderingControl:");
            if (at.isEmpty()) return null;
            final String host = loc.getHost(); final int port = loc.getPort() > 0 ? loc.getPort() : 80;
            URL a = new URL(base, d.controlUrls.get(at));
            String rp = rt.isEmpty() ? "" : resolve(base, d.controlUrls.get(rt), host);
            String ap = resolve(base, d.controlUrls.get(at), host);
            if (a.getHost().isEmpty() || ap.isEmpty()) return null;
            final int ap2 = a.getPort() > 0 ? a.getPort() : port;
            Soap s = (type, path, action, body) -> JdkPlainHttp.soap(host, path.equals(ap) ? ap2 : port, path, type, action, body, TIMEOUT, MAX);
            return new UpnpAvClient(s, at, ap, rt, rp);
        } catch (Exception e) { return null; }
    }
    private static String resolve(URL base, String ctl, String host) throws IOException {
        if (ctl == null) return "";
        URL u = new URL(base, ctl);
        if (!u.getHost().equals(host)) return "";
        return u.getFile();
    }

    public boolean hasVolume() { return !rcType.isEmpty() && !rcPath.isEmpty(); }

    // ---------- reads ----------
    /** AVTransport state ("PLAYING", "PAUSED_PLAYBACK", "STOPPED", "TRANSITIONING", "NO_MEDIA_PRESENT"), or null when unreachable. */
    public String transportState() {
        try { String s = tag(soap.call(avtType, avtPath, "GetTransportInfo", "<InstanceID>0</InstanceID>"), "CurrentTransportState"); return s.isEmpty() ? null : s; }
        catch (Exception e) { return null; }
    }
    public Position position(String state) {
        try {
            String r = soap.call(avtType, avtPath, "GetPositionInfo", "<InstanceID>0</InstanceID>");
            String didl = unescape(tag(r, "TrackMetaData"));
            WiiMTrackMetadata m = new WiiMTrackMetadata(clean(unescape(tag(didl, "title"))), clean(unescape(tag(didl, "artist"))), clean(unescape(tag(didl, "album"))), clean(unescape(tag(didl, "albumArtURI"))));
            return new Position(state, parseTime(tag(r, "RelTime")), parseTime(tag(r, "TrackDuration")), m, audio(didl));
        } catch (Exception e) { return null; }
    }
    /** 0..100, or -1 when there is no RenderingControl or it fails. */
    public int volume() {
        if (!hasVolume()) return -1;
        try { return clampVol(Integer.parseInt(tag(soap.call(rcType, rcPath, "GetVolume", "<InstanceID>0</InstanceID><Channel>Master</Channel>"), "CurrentVolume").trim())); }
        catch (Exception e) { return -1; }
    }
    public int mute() {
        if (!hasVolume()) return -1;
        try { String v = tag(soap.call(rcType, rcPath, "GetMute", "<InstanceID>0</InstanceID><Channel>Master</Channel>"), "CurrentMute").trim(); return v.equals("1") || v.equalsIgnoreCase("true") ? 1 : 0; }
        catch (Exception e) { return -1; }
    }

    // ---------- commands ----------
    public WiiMCommandResult play() { return cmd(avtType, avtPath, "Play", "<InstanceID>0</InstanceID><Speed>1</Speed>"); }
    public WiiMCommandResult pause() { return cmd(avtType, avtPath, "Pause", "<InstanceID>0</InstanceID>"); }
    public WiiMCommandResult next() { return cmd(avtType, avtPath, "Next", "<InstanceID>0</InstanceID>"); }
    public WiiMCommandResult previous() { return cmd(avtType, avtPath, "Previous", "<InstanceID>0</InstanceID>"); }
    public WiiMCommandResult seekMs(long ms) { return cmd(avtType, avtPath, "Seek", "<InstanceID>0</InstanceID><Unit>REL_TIME</Unit><Target>" + formatTime(ms) + "</Target>"); }
    public WiiMCommandResult setVolume(int v) { return !hasVolume() ? WiiMCommandResult.UNSUPPORTED : cmd(rcType, rcPath, "SetVolume", "<InstanceID>0</InstanceID><Channel>Master</Channel><DesiredVolume>" + clampVol(v) + "</DesiredVolume>"); }
    public WiiMCommandResult setMute(boolean on) { return !hasVolume() ? WiiMCommandResult.UNSUPPORTED : cmd(rcType, rcPath, "SetMute", "<InstanceID>0</InstanceID><Channel>Master</Channel><DesiredMute>" + (on ? 1 : 0) + "</DesiredMute>"); }

    /**
     * Plays a library track: SetAVTransportURI (with DIDL-Lite metadata when [itemXml] is the raw &lt;item&gt; of the media server) then Play.
     * Only http URLs on the private LAN are accepted. Result of the first failing step.
     */
    public WiiMCommandResult playUri(String url, String itemXml) {
        try { URL u = new URL(url); if (!u.getProtocol().equals("http") || !WiiMEndpointResolver.isPrivateLanHost(u.getHost())) return WiiMCommandResult.FAILED; }
        catch (IOException e) { return WiiMCommandResult.FAILED; }
        String didl = itemXml == null || itemXml.isEmpty() ? "" : DIDL_OPEN + itemXml + "</DIDL-Lite>";
        WiiMCommandResult r = cmd(avtType, avtPath, "SetAVTransportURI", "<InstanceID>0</InstanceID><CurrentURI>" + esc(url) + "</CurrentURI><CurrentURIMetaData>" + esc(didl) + "</CurrentURIMetaData>");
        return r != WiiMCommandResult.OK ? r : play();
    }
    private static final String DIDL_OPEN = "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\" xmlns:dlna=\"urn:schemas-dlna-org:metadata-1-0/\">";

    private WiiMCommandResult cmd(String type, String path, String action, String body) {
        try { soap.call(type, path, action, body); return WiiMCommandResult.OK; }
        catch (IOException e) { String m = String.valueOf(e.getMessage()); return m.startsWith("HTTP ") ? (m.equals("HTTP 401") || m.equals("HTTP 405") || m.equals("HTTP 501") ? WiiMCommandResult.UNSUPPORTED : WiiMCommandResult.FAILED) : m.equals("not allowed") ? WiiMCommandResult.FAILED : WiiMCommandResult.UNREACHABLE; }
        catch (RuntimeException e) { return WiiMCommandResult.FAILED; }
    }

    // ---------- helpers (package-visible for tests) ----------
    static int clampVol(int v) { return Math.max(0, Math.min(100, v)); }
    static String tag(String xml, String name) {
        Matcher m = Pattern.compile("<(?:[A-Za-z0-9_]+:)?" + name + "(?:\\s[^>]*)?>(.*?)</(?:[A-Za-z0-9_]+:)?" + name + ">", F).matcher(xml == null ? "" : xml);
        return m.find() ? m.group(1).trim() : "";
    }
    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;"); }
    static String unescape(String s) { return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&"); }
    private static String clean(String s) { String t = s.trim(); return t.equalsIgnoreCase("NOT_IMPLEMENTED") || t.equalsIgnoreCase("unknown") ? "" : (t.length() > 300 ? t.substring(0, 300) : t); }
    /** "H:MM:SS" or "H:MM:SS.fff" -> ms; "NOT_IMPLEMENTED"/garbage -> -1. */
    static long parseTime(String t) {
        Matcher m = Pattern.compile("^\\s*(\\d{1,3}):(\\d{2}):(\\d{2})(?:[.,](\\d{1,3}))?").matcher(t == null ? "" : t);
        if (!m.find()) return -1;
        long ms = (Long.parseLong(m.group(1)) * 3600 + Long.parseLong(m.group(2)) * 60 + Long.parseLong(m.group(3))) * 1000;
        if (m.group(4) != null) { String f = (m.group(4) + "00").substring(0, 3); ms += Long.parseLong(f); }
        return ms;
    }
    static String formatTime(long ms) { long s = Math.max(0, ms) / 1000; return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60); }
    /** sampleFrequency / bitsPerSample / bitrate (bytes per second in DIDL-Lite) from the first <res>. */
    static WiiMAudioInfo audio(String didl) {
        Matcher m = Pattern.compile("<res\\s([^>]*)>", F).matcher(didl);
        if (!m.find()) return WiiMAudioInfo.UNKNOWN;
        String a = m.group(1);
        return new WiiMAudioInfo(attr(a, "sampleFrequency"), attr(a, "bitsPerSample"), attr(a, "bitrate") * 8 / 1000);
    }
    private static int attr(String a, String n) {
        Matcher m = Pattern.compile(n + "\\s*=\\s*\"(\\d{1,9})\"", F).matcher(a);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }
}
