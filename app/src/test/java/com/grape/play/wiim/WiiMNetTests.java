package com.grape.play.wiim;

import com.grape.play.wiim.api.*;
import com.grape.play.wiim.device.*;
import com.grape.play.wiim.discovery.*;
import com.grape.play.wiim.model.*;
import com.grape.play.wiim.monitor.*;
import java.io.IOException;
import java.util.*;

/** Phase 2 tests: discovery parsing, registry, poll engine/back-off, monitor lifecycle, transport guards. No sockets. Fixtures: see app/src/test/resources/wiim/README.md. */
final class WiiMNetTests {
    static void check(boolean ok, String n) { WiiMTests.check(ok, n); }
    static void eq(Object a, Object b, String n) { WiiMTests.eq(a, b, n); }

    static void run() { description(); ssdp(); discovery(); registry(); engine(); monitor(); transportGuards(); }

    static void description() {
        DeviceDescriptionParser.Description d = DeviceDescriptionParser.parse(WiiMTests.fx("description.ultra.xml"));
        check(d != null, "desc parsed");
        eq(d.manufacturer, "Linkplay Technology Inc.", "desc maker"); eq(d.modelName, "WiiM Ultra Receiver", "desc model");
        check(d.isLinkplay() && d.isWiim(), "real Ultra is linkplay+wiim");
        check(d.serviceTypes.contains("urn:schemas-wiimu-com:service:PlayQueue:1"), "PlayQueue service present");
        check(d.serviceTypes.contains("urn:schemas-upnp-org:service:AVTransport:1"), "AVTransport present");
        DeviceDescriptionParser.Description other = DeviceDescriptionParser.parse("<root><device><friendlyName>TV</friendlyName><manufacturer>Acme</manufacturer><modelName>X</modelName><serviceList><service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType></service></serviceList></device></root>");
        check(other != null && !other.isLinkplay(), "generic renderer is not linkplay");
        eq(DeviceDescriptionParser.parse("garbage"), null, "garbage → null"); eq(DeviceDescriptionParser.parse(null), null, "null → null");
    }

    static void ssdp() {
        String r = "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=1800\r\nLocation: http://10.0.0.10:49152/description.xml\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n";
        check(SsdpParser.isSearchResponse(r), "is response"); eq(SsdpParser.location(r), "http://10.0.0.10:49152/description.xml", "location");
        eq(SsdpParser.location("HTTP/1.1 200 OK\r\nLOCATION: https://x/y\r\n\r\n"), "", "https location rejected");
        eq(SsdpParser.location("HTTP/1.1 200 OK\r\n\r\n"), "", "no location"); eq(SsdpParser.location(null), "", "null reply");
        check(!SsdpParser.isSearchResponse("NOTIFY * HTTP/1.1"), "notify is not a search response");
        check(SsdpParser.msearch(SsdpScanner.ST_RENDERER, 2).startsWith("M-SEARCH * HTTP/1.1\r\n"), "msearch format");
        eq(new SsdpScanner(null).probe("8.8.8.8", 10), "", "probe refuses public host");
    }

    static WiiMHttpTransport fakeDevice(final String uuid, final int[] calls) {
        return p -> { calls[0]++; if (p.endsWith("getStatusEx")) return "{\"uuid\":\"" + uuid + "\",\"DeviceName\":\"Den\",\"firmware\":\"Linkplay.5\",\"project\":\"WiiM_Ultra\"}"; throw new IOException("x"); };
    }

    static void discovery() {
        final int[] calls = {0};
        WiiMDiscovery.Http http = new WiiMDiscovery.Http() {
            public String describe(String url) throws IOException {
                if (url.contains("10.0.0.10")) return WiiMTests.fx("description.ultra.xml");
                if (url.contains("10.0.0.11")) return "<root><device><friendlyName>TV</friendlyName><manufacturer>Acme</manufacturer><modelName>TV</modelName></device></root>";
                throw new IOException("unreachable");
            }
            public WiiMHttpTransport transportFor(String host) { return fakeDevice("UUID-" + host, calls); }
        };
        WiiMDiscovery d = new WiiMDiscovery(new SsdpScanner(null), http, () -> 1234L);
        Map<String, String> locs = new LinkedHashMap<>();
        locs.put("http://10.0.0.10:49152/description.xml", "10.0.0.10"); locs.put("http://10.0.0.11:49152/description.xml", "10.0.0.11");
        locs.put("http://10.0.0.12:49152/description.xml", "10.0.0.12"); locs.put("http://10.0.0.10:49152/other.xml", "10.0.0.10"); locs.put("not a url", "x");
        List<WiiMDevice> got = d.discoverFromLocations(locs);
        eq(got.size(), 1, "only the linkplay device is returned (TV ignored, unreachable ignored, duplicate host ignored)");
        eq(got.get(0).uuid, "UUID-10.0.0.10", "device uuid from getStatusEx"); eq(got.get(0).name, "Den", "name"); eq(got.get(0).lastSeenMs, 1234L, "clock used");
        eq(d.identify("8.8.8.8"), null, "identify refuses public host");
        check(d.identify("10.0.0.50") != null, "identify by cached ip");
    }

    static void registry() {
        WiiMDeviceRegistry r = new WiiMDeviceRegistry();
        check(r.upsert(new WiiMDevice("", "n", "10.0.0.1", "", "", null, 1)) == null, "blank uuid ignored");
        r.upsert(new WiiMDevice("U1", "Den", "10.0.0.2", "fw", "WiiM_Ultra", "abcd", 10));
        r.upsert(new WiiMDevice("U1", "Den", "10.0.0.9", "fw", "WiiM_Ultra", null, 20));
        eq(r.size(), 1, "same uuid is one device"); eq(r.get("U1").host, "10.0.0.9", "host updated (DHCP)"); eq(r.get("U1").certSha256, "abcd", "cert pin kept when new record has none");
        check(r.byHost("10.0.0.9") != null && r.byHost("10.0.0.2") == null, "byHost");
        r.upsert(new WiiMDevice("U\"2", "Qu\"ote\\ \n", "10.0.0.3", "", "", null, 5));
        WiiMDeviceRegistry back = WiiMDeviceRegistry.fromJson(r.toJson());
        eq(back.size(), 2, "json roundtrip size"); eq(back.get("U\"2").name, "Qu\"ote\\ \n", "json escaping roundtrip"); eq(back.get("U1").certSha256, "abcd", "cert roundtrip");
        eq(WiiMDeviceRegistry.fromJson("garbage").size(), 0, "bad json → empty"); eq(WiiMDeviceRegistry.fromJson(null).size(), 0, "null json → empty");
        eq(WiiMDeviceRegistry.fromJson("{\"devices\":[1,{\"uuid\":\"A\",\"host\":\"10.0.0.4\"},{}]}").size(), 1, "bad entries skipped");
        WiiMDeviceRegistry big = new WiiMDeviceRegistry();
        for (int i = 0; i < 30; i++) big.upsert(new WiiMDevice("D" + i, "n", "10.0.0." + i, "", "", null, i));
        eq(big.size(), WiiMDeviceRegistry.MAX, "capped"); check(big.get("D29") != null && big.get("D0") == null, "oldest dropped");
        check(r.remove("U1") && !r.remove("U1"), "remove");
    }

    /** Scripted transport: replies by command suffix; null reply = IOException. */
    static final class Script implements WiiMHttpTransport {
        final Map<String, String> reply = new HashMap<>(); final List<String> log = new ArrayList<>();
        public String get(String p) throws IOException { String c = p.substring(p.indexOf('=') + 1); log.add(c); String v = reply.get(c); if (v == null) throw new IOException("down"); return v; }
        int count(String c) { int n = 0; for (String s : log) if (s.equals(c)) n++; return n; }
    }

    static void engine() {
        final long[] now = {1000};
        Script t = new Script();
        WiiMPollEngine e = new WiiMPollEngine(t, () -> now[0]);
        eq(e.snapshot().connection, WiiMSnapshot.Connection.CONNECTING, "initial connecting");
        // idle (real captured shapes): getMetaInfo is not called
        t.reply.put("getPlayerStatus", WiiMTests.fx("getPlayerStatus.ultra_idle.json")); t.reply.put("getMetaInfo", "Failed");
        WiiMSnapshot s = e.poll();
        eq(s.connection, WiiMSnapshot.Connection.ONLINE, "idle online"); eq(t.count("getMetaInfo"), 0, "idle: no getMetaInfo"); check(s.track.isEmpty(), "idle: empty track"); eq(e.nextDelayMs(), WiiMPollEngine.IDLE_MS, "idle delay");
        // playing (real shapes)
        t.reply.put("getPlayerStatus", WiiMTests.fx("getPlayerStatus.ultra_udisk_play.json")); t.reply.put("getMetaInfo", WiiMTests.fx("getMetaInfo.ultra_udisk_play.json"));
        now[0] = 2000; s = e.poll();
        eq(t.count("getMetaInfo"), 1, "playing: metaInfo fetched once"); eq(s.track.title, "Lặng Lẽ Nơi Này", "merged title"); eq(s.audio.sampleRateHz, 44100, "audio info"); eq(e.nextDelayMs(), WiiMPollEngine.PLAYING_MS, "playing delay");
        for (int i = 0; i < WiiMPollEngine.META_REFRESH - 1; i++) { now[0] += 1000; e.poll(); }
        eq(t.count("getMetaInfo"), 1, "no refetch until refresh interval");
        now[0] += 1000; e.poll(); eq(t.count("getMetaInfo"), 2, "refetch at META_REFRESH");
        // position estimate
        long pos0 = s.playback.positionMs; check(s.estimatedPositionMs(now[0]) > pos0, "position extrapolates while playing");
        eq(s.estimatedPositionMs(s.polledAtMs), pos0, "no extrapolation at poll time");
        // bitrate still 0 right after a track change: re-asked on the next cycles (bounded), then the normal interval applies
        Script tb3 = new Script(); tb3.reply.put("getPlayerStatus", WiiMTests.fx("getPlayerStatus.ultra_udisk_play.json"));
        String full = WiiMTests.fx("getMetaInfo.ultra_udisk_play.json"); String partial = full.replace("\"bitRate\": \"717\"", "\"bitRate\": \"0\"").replace("\"bitRate\":\"717\"", "\"bitRate\":\"0\"");
        check(!partial.equals(full), "fixture has a bitRate to blank");
        tb3.reply.put("getMetaInfo", partial); long[] nb3 = {1000}; WiiMPollEngine eb3 = new WiiMPollEngine(tb3, () -> nb3[0]);
        WiiMSnapshot sb3 = eb3.poll(); eq(sb3.audio.bitRateKbps, 0, "first answer has no bitrate");
        tb3.reply.put("getMetaInfo", full); nb3[0] += 1000; sb3 = eb3.poll(); eq(sb3.audio.bitRateKbps, 717, "bitrate picked up on the very next cycle"); eq(tb3.count("getMetaInfo"), 2, "two fetches");
        nb3[0] += 1000; eb3.poll(); eq(tb3.count("getMetaInfo"), 2, "complete → back to the normal interval");
        Script tb4 = new Script(); tb4.reply.put("getPlayerStatus", WiiMTests.fx("getPlayerStatus.ultra_udisk_play.json")); tb4.reply.put("getMetaInfo", partial);
        WiiMPollEngine eb4 = new WiiMPollEngine(tb4, () -> 1L); for (int i = 0; i < 12; i++) eb4.poll();
        eq(tb4.count("getMetaInfo"), 1 + WiiMPollEngine.INCOMPLETE_RETRIES, "retries are bounded when the source never reports a bitrate");
        // metaInfo failing falls back to decoded status text
        Script t2 = new Script(); t2.reply.put("getPlayerStatus", WiiMTests.fx("getPlayerStatus.ultra_udisk_play.json"));
        WiiMSnapshot f = new WiiMPollEngine(t2, () -> 5L).poll();
        eq(f.track.title, "Lặng Lẽ Nơi Này", "fallback to status hex text when getMetaInfo fails"); eq(f.audio.isKnown(), false, "no audio info without meta");
        // failures → degraded → offline, back-off, recovery
        Script t3 = new Script(); WiiMPollEngine e3 = new WiiMPollEngine(t3, () -> now[0]);
        e3.poll(); eq(e3.snapshot().connection, WiiMSnapshot.Connection.DEGRADED, "1 failure degraded"); eq(e3.nextDelayMs(), 2000L, "backoff 2s");
        e3.poll(); eq(e3.nextDelayMs(), 4000L, "backoff 4s");
        e3.poll(); eq(e3.snapshot().connection, WiiMSnapshot.Connection.OFFLINE, "3 failures offline"); eq(e3.snapshot().consecutiveFailures, 3, "count");
        for (int i = 0; i < 20; i++) e3.poll();
        eq(e3.nextDelayMs(), WiiMPollEngine.BACKOFF_MAX_MS, "backoff capped");
        t3.reply.put("getPlayerStatus", "{\"status\":\"stop\"}"); e3.poll();
        eq(e3.snapshot().connection, WiiMSnapshot.Connection.ONLINE, "recovers"); eq(e3.nextDelayMs(), WiiMPollEngine.IDLE_MS, "delay resets");
        // garbage body counts as failure but keeps last good data
        Script t4 = new Script(); t4.reply.put("getPlayerStatus", WiiMTests.fx("getPlayerStatus.ultra_udisk_play.json")); t4.reply.put("getMetaInfo", WiiMTests.fx("getMetaInfo.ultra_udisk_play.json"));
        WiiMPollEngine e4 = new WiiMPollEngine(t4, () -> 7L); e4.poll(); t4.reply.put("getPlayerStatus", "unknown command"); WiiMSnapshot g = e4.poll();
        eq(g.connection, WiiMSnapshot.Connection.DEGRADED, "garbage = degraded"); check(g.playback != null && g.track.title.length() > 0, "last good data kept");
    }

    static void monitor() {
        Script t = new Script(); t.reply.put("getPlayerStatus", "{\"status\":\"stop\"}");
        final List<WiiMSnapshot> got = Collections.synchronizedList(new ArrayList<WiiMSnapshot>());
        WiiMStatusMonitor m = new WiiMStatusMonitor(t, got::add);
        m.start(); m.start(); check(m.isRunning(), "running");
        long end = System.currentTimeMillis() + 3000; while (got.isEmpty() && System.currentTimeMillis() < end) { try { Thread.sleep(10); } catch (InterruptedException e) { break; } }
        check(!got.isEmpty(), "monitor delivered a snapshot"); eq(got.get(0).connection, WiiMSnapshot.Connection.ONLINE, "monitor snapshot online");
        m.stop(); check(!m.isRunning(), "stopped"); int n = t.log.size();
        try { Thread.sleep(150); } catch (InterruptedException e) { }
        eq(t.log.size(), n, "no polling after stop"); m.stop();
        Thread[] all = new Thread[Thread.activeCount() + 5]; int c = Thread.enumerate(all); boolean alive = false;
        for (int i = 0; i < c; i++) if (all[i] != null && all[i].getName().equals("wiim-monitor") && all[i].isAlive()) alive = true;
        check(!alive, "monitor thread ended");
    }

    static void transportGuards() {
        for (String bad : new String[]{"8.8.8.8", "example.com", "127.0.0.1", ""}) { try { new JdkWiiMTransport(bad, null); check(false, "ctor must refuse " + bad); } catch (IllegalArgumentException e) { check(true, "ctor refuses " + bad); } }
        JdkWiiMTransport t = new JdkWiiMTransport("10.255.255.1", 443, null, 200, 200);
        for (String u : new String[]{"https://10.255.255.2/a.jpg", "file:///etc/passwd", "ftp://10.255.255.1/a", "https://evil.example/a"}) {
            try { t.getBytes(u, 100); check(false, "getBytes must refuse " + u); } catch (IOException e) { check(true, "getBytes refuses " + u); }
        }
        try { t.get("no-slash"); check(false, "get bad path"); } catch (IOException e) { check(true, "get bad path refused"); }
        eq(t.pinnedSha256(), null, "no pin without a connection");
        try { JdkPlainHttp.get("http://8.8.8.8/x", 100); check(false, "plain http refuses public"); } catch (IOException e) { check(true, "plain http refuses public"); }
        try { JdkPlainHttp.get("https://10.0.0.1/x", 100); check(false, "plain http refuses https"); } catch (IOException e) { check(true, "plain http refuses https"); }
    }
}
