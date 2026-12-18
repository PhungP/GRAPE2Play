package com.grape.play.wiim;

import com.grape.play.wiim.api.UpnpAvClient;
import com.grape.play.wiim.api.UpnpContentClient;
import com.grape.play.wiim.control.WiiMCommandResult;
import com.grape.play.wiim.discovery.MediaServerDiscovery;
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
    static final String SERVER_DESC = "<root><device><friendlyName>NAS Music</friendlyName><UDN>uuid:srv-1</UDN><serviceList><service><serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType><controlURL>/cd/ctl</controlURL></service></serviceList></device></root>";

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
        check(UpnpContentClient.forTest((t2, p, a, b) -> { throw new IOException("HTTP 500"); }, "x", "/c").browse("0", 0, 10) == null, "library: failure -> null");
        check(UpnpContentClient.forTest((t2, p, a, b) -> "garbage", "x", "/c").browse("0", 0, 10) == null, "library: garbage -> null");
        UpnpContentClient.Page empty = UpnpContentClient.forTest((t2, p, a, b) -> "<u:BrowseResponse><Result></Result><NumberReturned>0</NumberReturned><TotalMatches>0</TotalMatches></u:BrowseResponse>", "x", "/c").browse("0", 0, 10);
        check(empty != null && empty.entries.isEmpty(), "library: empty folder is a page, not an error");
        check(UpnpContentClient.forTest((t2, p, a, b) -> { log.add(b); return browseReply(DIDL, 0, 0); }, "x", "/c").browse("a<b&c", 0, 10) != null && log.get(log.size() - 1).contains("a&lt;b&amp;c"), "library: object id escaped");

        // media server discovery
        Map<String, String> locs = new LinkedHashMap<>();
        locs.put("http://10.0.0.5:9000/d.xml", "10.0.0.5"); locs.put("http://10.0.0.5:9001/d.xml", "10.0.0.5"); locs.put("http://8.8.8.8/d.xml", "8.8.8.8"); locs.put("http://10.0.0.6/r.xml", "10.0.0.6");
        MediaServerDiscovery md = new MediaServerDiscovery(null, url -> url.endsWith("r.xml") ? "<root><device><friendlyName>Speaker</friendlyName><UDN>uuid:r</UDN><serviceList><service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType><controlURL>/a</controlURL></service></serviceList></device></root>" : SERVER_DESC);
        List<MediaServerDiscovery.Server> sv = md.fromLocations(locs);
        eq(sv.size(), 1, "library: one server (dup UDN, public IP and renderer dropped)");
        if (!sv.isEmpty()) check(sv.get(0).name.equals("NAS Music") && sv.get(0).udn.equals("srv-1") && sv.get(0).host.equals("10.0.0.5"), "library: server identity");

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
    }
}
