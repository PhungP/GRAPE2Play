package com.grape.play.wiim;

import com.grape.play.wiim.api.UpnpAvClient;
import com.grape.play.wiim.api.UpnpContentClient;
import com.grape.play.wiim.api.WiiMPresetClient;
import com.grape.play.wiim.model.WiiMPreset;
import com.grape.play.wiim.control.WiiMCommandResult;
import java.io.IOException;
import java.util.*;

/** Music library (UPnP ContentDirectory) browsing + playing a library track on a renderer. */
final class WiiMLibraryTests {
    static void check(boolean ok, String n) { WiiMTests.check(ok, n); }
    static void eq(Object a, Object b, String n) { WiiMTests.eq(a, b, n); }

    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
    static final String DIDL = "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">"
        + "<container id=\"1$5\" parentID=\"1\" childCount=\"12\" restricted=\"1\"><dc:title>Rock &amp; Roll</dc:title><upnp:class>object.container</upnp:class></container>"
        + "<item id=\"t1\" parentID=\"1$5\" restricted=\"1\"><dc:title>Hotel California</dc:title><upnp:artist>Eagles</upnp:artist><upnp:album>Hotel</upnp:album><upnp:albumArtURI>http://10.0.0.5:9000/art/1.jpg</upnp:albumArtURI>"
        + "<res protocolInfo=\"http-get:*:audio/flac:*\" duration=\"0:06:30.000\">http://10.0.0.5:9000/t/1.flac?a=1&amp;b=2</res><upnp:class>object.item.audioItem.musicTrack</upnp:class></item>"
        + "<item id=\"t2\" parentID=\"1$5\"><dc:title>No Url</dc:title></item>"
        + "<item id=\"t3\" parentID=\"1$5\"><dc:title>Remote</dc:title><res protocolInfo=\"http-get:*:audio/mpeg:*\">https://cdn.example.com/x.mp3</res></item></DIDL-Lite>";
    static String browseReply(String didl, int returned, int total) {
        return "<s:Envelope><s:Body><u:BrowseResponse><Result>" + esc(didl) + "</Result><NumberReturned>" + returned + "</NumberReturned><TotalMatches>" + total + "</TotalMatches><UpdateID>1</UpdateID></u:BrowseResponse></s:Body></s:Envelope>";
    }

    static void run() {
        final List<String> log = new ArrayList<>();
        UpnpContentClient c = UpnpContentClient.forTest((t, p, a, b) -> { log.add(p + " " + a + " " + b); return browseReply(DIDL, 4, 40); }, "urn:schemas-upnp-org:service:ContentDirectory:1", "/cd/ctl");
        UpnpContentClient.Page pg = c.browse("1$5", 20, 100);
        check(pg != null, "library: browse parses");
        if (pg != null) {
            eq(pg.entries.size(), 4, "library: 4 rows"); eq(pg.total, 40, "library: TotalMatches");
            UpnpContentClient.Entry f = pg.entries.get(0), t = pg.entries.get(1);
            check(f.container && f.id.equals("1$5") && f.title.equals("Rock & Roll") && f.childCount == 12 && !f.playable(), "library: container row");
            check(!t.container && t.playable() && t.title.equals("Hotel California") && t.artist.equals("Eagles") && t.album.equals("Hotel"), "library: track metadata");
            eq(t.url, "http://10.0.0.5:9000/t/1.flac?a=1&b=2", "library: res url unescaped"); eq(t.durationMs, 390000L, "library: duration");
            eq(t.artUrl, "http://10.0.0.5:9000/art/1.jpg", "library: art url"); check(t.itemXml.startsWith("<item id=\"t1\"") && t.itemXml.endsWith("</item>"), "library: raw item kept");
            check(!pg.entries.get(2).playable(), "library: item without res not playable"); check(!pg.entries.get(3).playable(), "library: https res refused");
        }
        check(log.get(0).contains("/cd/ctl Browse") && log.get(0).contains("<ObjectID>1$5</ObjectID>") && log.get(0).contains("BrowseDirectChildren") && log.get(0).contains("<StartingIndex>20</StartingIndex>") && log.get(0).contains("<RequestedCount>100</RequestedCount>"), "library: browse body");
        // read-only Search used to find a queue track's current cover
        final String did = "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">"
            + "<item id=\"a\" parentID=\"p\"><dc:title>Huế Mù Sương</dc:title><upnp:artist>Hương Lan</upnp:artist><upnp:album>Huế Mù Sương</upnp:album><upnp:albumArtURI>http://10.0.0.5:8200/AlbumArt/1-1.jpg</upnp:albumArtURI><res protocolInfo=\"http-get:*:audio/flac:*\">http://10.0.0.5:8200/MediaItems/1.flac</res></item>"
            + "<item id=\"b\" parentID=\"p\"><dc:title>Huế Mù Sương</dc:title><upnp:artist>Khác</upnp:artist><upnp:album>Khác</upnp:album><upnp:albumArtURI>http://10.0.0.5:8200/AlbumArt/2-2.jpg</upnp:albumArtURI><res protocolInfo=\"http-get:*:audio/flac:*\">http://10.0.0.5:8200/MediaItems/2.flac</res></item>"
            + "<item id=\"c\" parentID=\"p\"><dc:title>Huế Mù Sương (live)</dc:title><upnp:albumArtURI>http://10.0.0.5:8200/AlbumArt/3-3.jpg</upnp:albumArtURI><res protocolInfo=\"http-get:*:audio/flac:*\">http://10.0.0.5:8200/MediaItems/3.flac</res></item></DIDL-Lite>";
        final List<String> slog = new ArrayList<>();
        UpnpContentClient sc = UpnpContentClient.forTest((t2, p, a, b) -> { slog.add(a + " " + b); return "<u:SearchResponse><Result>" + esc(did) + "</Result><NumberReturned>3</NumberReturned><TotalMatches>3</TotalMatches></u:SearchResponse>"; }, "urn:schemas-upnp-org:service:ContentDirectory:1", "/ctl/ContentDir");
        UpnpContentClient.Page sp = sc.searchTitle("Tên \"lạ\" & <x>", 20);
        check(sp != null && sp.entries.size() == 3, "search: parses results");
        check(slog.get(0).startsWith("Search ") && slog.get(0).contains("dc:title contains &quot;Tên \\&quot;lạ\\&quot; &amp; &lt;x&gt;&quot;"), "search: criteria quoted + xml-escaped");
        eq(UpnpContentClient.pickArts(sp.entries, "Huế Mù Sương", "Hương Lan", "Huế Mù Sương").toString(), "[http://10.0.0.5:8200/AlbumArt/1-1.jpg]", "pickArts: artist+album rank, exact title only");
        eq(UpnpContentClient.pickArts(sp.entries, "Huế Mù Sương", "Ai đó", "").size(), 0, "pickArts: several matches, none fits -> none");
        eq(UpnpContentClient.pickArts(sp.entries, "huế mù sương (LIVE)", "", "").toString(), "[http://10.0.0.5:8200/AlbumArt/3-3.jpg]", "pickArts: lone exact title accepted");
        eq(UpnpContentClient.pickArts(sp.entries, "Không có", "", "").size(), 0, "pickArts: no match -> none");
        final String dup = "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">"
            + "<item id=\"a\" parentID=\"p\"><dc:title>Mẹ Gò Công</dc:title><upnp:artist>Hương Lan</upnp:artist><upnp:album>Sa Mưa Giông</upnp:album><upnp:albumArtURI>http://10.0.0.5:8200/AlbumArt/9-1.jpg</upnp:albumArtURI><res protocolInfo=\"http-get:*:audio/flac:*\">http://10.0.0.5:8200/MediaItems/1.flac</res></item>"
            + "<item id=\"b\" parentID=\"p\"><dc:title>Mẹ Gò Công</dc:title><upnp:artist>Hương Lan</upnp:artist><upnp:album>Sa Mưa Giông</upnp:album><upnp:albumArtURI>http://10.0.0.5:8200/AlbumArt/9-2.jpg</upnp:albumArtURI><res protocolInfo=\"http-get:*:audio/flac:*\">http://10.0.0.5:8200/MediaItems/2.flac</res></item></DIDL-Lite>";
        UpnpContentClient.Page dp = UpnpContentClient.forTest((t2, p, a, b) -> "<u:SearchResponse><Result>" + esc(dup) + "</Result><NumberReturned>2</NumberReturned><TotalMatches>2</TotalMatches></u:SearchResponse>", "x", "/c").searchTitle("Mẹ Gò Công", 20);
        eq(UpnpContentClient.pickArts(dp.entries, "Mẹ Gò Công", "Hương Lan", "Sa Mưa Giông").size(), 2, "pickArts: duplicate track -> both covers offered in order");
        check(UpnpContentClient.forTest((t2, p, a, b) -> { throw new IOException("HTTP 401"); }, "x", "/c").searchTitle("x", 5) == null, "search: failure -> null");
        check(UpnpContentClient.forTest((t2, p, a, b) -> { throw new IOException("HTTP 500"); }, "x", "/c").browse("0", 0, 10) == null, "library: failure -> null");
        check(UpnpContentClient.forTest((t2, p, a, b) -> "garbage", "x", "/c").browse("0", 0, 10) == null, "library: garbage -> null");
        UpnpContentClient.Page empty = UpnpContentClient.forTest((t2, p, a, b) -> "<u:BrowseResponse><Result></Result><NumberReturned>0</NumberReturned><TotalMatches>0</TotalMatches></u:BrowseResponse>", "x", "/c").browse("0", 0, 10);
        check(empty != null && empty.entries.isEmpty(), "library: empty folder is a page, not an error");
        check(UpnpContentClient.forTest((t2, p, a, b) -> { log.add(b); return browseReply(DIDL, 0, 0); }, "x", "/c").browse("a<b&c", 0, 10) != null && log.get(log.size() - 1).contains("a&lt;b&amp;c"), "library: object id escaped");

        // play a library track on a renderer
        final List<String> av = new ArrayList<>();
        UpnpAvClient r = UpnpAvClient.forTest((t2, p, a, b) -> { av.add(a + " " + b); return "<ok/>"; }, "urn:schemas-upnp-org:service:AVTransport:1", "/AVT", "", "");
        String item = "<item id=\"t1\"><dc:title>A &amp; B</dc:title><res protocolInfo=\"http-get:*:audio/flac:*\">http://10.0.0.5:9000/t.flac?a=1&amp;b=2</res></item>";
        eq(r.playUri("http://10.0.0.5:9000/t.flac?a=1&b=2", item), WiiMCommandResult.OK, "play: OK");
        eq(av.size(), 2, "play: two calls");
        check(av.get(0).startsWith("SetAVTransportURI") && av.get(0).contains("<CurrentURI>http://10.0.0.5:9000/t.flac?a=1&amp;b=2</CurrentURI>"), "play: URI escaped");
        check(av.get(0).contains("&lt;DIDL-Lite") && av.get(0).contains("&lt;dc:title&gt;A &amp;amp; B&lt;/dc:title&gt;") && av.get(0).contains("xmlns:dc="), "play: DIDL metadata escaped with namespaces");
        check(av.get(1).startsWith("Play "), "play: Play after SetAVTransportURI");
        av.clear(); eq(r.playUri("http://10.0.0.5/x.mp3", ""), WiiMCommandResult.OK, "play: no metadata ok"); check(av.get(0).contains("<CurrentURIMetaData></CurrentURIMetaData>"), "play: empty metadata");
        av.clear(); eq(r.playUri("https://10.0.0.5/x.mp3", ""), WiiMCommandResult.FAILED, "play: https refused"); eq(r.playUri("http://8.8.8.8/x.mp3", ""), WiiMCommandResult.FAILED, "play: public host refused"); eq(av.size(), 0, "play: nothing sent when refused");
        UpnpAvClient bad = UpnpAvClient.forTest((t2, p, a, b) -> { throw new IOException("HTTP 500"); }, "t", "/AVT", "", "");
        eq(bad.playUri("http://10.0.0.5/x.mp3", ""), WiiMCommandResult.FAILED, "play: SetAVTransportURI fault -> FAILED");
    
        presets();
    }

    static void presets() {
        final List<String> req = new ArrayList<>();
        String json = "{\"preset_num\":12,\"preset_list\":[{\"number\":1,\"name\":\"Radio Paradise\",\"url\":\"http://x\",\"source\":\"RadioNet\",\"picurl\":\"http://img/1.jpg\"},{\"number\":2,\"name\":\"\",\"url\":\"\"},{\"number\":3,\"name\":\"Jazz\",\"source\":\"Spotify\",\"picurl\":\"javascript:x\"},{\"number\":99,\"name\":\"Bad\"}]}";
        WiiMPresetClient pc = new WiiMPresetClient(p -> { req.add(p); return json; });
        List<WiiMPreset> l = pc.fetch();
        eq(l.size(), 2, "preset: empty and out-of-range slots skipped");
        if (l.size() == 2) { check(l.get(0).number == 1 && l.get(0).name.equals("Radio Paradise") && l.get(0).source.equals("RadioNet") && l.get(0).picUrl.equals("http://img/1.jpg"), "preset: fields"); eq(l.get(1).picUrl, "", "preset: non-http art dropped"); eq(l.get(1).number, 3, "preset: number kept"); }
        eq(req.get(0), "/httpapi.asp?command=getPresetInfo", "preset: request");
        check(new WiiMPresetClient(p -> "unknown command").fetch().isEmpty(), "preset: unsupported -> empty");
        check(new WiiMPresetClient(p -> { throw new IOException("x"); }).fetch().isEmpty(), "preset: network error -> empty");
        check(new WiiMPresetClient(p -> "{\"preset_list\":\"x\"}").fetch().isEmpty(), "preset: bad shape -> empty");
        req.clear();
        eq(new WiiMPresetClient(p -> { req.add(p); return "OK"; }).play(3), WiiMCommandResult.OK, "preset: play OK");
        eq(req.get(0), "/httpapi.asp?command=MCUKeyShortClick:3", "preset: play request");
        eq(new WiiMPresetClient(p -> "unknown command").play(1), WiiMCommandResult.UNSUPPORTED, "preset: play unsupported");
        eq(new WiiMPresetClient(p -> "failed").play(1), WiiMCommandResult.FAILED, "preset: play failed");
        eq(new WiiMPresetClient(p -> { throw new IOException("x"); }).play(1), WiiMCommandResult.UNREACHABLE, "preset: play unreachable");
        req.clear(); eq(new WiiMPresetClient(p -> { req.add(p); return "OK"; }).play(0), WiiMCommandResult.FAILED, "preset: 0 refused"); eq(new WiiMPresetClient(p -> "OK").play(21), WiiMCommandResult.FAILED, "preset: 21 refused"); eq(req.size(), 0, "preset: nothing sent");
    }
}
