package com.grape.play.wiim;

import com.grape.play.wiim.api.WiiMQueueClient;
import com.grape.play.wiim.api.WiiMQueueParser;
import com.grape.play.wiim.control.WiiMCommandResult;
import java.io.*;
import java.net.*;
import java.util.*;
import com.grape.play.wiim.model.WiiMQueue;

/** Phase 15 tests: PlayQueue BrowseQueue parsing (real captured reply) and robustness. */
final class WiiMQueueTests {
    static void check(boolean ok, String n) { WiiMTests.check(ok, n); }
    static void eq(Object a, Object b, String n) { WiiMTests.eq(a, b, n); }

    static void run() {
        try { runPlay(); } catch (Exception e) { check(false, "play tests threw " + e); }
        WiiMQueue q = WiiMQueueParser.parse(WiiMTests.fx("browseQueue.ultra_upnpserver.xml"));
        check(q != null, "real queue parses"); if (q == null) return;
        eq(q.tracks.size(), 8, "8 tracks kept in fixture"); eq(q.total, 12, "total from ListInfo (larger than returned)"); eq(q.currentIndex, 1, "LastPlayIndex");
        eq(q.source, "UPnPServer", "source"); check(q.name.startsWith("Asia 071"), "list name");
        eq(q.tracks.get(0).title, "01. Mua Tinh Cuoi Dong", "first title"); eq(q.tracks.get(0).index, 1, "index");
        check(q.tracks.get(0).artUrl.startsWith("http://10.0.0.10:8200/AlbumArt/"), "art url kept (http only)");
        check(q.tracks.get(6).title.contains("Loi Nguoi Ngoai Dao") && q.tracks.get(6).title.contains(" & "), "third-level escape: &amp; becomes &");
        eq(q.tracks.get(0).durationMs, -1L, "empty duration → -1");
        eq(q.highlight("01. Mua Tinh Cuoi Dong"), 1, "highlight by index when title matches");
        eq(q.highlight("03. Nua Hon Thuong Dau - Julie"), 3, "title match wins when the index disagrees");
        eq(q.highlight(""), 1, "unknown title falls back to the reported index"); eq(q.highlight("not in list"), 1, "no match falls back to the reported index");
        // robustness
        check(WiiMQueueParser.parse(null) == null && WiiMQueueParser.parse("") == null && WiiMQueueParser.parse("<html>") == null, "garbage → null");
        check(WiiMQueueParser.parse("<QueueContext>&lt;x/&gt;</QueueContext>") == null, "not a PlayList → null");
        WiiMQueue e = WiiMQueueParser.parse("<QueueContext>&lt;PlayList&gt;&lt;ListInfo&gt;&lt;TotalNumber&gt;0&lt;/TotalNumber&gt;&lt;/ListInfo&gt;&lt;Tracks&gt;&lt;/Tracks&gt;&lt;/PlayList&gt;</QueueContext>");
        check(e != null && e.isEmpty() && e.highlight("x") == 0, "empty queue");
        StringBuilder big = new StringBuilder("<QueueContext>&lt;PlayList&gt;&lt;ListInfo&gt;&lt;TotalNumber&gt;5000&lt;/TotalNumber&gt;&lt;/ListInfo&gt;&lt;Tracks&gt;");
        for (int i = 1; i <= 1500; i++) big.append("&lt;Track" + i + "&gt;&lt;Id&gt;" + i + "&lt;/Id&gt;&lt;Metadata&gt;&amp;lt;DIDL-Lite&amp;gt;&amp;lt;item&amp;gt;&amp;lt;dc:title&amp;gt;T" + i + "&amp;lt;/dc:title&amp;gt;&amp;lt;res protocolInfo=&amp;quot;x&amp;quot; duration=&amp;quot;00:03:20&amp;quot;&amp;gt;&amp;lt;/res&amp;gt;&amp;lt;/item&amp;gt;&amp;lt;/DIDL-Lite&amp;gt;&lt;/Metadata&gt;&lt;/Track" + i + "&gt;");
        big.append("&lt;/Tracks&gt;&lt;/PlayList&gt;</QueueContext>");
        WiiMQueue b = WiiMQueueParser.parse(big.toString());
        eq(b.tracks.size(), WiiMQueueParser.MAX_TRACKS, "track count capped"); eq(b.tracks.get(999).title, "T1000", "titles intact"); eq(b.tracks.get(0).durationMs, 200_000L, "h:mm:ss duration parsed");
        eq(b.highlight("T7"), 7, "highlight in a big queue");
    }

    /** One-shot fake: replies with [status], records the request head+body. */
    static String serveOnce(ServerSocket ss, String status, List<String> out) {
        try (Socket c = ss.accept()) {
            c.setSoTimeout(2000);
            InputStream in = c.getInputStream(); ByteArrayOutputStream h = new ByteArrayOutputStream(); int b, state = 0;
            while ((b = in.read()) >= 0) { h.write(b); state = (b == '\r' || b == '\n') ? state + 1 : 0; if (state == 4) break; }
            String head = h.toString("ISO-8859-1"); int len = 0; for (String l : head.split("\r\n")) if (l.toLowerCase().startsWith("content-length:")) len = Integer.parseInt(l.substring(15).trim());
            byte[] body = new byte[len]; int n = 0; while (n < len) { int r = in.read(body, n, len - n); if (r < 0) break; n += r; }
            out.add(head + new String(body, "UTF-8"));
            c.getOutputStream().write(("HTTP/1.1 " + status + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes("US-ASCII"));
        } catch (IOException e) { out.add("ERR " + e); }
        return "";
    }

    static void runPlay() throws Exception {
        for (String[] c : new String[][] { { "200 OK", "OK" }, { "500 Internal Server Error", "FAILED" } }) {
            ServerSocket ss = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")); List<String> req = Collections.synchronizedList(new ArrayList<String>());
            Thread t = new Thread(() -> serveOnce(ss, c[0], req)); t.start();
            WiiMCommandResult r = WiiMQueueClient.forTest("127.0.0.1", ss.getLocalPort()).play(3); t.join(3000); ss.close();
            eq(r.name(), c[1], "play(3) → " + c[1]);
            String q = req.isEmpty() ? "" : req.get(0);
            check(q.startsWith("POST /upnp/control/PlayQueue1 "), "play posts to PlayQueue1 control");
            check(q.toLowerCase().contains("soapaction: \"urn:schemas-wiimu-com:service:playqueue:1#playqueuewithindex\""), "SOAPACTION header");
            check(q.contains("<QueueName>CurrentQueue</QueueName><Index>3</Index>"), "queue name + 1-based index in body");
        }
        // nothing listening → UNREACHABLE; bad index / public host never leave the app
        ServerSocket dead = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")); int port = dead.getLocalPort(); dead.close();
        eq(WiiMQueueClient.forTest("127.0.0.1", port).play(1).name(), "UNREACHABLE", "closed port → UNREACHABLE");
        eq(WiiMQueueClient.forTest("127.0.0.1", port).play(0).name(), "FAILED", "index 0 refused");
        eq(WiiMQueueClient.forTest("127.0.0.1", port).play(WiiMQueueParser.MAX_TRACKS + 1).name(), "FAILED", "index beyond cap refused");
        eq(new WiiMQueueClient("8.8.8.8").play(1).name(), "FAILED", "public host refused by the LAN guard");
    }
}
