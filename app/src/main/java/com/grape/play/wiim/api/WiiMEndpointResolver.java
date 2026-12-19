package com.grape.play.wiim.api;

import java.nio.charset.StandardCharsets;

/** Builds httpapi.asp request paths. Pure string logic, validates arguments, never touches the network. */
public final class WiiMEndpointResolver {
    private WiiMEndpointResolver() {}
    public static final String PATH = "/httpapi.asp?command=";

    public static final String GET_STATUS_EX = "getStatusEx";
    public static final String GET_PLAYER_STATUS = "getPlayerStatus";
    public static final String GET_META_INFO = "getMetaInfo";
    public static final String GET_PRESET_INFO = "getPresetInfo";
    /** Presses preset key [n] (1-based, 1..20). */
    public static String presetKey(int n) {
        if (n < 1 || n > 20) throw new IllegalArgumentException("preset out of range");
        return "MCUKeyShortClick:" + n;
    }

    /**
     * Queue/library art of a track served by the device's OWN media server (e.g. its USB-disk DLNA server) is announced as http://127.0.0.1:8200/...:
     * loopback from the device's point of view. Re-points such a URL at the device's LAN address; any other URL is returned unchanged.
     */
    public static String rebaseLoopbackArt(String url, String deviceHost) {
        if (url == null || deviceHost == null || !isPrivateLanHost(deviceHost)) return url;
        for (String lo : new String[] { "http://127.0.0.1", "http://localhost" }) {
            if (url.startsWith(lo) && (url.length() == lo.length() || url.charAt(lo.length()) == ':' || url.charAt(lo.length()) == '/'))
                return "http://" + deviceHost + url.substring(lo.length());
        }
        return url;
    }

    /** Percent-encodes everything except unreserved characters and ':' (the API uses raw colons as separators). */
    public static String request(String command) {
        if (command == null || command.isEmpty() || command.length() > 512) throw new IllegalArgumentException("bad command");
        StringBuilder b = new StringBuilder(PATH);
        for (byte x : command.getBytes(StandardCharsets.UTF_8)) {
            int c = x & 0xFF;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '.' || c == '_' || c == '~' || c == ':') b.append((char) c);
            else b.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16))).append(Character.toUpperCase(Character.forDigit(c & 15, 16)));
        }
        return b.toString();
    }

    // Commands that are named in the official PDF's link list (see docs/WIIM_MODE_API_RESEARCH.md). Argument syntax still to be confirmed on a device.
    public static String resume() { return "setPlayerCmd:resume"; }
    public static String pause() { return "setPlayerCmd:pause"; }
    public static String togglePause() { return "setPlayerCmd:onepause"; }
    public static String next() { return "setPlayerCmd:next"; }
    public static String prev() { return "setPlayerCmd:prev"; }
    public static String seekSeconds(long seconds) {
        if (seconds < 0 || seconds > 24L * 3600) throw new IllegalArgumentException("seek out of range");
        return "setPlayerCmd:seek:" + seconds;
    }
    public static String volume(int percent) { return "setPlayerCmd:vol:" + Math.max(0, Math.min(100, percent)); }
    public static String mute(boolean on) { return "setPlayerCmd:mute:" + (on ? 1 : 0); }
    public static String loopMode(int raw) {
        if (raw < -1 || raw > 5) throw new IllegalArgumentException("loopmode out of range");
        return "setPlayerCmd:loopmode:" + raw;
    }

    /** True for RFC1918 (10/8, 172.16/12, 192.168/16) and link-local 169.254/16 IPv4 literals. Hostnames and everything else: false. */
    public static boolean isPrivateLanHost(String host) {
        if (host == null) return false;
        String[] p = host.split("\\.", -1);
        if (p.length != 4) return false;
        int[] o = new int[4];
        for (int k = 0; k < 4; k++) {
            if (p[k].isEmpty() || p[k].length() > 3) return false;
            for (int j = 0; j < p[k].length(); j++) if (p[k].charAt(j) < '0' || p[k].charAt(j) > '9') return false;
            o[k] = Integer.parseInt(p[k]);
            if (o[k] > 255) return false;
        }
        return o[0] == 10 || (o[0] == 172 && o[1] >= 16 && o[1] <= 31) || (o[0] == 192 && o[1] == 168) || (o[0] == 169 && o[1] == 254);
    }
}
