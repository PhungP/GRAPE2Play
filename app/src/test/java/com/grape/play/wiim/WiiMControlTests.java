package com.grape.play.wiim;

import com.grape.play.wiim.api.*;
import com.grape.play.wiim.control.*;
import com.grape.play.wiim.monitor.*;
import java.io.IOException;
import java.util.*;

/** Phase 4 tests: control commands against a scripted transport (no device, no network). */
final class WiiMControlTests {
    static void check(boolean ok, String n) { WiiMTests.check(ok, n); }
    static void eq(Object a, Object b, String n) { WiiMTests.eq(a, b, n); }

    static final class Rec implements WiiMHttpTransport {
        final List<String> sent = new ArrayList<>(); String reply = "OK"; boolean fail;
        public String get(String p) throws IOException { sent.add(p.substring(p.indexOf('=') + 1)); if (fail) throw new IOException("down"); return reply; }
    }

    static void run() {
        Rec t = new Rec(); WiiMPlaybackController c = new WiiMPlaybackController(t);
        eq(c.resume(), WiiMCommandResult.OK, "resume ok"); eq(c.pause(), WiiMCommandResult.OK, "pause ok"); eq(c.togglePause(), WiiMCommandResult.OK, "toggle ok");
        eq(c.next(), WiiMCommandResult.OK, "next"); eq(c.previous(), WiiMCommandResult.OK, "prev");
        eq(c.setMute(true), WiiMCommandResult.OK, "mute"); eq(c.setMute(false), WiiMCommandResult.OK, "unmute");
        eq(t.sent.toString(), "[setPlayerCmd:resume, setPlayerCmd:pause, setPlayerCmd:onepause, setPlayerCmd:next, setPlayerCmd:prev, setPlayerCmd:mute:1, setPlayerCmd:mute:0]", "exact commands");
        t.sent.clear();
        c.setVolume(35); c.setVolume(250); c.setVolume(-3);
        eq(t.sent.toString(), "[setPlayerCmd:vol:35, setPlayerCmd:vol:100, setPlayerCmd:vol:0]", "volume clamped");
        t.sent.clear();
        c.seekToMs(61_999, 300_000); c.seekToMs(-5000, 300_000); c.seekToMs(999_999, 300_000); c.seekToMs(90_000, 0);
        eq(t.sent.toString(), "[setPlayerCmd:seek:61, setPlayerCmd:seek:0, setPlayerCmd:seek:299, setPlayerCmd:seek:90]", "seek rounded and clamped");
        t.sent.clear(); c.setLoopRaw(1); c.setLoopRaw(0); eq(c.setLoopRaw(9), WiiMCommandResult.FAILED, "loop out of range"); eq(c.setLoopRaw(-2), WiiMCommandResult.FAILED, "loop below range");
        eq(t.sent.toString(), "[setPlayerCmd:loopmode:1, setPlayerCmd:loopmode:0]", "loop commands, invalid not sent");
        t.reply = "{\"status\":\"OK\"}"; eq(c.next(), WiiMCommandResult.OK, "json ok accepted");
        t.reply = "Failed"; eq(c.next(), WiiMCommandResult.FAILED, "Failed → FAILED");
        t.reply = "<html>"; eq(c.next(), WiiMCommandResult.FAILED, "garbage → FAILED");
        t.reply = ""; eq(c.next(), WiiMCommandResult.FAILED, "empty → FAILED");
        t.fail = true; eq(c.next(), WiiMCommandResult.UNREACHABLE, "io error → UNREACHABLE"); t.fail = false;
        // unsupported is remembered per command key and not re-sent
        t.reply = "unknown command"; t.sent.clear();
        eq(c.seekToMs(1000, 0), WiiMCommandResult.UNSUPPORTED, "unknown → UNSUPPORTED"); eq(t.sent.size(), 1, "sent once");
        eq(c.seekToMs(2000, 0), WiiMCommandResult.UNSUPPORTED, "remembered"); eq(t.sent.size(), 1, "not re-sent");
        check(c.isUnsupported("setPlayerCmd:seek:77"), "seek key unsupported"); check(!c.isUnsupported("setPlayerCmd:next"), "next unaffected");
        t.reply = "OK"; eq(c.next(), WiiMCommandResult.OK, "other commands still work");
        // monitor wakes early on pollNow
        final Rec poll = new Rec(); poll.reply = "{\"status\":\"stop\"}";
        final int[] n = {0};
        WiiMStatusMonitor m = new WiiMStatusMonitor(poll, s -> n[0]++);
        m.start();
        long end = System.currentTimeMillis() + 3000; while (n[0] < 1 && System.currentTimeMillis() < end) sleep(10);
        int before = n[0]; long t0 = System.currentTimeMillis(); m.pollNow();
        while (n[0] <= before && System.currentTimeMillis() < t0 + 2000) sleep(10);
        check(n[0] > before && System.currentTimeMillis() - t0 < 1500, "pollNow polls immediately (idle delay is 3 s)");
        m.stop();
        long q = System.currentTimeMillis() + 2000; boolean dead = false;
        while (!dead && System.currentTimeMillis() < q) { dead = true; Thread[] all = new Thread[Thread.activeCount() + 5]; int k = Thread.enumerate(all); for (int i = 0; i < k; i++) if (all[i] != null && all[i].getName().equals("wiim-monitor") && all[i].isAlive()) dead = false; sleep(20); }
        check(dead, "monitor thread ends after stop even while waiting");
    }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
