package com.grape.play.wiim.device;

import com.grape.play.wiim.api.MiniJson;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Thread-safe registry keyed by uuid. Persistence is a JSON string owned by the caller (the module's own prefs file, never `renderers`). */
public final class WiiMDeviceRegistry {
    public static final int MAX = 16;
    private final Map<String, WiiMDevice> byUuid = new LinkedHashMap<>();

    /** Inserts or updates by uuid. A changed host just replaces the cached address. Oldest-seen entries are dropped beyond MAX. Devices with blank uuid are ignored. */
    public synchronized WiiMDevice upsert(WiiMDevice d) {
        if (d == null || d.uuid == null || d.uuid.trim().isEmpty() || d.host == null) return null;
        WiiMDevice old = byUuid.get(d.uuid);
        WiiMDevice n = (old != null && d.certSha256 == null) ? d.withCert(old.certSha256) : d;
        byUuid.put(d.uuid, n);
        while (byUuid.size() > MAX) {
            String oldest = null; long t = Long.MAX_VALUE;
            for (WiiMDevice x : byUuid.values()) if (x.lastSeenMs < t) { t = x.lastSeenMs; oldest = x.uuid; }
            if (oldest == null || oldest.equals(d.uuid)) break;
            byUuid.remove(oldest);
        }
        return n;
    }
    public synchronized WiiMDevice get(String uuid) { return byUuid.get(uuid); }
    public synchronized WiiMDevice byHost(String host) { for (WiiMDevice d : byUuid.values()) if (d.host.equals(host)) return d; return null; }
    public synchronized boolean remove(String uuid) { return byUuid.remove(uuid) != null; }
    public synchronized List<WiiMDevice> all() { return Collections.unmodifiableList(new ArrayList<>(byUuid.values())); }
    public synchronized int size() { return byUuid.size(); }

    public synchronized String toJson() {
        StringBuilder b = new StringBuilder("{\"v\":1,\"devices\":[");
        boolean first = true;
        for (WiiMDevice d : byUuid.values()) {
            if (!first) b.append(','); first = false;
            b.append("{\"uuid\":").append(q(d.uuid)).append(",\"name\":").append(q(d.name)).append(",\"host\":").append(q(d.host)).append(",\"fw\":").append(q(d.firmware))
             .append(",\"project\":").append(q(d.project)).append(",\"cert\":").append(q(d.certSha256 == null ? "" : d.certSha256)).append(",\"seen\":").append(d.lastSeenMs).append(",\"loc\":").append(q(d.location)).append('}');
        }
        return b.append("]}").toString();
    }
    /** Tolerant: bad input yields an empty registry; bad entries are skipped. */
    public static WiiMDeviceRegistry fromJson(String json) {
        WiiMDeviceRegistry r = new WiiMDeviceRegistry();
        Map<String, Object> o = MiniJson.asObject(MiniJson.tryParse(json));
        if (o == null || !(o.get("devices") instanceof List)) return r;
        for (Object e : (List<?>) o.get("devices")) {
            Map<String, Object> m = MiniJson.asObject(e);
            if (m == null) continue;
            String cert = s(m, "cert");
            long seen = m.get("seen") instanceof Double ? ((Double) m.get("seen")).longValue() : 0L;
            r.upsert(new WiiMDevice(s(m, "uuid"), s(m, "name"), s(m, "host"), s(m, "fw"), s(m, "project"), cert.isEmpty() ? null : cert, seen, s(m, "loc")));
        }
        return r;
    }
    private static String s(Map<String, Object> m, String k) { Object v = m.get(k); return v instanceof String ? (String) v : ""; }
    private static String q(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c == '"' || c == '\\') b.append('\\').append(c); else if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
        return b.append('"').toString();
    }
}
