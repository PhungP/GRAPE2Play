package com.grape.play.wiim.events;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Optional UPnP (GENA) eventing for ONE device: subscribes to the given event paths, listens for NOTIFY on an ephemeral port and calls
 * [onEvent] (no payload is trusted or parsed — it only means "something changed, poll now"). Best effort: any failure is silent and the
 * regular polling keeps working. Pure JDK; accepts NOTIFY only from the device's own address; bodies capped; renews at half the timeout;
 * UNSUBSCRIBEs on stop. Verified against a real WiiM Ultra (see docs/WIIM_MODE_ARCHITECTURE_AUDIT.md, Phase 9).
 */
public final class WiiMEventClient {
    public static final int UPNP_PORT = 49152;
    public static final String[] DEFAULT_PATHS = { "/upnp/event/rendertransport1", "/upnp/event/rendercontrol1" };
    private static final int MAX_BODY = 64 * 1024, TIMEOUT_S = 120, IO_MS = 3000;

    private final String host; private final int port; private final String[] paths; private final Runnable onEvent;
    private ServerSocket server; private Thread acceptor, renewer; private volatile boolean running;
    private final List<String[]> subs = new ArrayList<>();   // {path, sid}
    private volatile int notifies;

    public WiiMEventClient(String host, int port, String[] paths, Runnable onEvent) { this.host = host; this.port = port; this.paths = paths; this.onEvent = onEvent; }
    public WiiMEventClient(String host, Runnable onEvent) { this(host, UPNP_PORT, DEFAULT_PATHS, onEvent); }

    public int notifyCount() { return notifies; }
    public synchronized int subscriptionCount() { return subs.size(); }

    public synchronized void start() {
        if (running) return;
        running = true;
        try { server = new ServerSocket(0, 8); } catch (IOException e) { running = false; return; }
        acceptor = new Thread(this::acceptLoop, "wiim-events"); acceptor.setDaemon(true); acceptor.start();
        renewer = new Thread(this::renewLoop, "wiim-events-renew"); renewer.setDaemon(true); renewer.start();
    }

    public void stop() {
        List<String[]> copy;
        synchronized (this) {
            if (!running) return;
            running = false;
            try { if (server != null) server.close(); } catch (IOException ignored) {}
            copy = new ArrayList<>(subs); subs.clear();
        }
        if (renewer != null) renewer.interrupt();
        if (copy.isEmpty()) return;
        Thread u = new Thread(() -> { for (String[] s : copy) { try { request("UNSUBSCRIBE", s[0], "SID: " + s[1] + "\r\n", null); } catch (Exception ignored) {} } }, "wiim-events-unsub");   // never block the caller (may be the UI thread)
        u.setDaemon(true); u.start();
    }

    // ---- outgoing ----
    private void renewLoop() {
        long next = 0;
        while (running) {
            try {
                if (System.currentTimeMillis() >= next) {
                    refresh(); next = System.currentTimeMillis() + TIMEOUT_S * 500L;   // half the timeout
                }
                Thread.sleep(1000);
            } catch (InterruptedException e) { return; }
        }
    }

    private void refresh() {
        for (String p : paths) {
            if (!running) return;
            String sid = null;
            synchronized (this) { for (String[] s : subs) if (s[0].equals(p)) sid = s[1]; }
            try {
                int[] cb = new int[1]; String[] hdr = new String[1];
                String extra = sid != null ? "SID: " + sid + "\r\n" : "CALLBACK: <http://%LOCAL%:" + server.getLocalPort() + "/n>\r\nNT: upnp:event\r\n";
                String resp = request("SUBSCRIBE", p, extra + "TIMEOUT: Second-" + TIMEOUT_S + "\r\n", cb);
                if (resp != null && resp.startsWith("HTTP/1.1 200") || resp != null && resp.startsWith("HTTP/1.0 200")) {
                    String got = header(resp, "SID");
                    if (got != null) synchronized (this) { subs.removeIf(s -> s[0].equals(p)); subs.add(new String[] { p, got }); }
                } else synchronized (this) { subs.removeIf(s -> s[0].equals(p)); }   // rejected: try a fresh subscribe next round
            } catch (Exception e) { synchronized (this) { subs.removeIf(s -> s[0].equals(p)); } }
        }
    }

    /** One request/response. "%LOCAL%" in the headers is replaced with the local address of this very connection. */
    private String request(String method, String path, String headers, int[] unused) throws IOException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), IO_MS); s.setSoTimeout(IO_MS);
            String local = s.getLocalAddress().getHostAddress();
            String req = method + " " + path + " HTTP/1.1\r\nHOST: " + host + ":" + port + "\r\n" + headers.replace("%LOCAL%", local) + "Content-Length: 0\r\nConnection: close\r\n\r\n";
            OutputStream o = s.getOutputStream(); o.write(req.getBytes(StandardCharsets.US_ASCII)); o.flush();
            ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[1024]; int n;
            try { while (b.size() < 8192 && (n = s.getInputStream().read(buf)) > 0) { b.write(buf, 0, n); if (new String(b.toByteArray(), StandardCharsets.ISO_8859_1).contains("\r\n\r\n")) break; } } catch (java.net.SocketTimeoutException ignored) {}
            return new String(b.toByteArray(), StandardCharsets.ISO_8859_1);
        }
    }

    static String header(String resp, String name) {
        for (String line : resp.split("\r\n")) { int i = line.indexOf(':'); if (i > 0 && line.substring(0, i).trim().equalsIgnoreCase(name)) return line.substring(i + 1).trim(); }
        return null;
    }

    // ---- incoming ----
    private void acceptLoop() {
        InetAddress dev;
        try { dev = InetAddress.getByName(host); } catch (IOException e) { return; }
        while (running) {
            try {
                Socket c = server.accept();
                if (!c.getInetAddress().equals(dev)) { c.close(); continue; }   // only the device itself may notify us
                handle(c);
            } catch (IOException e) { if (!running) return; }
        }
    }

    private void handle(Socket c) {
        try (Socket s = c) {
            s.setSoTimeout(IO_MS);
            InputStream in = s.getInputStream(); ByteArrayOutputStream head = new ByteArrayOutputStream();
            int state = 0, ch;
            while (head.size() < 8192 && (ch = in.read()) >= 0) {   // read up to the blank line
                head.write(ch); state = (ch == '\r' && (state == 0 || state == 2)) ? state + 1 : (ch == '\n' && (state == 1 || state == 3)) ? state + 1 : 0;
                if (state == 4) break;
            }
            String h = new String(head.toByteArray(), StandardCharsets.ISO_8859_1);
            boolean ok = h.startsWith("NOTIFY ") && state == 4;
            int len = 0; String cl = header(h, "Content-Length"); if (cl != null) { try { len = Integer.parseInt(cl); } catch (NumberFormatException ignored) {} }
            if (ok && len >= 0 && len <= MAX_BODY) { int got = 0; byte[] buf = new byte[2048]; while (got < len) { int n = in.read(buf, 0, Math.min(buf.length, len - got)); if (n < 0) break; got += n; } }
            else ok = false;
            OutputStream o = s.getOutputStream();
            o.write((ok ? "HTTP/1.1 200 OK\r\n" : "HTTP/1.1 400 Bad Request\r\n").concat("Content-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII)); o.flush();
            if (ok) { notifies++; try { onEvent.run(); } catch (RuntimeException ignored) {} }
        } catch (IOException ignored) {}
    }
}
