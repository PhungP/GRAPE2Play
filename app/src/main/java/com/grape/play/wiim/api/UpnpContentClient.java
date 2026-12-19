package com.grape.play.wiim.api;

import com.grape.play.wiim.discovery.DeviceDescriptionParser;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal UPnP ContentDirectory control point for ONE media server (NAS, Plex, MinimServer, JRiver, Windows Media...): Browse (BrowseDirectChildren).
 * The library is only listed here; playing an entry is done on the renderer ([UpnpAvClient.playUri]). Blocking, never throws (null on failure). Private LAN only.
 */
public final class UpnpContentClient {
    /** One row of a folder: a sub-container or a playable item. [itemXml] is the raw DIDL-Lite &lt;item&gt; (used as renderer metadata). */
    public static final class Entry {
        public final String id, title, artist, album, artUrl, url, itemXml; public final boolean container; public final long durationMs; public final int childCount;
        Entry(String id, String title, String artist, String album, String artUrl, String url, String itemXml, boolean container, long durationMs, int childCount) {
            this.id = id; this.title = title; this.artist = artist; this.album = album; this.artUrl = artUrl; this.url = url; this.itemXml = itemXml; this.container = container; this.durationMs = durationMs; this.childCount = childCount;
        }
        public boolean playable() { return !container && !url.isEmpty(); }
    }
    public static final class Page {
        public final List<Entry> entries; public final int total;
        Page(List<Entry> entries, int total) { this.entries = Collections.unmodifiableList(entries); this.total = total; }
    }

    private static final int TIMEOUT = 8000, MAX = 3 * 1024 * 1024, MAX_ENTRIES = 500;
    private static final int F = Pattern.DOTALL | Pattern.CASE_INSENSITIVE;
    private final UpnpAvClient.Soap soap; private final String type, path;

    UpnpContentClient(UpnpAvClient.Soap soap, String type, String path) { this.soap = soap; this.type = type; this.path = path; }
    public static UpnpContentClient forTest(UpnpAvClient.Soap soap, String type, String path) { return new UpnpContentClient(soap, type, path); }

    /** Null if the server has no ContentDirectory or its control URL leaves the host of [location]. */
    public static UpnpContentClient create(String location, DeviceDescriptionParser.Description d) {
        try {
            final URL base = new URL(d.urlBase.isEmpty() ? location : d.urlBase), loc = new URL(location);
            final String t = d.serviceType(":service:ContentDirectory:");
            if (t.isEmpty()) return null;
            URL u = new URL(base, d.controlUrls.get(t));
            if (!u.getHost().equals(loc.getHost())) return null;
            final String p = u.getFile(); final String host = u.getHost(); final int port = u.getPort() > 0 ? u.getPort() : 80;
            return new UpnpContentClient((ty, pa, action, body) -> JdkPlainHttp.soap(host, port, pa, ty, action, body, TIMEOUT, MAX), t, p);
        } catch (Exception e) { return null; }
    }

    /** Children of container [id] ("0" = root), [count] rows from [start]. Null on any failure. */
    public Page browse(String id, int start, int count) {
        try {
            String body = "<ObjectID>" + UpnpAvClient.esc(id) + "</ObjectID><BrowseFlag>BrowseDirectChildren</BrowseFlag><Filter>*</Filter><StartingIndex>" + Math.max(0, start)
                    + "</StartingIndex><RequestedCount>" + Math.max(1, Math.min(count, 200)) + "</RequestedCount><SortCriteria></SortCriteria>";
            return parse(soap.call(type, path, "Browse", body));
        } catch (Exception e) { return null; }
    }

    /** Read-only ContentDirectory Search for audio items whose title contains [title]. Null on any failure or when the server has no match / no Search. */
    public Page searchTitle(String title, int count) {
        try {
            String t = title.replace("\\", "\\\\").replace("\"", "\\\"");
            String body = "<ContainerID>0</ContainerID><SearchCriteria>" + UpnpAvClient.esc("upnp:class derivedfrom \"object.item.audioItem\" and dc:title contains \"" + t + "\"")
                    + "</SearchCriteria><Filter>*</Filter><StartingIndex>0</StartingIndex><RequestedCount>" + Math.max(1, Math.min(count, 50)) + "</RequestedCount><SortCriteria></SortCriteria>";
            return parse(soap.call(type, path, "Search", body));
        } catch (Exception e) { return null; }
    }

    /**
     * Candidate covers for a queue track from Search results: the title must match exactly (case-insensitive); artist and album rank the matches.
     * Returns the distinct cover URLs of the best-ranked matches (a library often holds the same track twice, each with its own art URL: the caller tries them in order).
     * A track whose only matches share no artist/album with it while several exist is too ambiguous: empty list (placeholder stays).
     */
    public static List<String> pickArts(List<Entry> found, String title, String artist, String album) {
        List<String> out = new ArrayList<>();
        if (found == null || title == null) return out;
        int best = -1, n = 0;
        for (Entry e : found) {
            if (e.container || e.artUrl.isEmpty() || !e.title.equalsIgnoreCase(title.trim())) continue;
            n++; best = Math.max(best, score(e, artist, album));
        }
        if (n == 0 || (n > 1 && best < 1)) return out;
        for (Entry e : found) {
            if (e.container || e.artUrl.isEmpty() || !e.title.equalsIgnoreCase(title.trim()) || score(e, artist, album) != best) continue;
            if (!out.contains(e.artUrl)) out.add(e.artUrl);
        }
        return out;
    }
    private static int score(Entry e, String artist, String album) {
        return (artist != null && !artist.isEmpty() && e.artist.equalsIgnoreCase(artist.trim()) ? 1 : 0) + (album != null && !album.isEmpty() && e.album.equalsIgnoreCase(album.trim()) ? 1 : 0);
    }

    // ---------- parsing (package-visible for tests) ----------
    static Page parse(String soapReply) {
        String didl = UpnpAvClient.unescape(UpnpAvClient.tag(soapReply, "Result"));
        if (didl.isEmpty() || !didl.toLowerCase(java.util.Locale.ROOT).contains("didl-lite")) {
            return UpnpAvClient.tag(soapReply, "Result").isEmpty() && soapReply != null && soapReply.contains("BrowseResponse") ? new Page(new ArrayList<Entry>(), 0) : null;
        }
        List<Entry> out = new ArrayList<>();
        Matcher m = Pattern.compile("<(container|item)(\\s[^>]*)?>(.*?)</\\1>", F).matcher(didl);
        while (m.find() && out.size() < MAX_ENTRIES) {
            boolean container = m.group(1).equalsIgnoreCase("container");
            String attrs = m.group(2) == null ? "" : m.group(2), body = m.group(3);
            String id = attr(attrs, "id");
            if (id.isEmpty()) continue;
            String title = text(body, "title");
            if (title.isEmpty()) title = "(?)";
            String url = "", fb = ""; long dur = -1, fbDur = -1;
            Matcher rm = Pattern.compile("<res(\\s[^>]*)?>(.*?)</res>", F).matcher(body);
            while (rm.find()) {
                String ra = rm.group(1) == null ? "" : rm.group(1), u = UpnpAvClient.unescape(rm.group(2)).trim();
                if (!u.startsWith("http://")) continue;
                long d = UpnpAvClient.parseTime(attr(ra, "duration"));
                if (attr(ra, "protocolInfo").toLowerCase(java.util.Locale.ROOT).contains("audio")) { url = u; dur = d; break; }
                if (fb.isEmpty()) { fb = u; fbDur = d; }
            }
            if (url.isEmpty()) { url = fb; dur = fbDur; }
            String art = text(body, "albumArtURI"); if (!art.startsWith("http://")) art = "";
            int cc = 0; try { cc = Integer.parseInt(attr(attrs, "childCount")); } catch (RuntimeException ignored) { }
            out.add(new Entry(id, title, text(body, "artist"), text(body, "album"), art, container ? "" : url, container ? "" : "<item" + attrs + ">" + body + "</item>", container, dur, cc));
        }
        int total = out.size();
        try { total = Math.max(total, Integer.parseInt(UpnpAvClient.tag(soapReply, "TotalMatches").trim())); } catch (RuntimeException ignored) { }
        return new Page(out, total);
    }

    private static String text(String xml, String name) { String t = UpnpAvClient.unescape(UpnpAvClient.tag(xml, name)).trim(); return t.length() > 300 ? t.substring(0, 300) : t; }
    private static String attr(String attrs, String n) {
        Matcher m = Pattern.compile("(?:^|\\s)" + n + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", F).matcher(attrs);
        if (!m.find()) return "";
        return UpnpAvClient.unescape(m.group(1) != null ? m.group(1) : m.group(2));
    }
}
