package com.grape.play.wiim;

import com.grape.play.wiim.api.WiiMQueueParser;
import com.grape.play.wiim.model.WiiMQueue;

/** Phase 15 tests: PlayQueue BrowseQueue parsing (real captured reply) and robustness. */
final class WiiMQueueTests {
    static void check(boolean ok, String n) { WiiMTests.check(ok, n); }
    static void eq(Object a, Object b, String n) { WiiMTests.eq(a, b, n); }

    static void run() {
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
}
