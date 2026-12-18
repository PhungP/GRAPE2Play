package com.grape.play.wiim;

import com.grape.play.wiim.events.WiiMEventClient;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Phase 9 tests: GENA client against a fake UPnP device on loopback. */
final class WiiMEventTests {
    static void check(boolean ok, String n) { WiiMTests.check(ok, n); }
    static void eq(Object a, Object b, String n) { WiiMTests.eq(a, b, n); }

    static final class FakeDevice {
        final ServerSocket ss; final List<String> requests = Collections.synchronizedList(new ArrayList<String>());
        final Map<String, String> callbacks = Collections.synchronizedMap(new HashMap<String, String>());
        volatile boolean reject; volatile boolean run = true;
        FakeDevice() throws IOException {
            ss = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
            Thread t = new Thread(() -> { while (run) { try (Socket s = ss.accept()) { s.setSoTimeout(2000); serve(s); } catch (IOException e) { if (!run) return; } } }); t.setDaemon(true); t.start();
        }
        void serve(Socket s) throws IOException {
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
            String first = r.readLine(); String line, cb = null, sid = null; while ((line = r.readLine()) != null && !line.isEmpty()) { if (line.toUpperCase().startsWith("CALLBACK:")) cb = line.substring(9).trim(); if (line.toUpperCase().startsWith("SID:")) sid = line.substring(4).trim(); }
            requests.add(first + (sid != null ? " sid=" + sid : ""));
            String path = first.split(" ")[1];
            if (first.startsWith("SUBSCRIBE") && cb != null) callbacks.put(path, cb.substring(1, cb.length() - 1));
            String resp = reject ? "HTTP/1.1 412 Precondition Failed\r\nContent-Length: 0\r\n\r\n" : "HTTP/1.1 200 OK\r\nSID: uuid:fake-" + path.hashCode() + "\r\nTIMEOUT: Second-120\r\nContent-Length: 0\r\n\r\n";
            s.getOutputStream().write(resp.getBytes(StandardCharsets.US_ASCII)); s.getOutputStream().flush();
        }
        List<String> snapshot() { synchronized (requests) { return new ArrayList<String>(requests); } }
        void close() { run = false; try { ss.close(); } catch (IOException ignored) {} }
    }

    static String post(String url, String method, String body, Integer lenOverride) throws IOException {
        URL u = new URL(url); try (Socket s = new Socket(u.getHost(), u.getPort())) {
            s.setSoTimeout(3000);
            String req = method + " " + u.getPath() + " HTTP/1.1\r\nHOST: x\r\nNT: upnp:event\r\nNTS: upnp:propchange\r\nContent-Length: " + (lenOverride != null ? lenOverride : body.length()) + "\r\n\r\n" + body;
            s.getOutputStream().write(req.getBytes(StandardCharsets.US_ASCII)); s.getOutputStream().flush();
            return new BufferedReader(new InputStreamReader(s.getInputStream())).readLine();
        }
    }
    static void waitFor(java.util.function.BooleanSupplier c, long ms) { long e = System.currentTimeMillis() + ms; while (!c.getAsBoolean() && System.currentTimeMillis() < e) { try { Thread.sleep(10); } catch (InterruptedException x) { return; } } }

    static void run() throws Exception {
        FakeDevice d = new FakeDevice(); final AtomicInteger ev = new AtomicInteger();
        WiiMEventClient c = new WiiMEventClient("127.0.0.1", d.ss.getLocalPort(), new String[] { "/e/a", "/e/b" }, ev::incrementAndGet);
        c.start(); waitFor(() -> c.subscriptionCount() == 2, 4000);
        eq(c.subscriptionCount(), 2, "subscribed to both paths");
        check(d.callbacks.get("/e/a") != null && d.callbacks.get("/e/a").startsWith("http://127.0.0.1:"), "callback uses the local address of the connection");
        String cb = d.callbacks.get("/e/a");
        eq(post(cb, "NOTIFY", "<x/>", null), "HTTP/1.1 200 OK", "notify accepted");
        waitFor(() -> ev.get() == 1, 2000); eq(ev.get(), 1, "onEvent called once");
        check(post(cb, "GET", "", null).contains("400"), "non-NOTIFY refused"); 
        check(post(cb, "NOTIFY", "x", 10_000_000).contains("400"), "oversized body refused");
        eq(ev.get(), 1, "bad requests do not fire onEvent"); eq(c.notifyCount(), 1, "notify count");
        c.stop();
        waitFor(() -> d.snapshot().stream().filter(r -> r.startsWith("UNSUBSCRIBE")).count() == 2, 3000);
        eq(d.snapshot().stream().filter(r -> r.startsWith("UNSUBSCRIBE") && r.contains("sid=uuid:fake-")).count(), 2L, "unsubscribed with SIDs on stop");
        boolean refused = false; try { post(cb, "NOTIFY", "<x/>", null); } catch (IOException e) { refused = true; }
        check(refused, "listener closed after stop");
        d.close();
        // device rejects subscriptions → silent, no crash, zero subscriptions
        FakeDevice d2 = new FakeDevice(); d2.reject = true; WiiMEventClient c2 = new WiiMEventClient("127.0.0.1", d2.ss.getLocalPort(), new String[] { "/e/a" }, () -> {});
        c2.start(); waitFor(() -> d2.snapshot().size() >= 1, 3000); Thread.sleep(200); eq(c2.subscriptionCount(), 0, "rejected subscription not counted"); c2.stop(); d2.close();
        // unreachable device → start/stop do not throw or hang
        WiiMEventClient c3 = new WiiMEventClient("127.0.0.1", 1, new String[] { "/e/a" }, () -> {}); c3.start(); Thread.sleep(300); c3.stop(); check(true, "unreachable device is harmless");
    }
}
