package com.grape.play.wiim;

import com.grape.play.wiim.api.*;
import com.grape.play.wiim.api.WiiMLoopMode.Mode;
import com.grape.play.wiim.api.WiiMLoopMode.Repeat;
import com.grape.play.wiim.api.WiiMLoopMode.Scheme;
import com.grape.play.wiim.model.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure-logic tests for the WiiM Mode parsers. FIXTURES ARE SYNTHETIC, built from field names reported by third-party sources
 * (wiim2mqtt / pywiim); they are NOT captures from a real device. Replace/add real captures when available (docs/WIIM_MODE_API_RESEARCH.md §8).
 * Run: sh scripts/run_wiim_tests.sh, or via JUnit (WiiMJUnitTest).
 */
public final class WiiMTests {
    static int pass, fail; static final List<String> failures = new ArrayList<>();
    static void check(boolean ok, String n) { if (ok) pass++; else { fail++; failures.add(n); } }
    static void eq(Object a, Object b, String n) { check(a == null ? b == null : a.equals(b), n + " (" + a + " != " + b + ")"); }

    static String hex(String s) { StringBuilder b = new StringBuilder(); for (byte x : s.getBytes(java.nio.charset.StandardCharsets.UTF_8)) b.append(String.format("%02x", x & 0xFF)); return b.toString(); }

    public static List<String> runAll() {
        pass = 0; fail = 0; failures.clear();
        hexText(); json(); realFixtures(); realPlaying(); playerStatus(); metaInfo(); statusEx(); replies(); loop(); endpoints(); transportFake(); fuzz(); WiiMNetTests.run(); WiiMControlTests.run(); WiiMQueueTests.run(); WiiMUpnpTests.run(); WiiMLibraryTests.run(); try { WiiMEventTests.run(); } catch (Exception e) { check(false, "event tests threw " + e); }
        return failures;
    }

    /** Reads a captured fixture (sanitised, see app/src/test/resources/wiim/README.md). Works from repo root and from the app/ module dir. */
    static String fx(String name) {
        for (String base : new String[]{"app/src/test/resources/wiim/", "src/test/resources/wiim/"}) {
            java.io.File f = new java.io.File(base + name);
            if (f.isFile()) { try { return new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8); } catch (IOException e) { throw new RuntimeException(e); } }
        }
        throw new RuntimeException("fixture not found: " + name);
    }

    /** REAL captures from a WiiM Ultra (fw Linkplay.5.2.836052), idle. */
    static void realFixtures() {
        WiiMPlaybackState s = WiiMResponseParser.parsePlayerStatus(fx("getPlayerStatus.ultra_idle.json"));
        check(s != null, "real status parsed");
        eq(s.status, WiiMPlaybackState.Status.NONE, "real idle status none"); eq(s.mode, -1, "real mode -1"); eq(s.volume, 100, "real vol");
        eq(s.title, "", "real hex 'Unknown' sentinel → empty"); eq(s.artist, "", "real artist sentinel"); eq(s.album, "", "real album sentinel");
        eq(s.positionMs, 0L, "real pos 0"); eq(s.queueCount, 0, "real plicount");
        eq(WiiMResponseParser.parseMetaInfo(fx("getMetaInfo.ultra_idle.txt")), null, "real idle getMetaInfo 'Failed' → null");
        check(WiiMResponseParser.isFailed(fx("getMetaInfo.ultra_idle.txt")), "real 'Failed' detected");
        WiiMDeviceInfo d = WiiMResponseParser.parseStatusEx(fx("getStatusEx.ultra_idle.json"));
        check(d != null && d.hasIdentity(), "real statusEx identity");
        eq(d.firmware, "Linkplay.5.2.836052", "real firmware"); eq(d.project, "WiiM_Ultra", "real project"); eq(d.group, "0", "real group");
        eq(d.hardware, "AmlogicA113", "real hardware"); check(d.upnpUuid.startsWith("uuid:"), "real upnp_uuid has uuid: prefix");
        check(MiniJson.tryParse(fx("getNewAudioOutputHardwareMode.ultra_idle.json")) != null, "real output-mode json parses");
    }

    /** REAL capture, same Ultra playing a track from its own USB drive. */
    static void realPlaying() {
        WiiMPlaybackState s = WiiMResponseParser.parsePlayerStatus(fx("getPlayerStatus.ultra_udisk_play.json"));
        eq(s.status, WiiMPlaybackState.Status.PLAY, "play status"); eq(s.mode, 10, "mode 10"); eq(s.positionMs, 13379L, "pos ms"); eq(s.durationMs, 323683L, "dur ms");
        eq(s.title, "Lặng Lẽ Nơi Này", "hex title vi"); eq(s.artist, "Mộc San", "hex artist vi"); eq(s.album, "Acoustic Trịnh Công Sơn", "hex album vi");
        eq(s.queueCount, 0, "plicount 0 on udisk"); eq(s.loopRaw, 0, "loop 0"); check(s.isPlaying(), "playing");
        WiiMTrackMetadata t = WiiMResponseParser.parseMetaInfo(fx("getMetaInfo.ultra_udisk_play.json"));
        eq(t.title, "Lặng Lẽ Nơi Này", "meta title"); eq(t.artist, "Mộc San", "meta artist"); eq(t.album, "Acoustic Trịnh Công Sơn", "meta album");
        check(t.artUrl.startsWith("https://10.0.0.10/data/") && t.artUrl.endsWith(".jpeg"), "meta art url kept (device-hosted https)");
        WiiMAudioInfo a = WiiMResponseParser.parseAudioInfo(fx("getMetaInfo.ultra_udisk_play.json"));
        eq(a.sampleRateHz, 44100, "44.1k"); eq(a.bitDepth, 16, "16 bit"); eq(a.bitRateKbps, 717, "717 kbps");
        eq(s.title, t.title, "hex text equals getMetaInfo text on this source");
        eq(t.orElse(s.title, s.artist, s.album).title, "Lặng Lẽ Nơi Này", "meta preferred");
    }

    static void hexText() {
        eq(HexText.decodeOrSame(hex("Hello")), "Hello", "hex ascii");
        eq(HexText.decodeOrSame(hex("Bài hát – 歌")), "Bài hát – 歌", "hex utf8");
        eq(HexText.decodeOrSame("Plain Title"), "Plain Title", "not hex stays");
        eq(HexText.decodeOrSame("abc"), "abc", "odd length stays");
        eq(HexText.decodeOrSame("c328"), "c328", "invalid utf8 stays");
        eq(HexText.decodeOrSame(""), "", "empty");
        eq(HexText.decodeOrSame(null), "", "null");
        eq(HexText.decodeOrSame("FFFE"), "FFFE", "hex-looking but invalid utf8 (0xFF 0xFE) stays");
    }

    static void json() {
        check(MiniJson.tryParse("{\"a\":1,\"b\":[true,null,\"x\\u0041\\n\"],\"c\":{\"d\":-1.5e2}}") != null, "json nested");
        eq(MiniJson.asObject(MiniJson.tryParse("{\"s\":\"q\\\"\"}")).get("s"), "q\"", "json escape");
        for (String bad : new String[]{"", "{", "{\"a\":}", "[1,]x", "{\"a\":1} x", "\"unterminated", "{\"a\":\"\\q\"}", "nul", "OK", "unknown command"})
            check(MiniJson.tryParse(bad) == null, "json rejects: " + bad);
        StringBuilder deep = new StringBuilder(); for (int i = 0; i < 100; i++) deep.append('['); 
        check(MiniJson.tryParse(deep.toString()) == null, "json depth cap");
    }

    static void playerStatus() {
        String ok = "{\"type\":\"0\",\"ch\":\"0\",\"mode\":\"10\",\"loop\":\"4\",\"eq\":\"0\",\"status\":\"play\",\"curpos\":\"61000\",\"totlen\":\"215000\","
                + "\"Title\":\"" + hex("Gió") + "\",\"Artist\":\"" + hex("Ca sĩ") + "\",\"Album\":\"" + hex("Album") + "\",\"vol\":\"35\",\"mute\":\"0\",\"plicount\":\"12\",\"plicurr\":\"3\"}";
        WiiMPlaybackState s = WiiMResponseParser.parsePlayerStatus(ok);
        check(s != null, "status parsed");
        eq(s.status, WiiMPlaybackState.Status.PLAY, "status play"); eq(s.positionMs, 61000L, "pos"); eq(s.durationMs, 215000L, "dur");
        eq(s.volume, 35, "vol"); eq(s.mute, 0, "mute"); eq(s.loopRaw, 4, "loop"); eq(s.mode, 10, "mode"); eq(s.queueCount, 12, "plicount"); eq(s.queueIndex, 3, "plicurr");
        eq(s.title, "Gió", "title decoded"); eq(s.artist, "Ca sĩ", "artist decoded"); eq(s.album, "Album", "album decoded");
        check(s.isPlaying(), "isPlaying");
        // numbers as JSON numbers, microsecond positions, odd values
        WiiMPlaybackState u = WiiMResponseParser.parsePlayerStatus("{\"status\":\"pause\",\"curpos\":120000000,\"totlen\":240000000,\"vol\":250,\"mute\":9}");
        eq(u.status, WiiMPlaybackState.Status.PAUSE, "pause"); eq(u.positionMs, 120000L, "us->ms pos"); eq(u.durationMs, 240000L, "us->ms dur");
        eq(u.volume, 100, "vol clamp"); eq(u.mute, 1, "mute clamp");
        WiiMPlaybackState e = WiiMResponseParser.parsePlayerStatus("{}");
        eq(e.status, WiiMPlaybackState.Status.UNKNOWN, "empty status unknown"); eq(e.positionMs, -1L, "empty pos"); eq(e.volume, -1, "empty vol"); eq(e.loopRaw, -99, "empty loop");
        eq(WiiMResponseParser.parsePlayerStatus("unknown command"), null, "not json → null");
        eq(WiiMResponseParser.parsePlayerStatus(null), null, "null → null");
        eq(WiiMResponseParser.parsePlayerStatus("[1,2]"), null, "array → null");
        WiiMPlaybackState c = WiiMResponseParser.parsePlayerStatus("{\"status\":\"LOADING\",\"Title\":\"a\\u0007b\\u0000c\"}");
        eq(c.status, WiiMPlaybackState.Status.LOADING, "loading case-insens"); eq(c.title, "abc", "control chars removed");
        StringBuilder big = new StringBuilder(); for (int i = 0; i < 2000; i++) big.append('x');
        eq(WiiMResponseParser.parsePlayerStatus("{\"Title\":\"" + big + "\"}").title.length(), 256, "title capped");
        eq(WiiMResponseParser.parsePlayerStatus("{\"curpos\":\"abc\",\"vol\":\"x\"}").positionMs, -1L, "garbage number");
    }

    static void metaInfo() {
        String m = "{\"metaData\":{\"album\":\"A\",\"title\":\"T\",\"subtitle\":\"\",\"artist\":\"Ar\",\"albumArtURI\":\"http://192.168.1.50/art.jpg\",\"sampleRate\":\"44100\",\"bitDepth\":\"16\",\"bitRate\":\"1411\"}}";
        WiiMTrackMetadata t = WiiMResponseParser.parseMetaInfo(m);
        eq(t.title, "T", "meta title"); eq(t.artist, "Ar", "meta artist"); eq(t.album, "A", "meta album"); eq(t.artUrl, "http://192.168.1.50/art.jpg", "art url");
        WiiMAudioInfo a = WiiMResponseParser.parseAudioInfo(m);
        eq(a.sampleRateHz, 44100, "sr"); eq(a.bitDepth, 16, "bd"); eq(a.bitRateKbps, 1411, "br"); check(a.isKnown(), "audio known");
        eq(WiiMEndpointResolver.rebaseLoopbackArt("http://127.0.0.1:8200/AlbumArt/1-2.jpg", "192.168.1.4"), "http://192.168.1.4:8200/AlbumArt/1-2.jpg", "loopback art rebased");
        eq(WiiMEndpointResolver.rebaseLoopbackArt("http://localhost/a.jpg", "192.168.1.4"), "http://192.168.1.4/a.jpg", "localhost art rebased");
        eq(WiiMEndpointResolver.rebaseLoopbackArt("http://127.0.0.1.evil.com/a.jpg", "192.168.1.4"), "http://127.0.0.1.evil.com/a.jpg", "lookalike host untouched");
        eq(WiiMEndpointResolver.rebaseLoopbackArt("https://192.168.1.4/data/x.jpeg", "192.168.1.4"), "https://192.168.1.4/data/x.jpeg", "device art untouched");
        eq(WiiMEndpointResolver.rebaseLoopbackArt("http://127.0.0.1:8200/a.jpg", "8.8.8.8"), "http://127.0.0.1:8200/a.jpg", "no rebase to a public host");
        eq(WiiMResponseParser.parseAudioInfo("{\"metaData\":{\"sampleRate\":\"192000\",\"bitDepth\":\"32\",\"bitRate\":\"4993\"}}").bitDepth, 24, "32-bit container shown as 24");
        eq(WiiMResponseParser.parseAudioInfo("{\"metaData\":{\"bitDepth\":\"24\"}}").bitDepth, 24, "24 stays 24");
        WiiMTrackMetadata s = WiiMResponseParser.parseMetaInfo("{\"metaData\":{\"title\":\"unknow\",\"artist\":\"un_known\",\"album\":\"Unknown\",\"albumArtURI\":\"javascript:alert(1)\"}}");
        check(s.isEmpty(), "sentinels → empty"); eq(s.artUrl, "", "bad scheme dropped");
        eq(WiiMResponseParser.parseMetaInfo("{\"metaData\":{\"albumArtURI\":\"http://x/a b.jpg\"}}").artUrl, "", "space in url dropped");
        eq(WiiMResponseParser.parseMetaInfo("{\"title\":\"Top\"}").title, "Top", "top-level fields accepted");
        eq(WiiMResponseParser.parseMetaInfo("Failed"), null, "Failed → null");
        check(!WiiMResponseParser.parseAudioInfo("garbage").isKnown(), "audio garbage unknown");
        WiiMTrackMetadata f = s.orElse("Hex T", "Hex A", "Hex Al");
        eq(f.title, "Hex T", "fallback title"); eq(f.artist, "Hex A", "fallback artist");
        eq(m.contains("subtitle") ? t.orElse("x", "y", "z").title : "", "T", "orElse keeps primary");
    }

    static void statusEx() {
        WiiMDeviceInfo d = WiiMResponseParser.parseStatusEx("{\"DeviceName\":\"Living Room\",\"uuid\":\"FF31F09E1234\",\"upnp_uuid\":\"uuid:aaaa\",\"firmware\":\"Linkplay.4.8.1\",\"project\":\"WiiM_Pro\",\"hardware\":\"ALLWINNER-R328\",\"MAC\":\"00:11:22:33:44:55\",\"group\":\"0\"}");
        eq(d.name, "Living Room", "dev name"); eq(d.uuid, "FF31F09E1234", "uuid"); eq(d.firmware, "Linkplay.4.8.1", "fw"); eq(d.project, "WiiM_Pro", "project"); eq(d.group, "0", "group");
        check(d.hasIdentity(), "has identity");
        check(!WiiMResponseParser.parseStatusEx("{}").hasIdentity(), "empty no identity");
        eq(WiiMResponseParser.parseStatusEx("unknown command"), null, "statusEx bad → null");
    }

    static void replies() {
        check(WiiMResponseParser.isOk("OK\n"), "ok bare"); check(WiiMResponseParser.isOk("{\"status\":\"OK\"}"), "ok json");
        check(!WiiMResponseParser.isOk("Failed"), "failed not ok"); check(WiiMResponseParser.isFailed("{\"status\":\"Failed\"}"), "failed json");
        check(WiiMResponseParser.isFailed("Failed"), "failed bare"); check(WiiMResponseParser.isUnknownCommand(" unknown command "), "unknown cmd");
        check(!WiiMResponseParser.isUnknownCommand(null) && !WiiMResponseParser.isOk(null) && !WiiMResponseParser.isFailed(null), "null replies");
    }

    static void loop() {
        for (int r = 0; r <= 5; r++) { Mode m = WiiMLoopMode.decode(Scheme.WIIM2MQTT, r); check(m != null, "w2m decode " + r); }
        for (int r = 0; r <= 5; r++) { Mode m = WiiMLoopMode.decode(Scheme.WIIM2MQTT, r); check(WiiMLoopMode.raw(m.repeat, m.shuffle) == r, "loop raw round-trip " + r); }
        check(WiiMLoopMode.nextRepeat(Repeat.OFF) == Repeat.ALL && WiiMLoopMode.nextRepeat(Repeat.ALL) == Repeat.ONE && WiiMLoopMode.nextRepeat(Repeat.ONE) == Repeat.OFF, "repeat cycle");
        check(WiiMLoopMode.decode(Scheme.WIIM2MQTT, 6) == null && WiiMLoopMode.decode(Scheme.WIIM2MQTT, -99) == null, "w2m unknown");
        eq(WiiMLoopMode.decode(Scheme.WIIM2MQTT, 4), new Mode(Repeat.OFF, false), "w2m 4=off");
        eq(WiiMLoopMode.decode(Scheme.FORUM, 3), new Mode(Repeat.ALL, false), "forum 3=all");
        eq(WiiMLoopMode.encode(Scheme.WIIM2MQTT, new Mode(Repeat.ONE, true)), 5, "w2m enc one+shuffle");
        eq(WiiMLoopMode.encode(Scheme.FORUM, new Mode(Repeat.ALL, true)), null, "forum cannot all+shuffle");
        eq(WiiMLoopMode.encode(Scheme.FORUM, null), null, "enc null");
        // Documented inconsistency: wiim2mqtt writes -1 for "all" but reads 0 for it. Encoded values must stay inside loopMode()'s accepted range.
        for (Scheme sc : Scheme.values()) for (Repeat rp : Repeat.values()) for (boolean sh : new boolean[]{false, true}) {
            Integer v = WiiMLoopMode.encode(sc, new Mode(rp, sh));
            if (v != null) { try { WiiMEndpointResolver.loopMode(v); check(true, "range"); } catch (RuntimeException e) { check(false, "enc out of range " + sc + rp + sh); } }
        }
    }

    static void endpoints() {
        eq(WiiMEndpointResolver.request("getStatusEx"), "/httpapi.asp?command=getStatusEx", "plain");
        eq(WiiMEndpointResolver.request(WiiMEndpointResolver.seekSeconds(90)), "/httpapi.asp?command=setPlayerCmd:seek:90", "seek keeps colons");
        eq(WiiMEndpointResolver.request("a b&c=d#\r\n"), "/httpapi.asp?command=a%20b%26c%3Dd%23%0D%0A", "encodes specials/CRLF");
        eq(WiiMEndpointResolver.volume(150), "setPlayerCmd:vol:100", "vol clamp hi"); eq(WiiMEndpointResolver.volume(-5), "setPlayerCmd:vol:0", "vol clamp lo");
        eq(WiiMEndpointResolver.mute(true), "setPlayerCmd:mute:1", "mute on"); eq(WiiMEndpointResolver.mute(false), "setPlayerCmd:mute:0", "mute off");
        for (String c : new String[]{null, ""}) { try { WiiMEndpointResolver.request(c); check(false, "rejects empty"); } catch (IllegalArgumentException e) { check(true, "rejects empty"); } }
        try { WiiMEndpointResolver.seekSeconds(-1); check(false, "seek neg"); } catch (IllegalArgumentException e) { check(true, "seek neg"); }
        try { WiiMEndpointResolver.loopMode(9); check(false, "loop range"); } catch (IllegalArgumentException e) { check(true, "loop range"); }
        for (String ok : new String[]{"10.0.0.5", "192.168.1.40", "172.16.0.1", "172.31.255.255", "169.254.1.1"}) check(WiiMEndpointResolver.isPrivateLanHost(ok), "private " + ok);
        for (String bad : new String[]{"8.8.8.8", "172.32.0.1", "172.15.0.1", "192.169.1.1", "256.1.1.1", "1.2.3", "host.local", "10.0.0.5.evil.com", "", "10.0.0.-1", "127.0.0.1", "::1"}) check(!WiiMEndpointResolver.isPrivateLanHost(bad), "not private " + bad);
        check(!WiiMEndpointResolver.isPrivateLanHost(null), "null host");
    }

    static void transportFake() {
        final List<String> seen = new ArrayList<>();
        WiiMHttpTransport t = p -> { seen.add(p); if (p.endsWith("getPlayerStatus")) return "{\"status\":\"stop\",\"vol\":\"10\"}"; throw new IOException("down"); };
        try {
            WiiMPlaybackState s = WiiMResponseParser.parsePlayerStatus(t.get(WiiMEndpointResolver.request(WiiMEndpointResolver.GET_PLAYER_STATUS)));
            eq(s.status, WiiMPlaybackState.Status.STOP, "fake status"); eq(s.volume, 10, "fake vol");
        } catch (IOException e) { check(false, "fake should answer"); }
        try { t.get(WiiMEndpointResolver.request(WiiMEndpointResolver.GET_META_INFO)); check(false, "fake should fail"); } catch (IOException e) { check(true, "fake fails"); }
        eq(seen.size(), 2, "fake saw both");
    }

    /** Deterministic mutation fuzz: parsers must never throw. */
    static void fuzz() {
        String base = "{\"status\":\"play\",\"curpos\":\"1\",\"Title\":\"" + hex("x") + "\",\"metaData\":{\"title\":\"t\",\"sampleRate\":\"44100\"},\"vol\":3}";
        java.util.Random r = new java.util.Random(7);
        boolean threw = false;
        for (int n = 0; n < 5000 && !threw; n++) {
            char[] c = base.toCharArray();
            int k = 1 + r.nextInt(4);
            for (int j = 0; j < k; j++) { int p = r.nextInt(c.length); c[p] = (char) (r.nextInt(5) == 0 ? r.nextInt(0x2fff) : " {}[]\":,\\0123456789abcxyz".charAt(r.nextInt(25))); }
            String s = new String(c, 0, c.length - (r.nextInt(6) == 0 ? r.nextInt(c.length) : 0));
            try { WiiMResponseParser.parsePlayerStatus(s); WiiMResponseParser.parseMetaInfo(s); WiiMResponseParser.parseAudioInfo(s); WiiMResponseParser.parseStatusEx(s); WiiMResponseParser.isOk(s); WiiMResponseParser.isFailed(s); }
            catch (Throwable x) { threw = true; failures.add("fuzz threw " + x + " on: " + s); fail++; }
        }
        check(!threw, "fuzz never throws");
    }

    public static void main(String[] a) {
        runAll();
        for (String f : failures) System.out.println("FAIL  " + f);
        System.out.println("passed=" + pass + " failed=" + fail);
        System.exit(fail == 0 ? 0 : 1);
    }
}
