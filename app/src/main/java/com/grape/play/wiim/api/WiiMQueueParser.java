package com.grape.play.wiim.api;

import com.grape.play.wiim.model.WiiMQueue;
import com.grape.play.wiim.model.WiiMQueueTrack;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the PlayQueue UPnP `BrowseQueue` SOAP reply. Layering seen on a real WiiM Ultra: the SOAP element text is an XML-escaped PlayList document;
 * each track's Metadata is an XML-escaped DIDL-Lite document; DIDL text values are escaped once more. Never throws: returns null if it is not a queue.
 */
public final class WiiMQueueParser {
    private WiiMQueueParser() {}
    public static final int MAX_TRACKS = 1000;
    private static final Pattern CONTEXT = Pattern.compile("<QueueContext>(.*?)</QueueContext>", Pattern.DOTALL);
    private static final Pattern TRACK = Pattern.compile("<Track(\\d+)>(.*?)</Track\\1>", Pattern.DOTALL);

    static String unescape(String s) {
        if (s == null || s.indexOf('&') < 0) return s == null ? "" : s;
        StringBuilder o = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            char c = s.charAt(i);
            int e = c == '&' ? s.indexOf(';', i) : -1;
            if (e < 0 || e - i > 10) { o.append(c); i++; continue; }
            String n = s.substring(i + 1, e); String r = null;
            switch (n) { case "lt": r = "<"; break; case "gt": r = ">"; break; case "amp": r = "&"; break; case "quot": r = "\""; break; case "apos": r = "'"; break; default:
                try { if (n.startsWith("#x") || n.startsWith("#X")) r = new String(Character.toChars(Integer.parseInt(n.substring(2), 16))); else if (n.startsWith("#")) r = new String(Character.toChars(Integer.parseInt(n.substring(1)))); } catch (RuntimeException ex) { r = null; } }
            if (r == null) { o.append(c); i++; } else { o.append(r); i = e + 1; }
        }
        return o.toString();
    }

    private static String tag(String xml, String name) {
        Matcher m = Pattern.compile("<" + Pattern.quote(name) + "(?:\\s[^>]*)?>(.*?)</" + Pattern.quote(name) + ">", Pattern.DOTALL).matcher(xml);
        return m.find() ? m.group(1) : "";
    }
    private static String text(String xml, String name) { return WiiMResponseParser.clean(unescape(tag(xml, name)).trim()); }
    private static int intOf(String s, int def) { try { return Integer.parseInt(s.trim()); } catch (RuntimeException e) { return def; } }

    /** "h:mm:ss" or "mm:ss" or plain ms digits ("309893" as in res@duration) → ms; -1 if empty/invalid. */
    static long duration(String s) {
        if (s == null || s.trim().isEmpty()) return -1;
        s = s.trim();
        try {
            if (s.indexOf(':') < 0) return Long.parseLong(s);
            String[] p = s.split(":"); double sec = 0; for (String x : p) sec = sec * 60 + Double.parseDouble(x);
            return (long) (sec * 1000);
        } catch (RuntimeException e) { return -1; }
    }

    public static WiiMQueue parse(String soap) {
        if (soap == null) return null;
        Matcher c = CONTEXT.matcher(soap);
        if (!c.find()) return null;
        String ctx = unescape(c.group(1));
        if (!ctx.contains("<PlayList>")) return null;
        String info = tag(ctx, "ListInfo");
        List<WiiMQueueTrack> out = new ArrayList<>();
        Matcher t = TRACK.matcher(tag(ctx, "Tracks"));
        while (t.find() && out.size() < MAX_TRACKS) {
            String body = t.group(2);
            String didl = unescape(tag(body, "Metadata"));
            String res = didl; Matcher rm = Pattern.compile("<res\\s[^>]*duration=\"([^\"]*)\"").matcher(res);
            long dur = rm.find() ? duration(rm.group(1)) : -1;
            if (dur < 0) dur = duration(tag(didl, "duration"));
            String art = text(didl, "upnp:albumArtURI");
            if (!(art.startsWith("http://") || art.startsWith("https://"))) art = "";
            out.add(new WiiMQueueTrack(intOf(t.group(1), out.size() + 1), text(body, "Id"), text(didl, "dc:title"), text(didl, "upnp:artist"), text(didl, "upnp:album"), art, dur));
        }
        int total = intOf(tag(info, "TotalNumber"), out.size());
        return new WiiMQueue(text(ctx, "ListName"), text(info, "SourceName"), Math.max(total, out.size()), intOf(tag(info, "LastPlayIndex"), 0), out);
    }
}
