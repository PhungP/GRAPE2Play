package com.grape.play.wiim.discovery;

import com.grape.play.wiim.api.WiiMEndpointResolver;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Small SSDP scanner (multicast on each IPv4 NIC + optional unicast probe). Deliberately NOT a copy of Renderers.kt's /24 sweep: it sends a few M-SEARCH
 * packets and never touches that class or its prefs. Replies are accepted only from private-LAN IPv4 sources. [MulticastGuard] lets the Android layer hold a MulticastLock.
 */
public final class SsdpScanner {
    public interface MulticastGuard { void acquire(); void release(); MulticastGuard NONE = new MulticastGuard() { public void acquire() {} public void release() {} }; }
    public static final String ST_RENDERER = "urn:schemas-upnp-org:device:MediaRenderer:1", ST_SERVER = "urn:schemas-upnp-org:device:MediaServer:1";
    private final MulticastGuard guard;
    public SsdpScanner(MulticastGuard guard) { this.guard = guard == null ? MulticastGuard.NONE : guard; }

    public static List<InetAddress> localIpv4() {
        List<InetAddress> out = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces()))
                if (ni.isUp() && !ni.isLoopback() && ni.supportsMulticast())
                    for (InetAddress a : Collections.list(ni.getInetAddresses())) if (a instanceof Inet4Address && !a.isLoopbackAddress()) out.add(a);
        } catch (Exception ignored) { }
        return out;
    }

    /** Multicast scan; returns LOCATION → source IP (first seen). Blocks for about [listenMs]. */
    public Map<String, String> scan(List<InetAddress> nics, int listenMs) { return scan(nics, listenMs, ST_RENDERER); }

    /** As above for another search target (e.g. [ST_SERVER] for the music library). */
    public Map<String, String> scan(List<InetAddress> nics, int listenMs, String st) {
        final Map<String, String> found = Collections.synchronizedMap(new LinkedHashMap<String, String>());
        guard.acquire();
        try {
            List<Thread> ts = new ArrayList<>();
            for (final InetAddress nic : nics) {
                Thread t = new Thread(() -> { try { searchOn(nic, listenMs, found, st); } catch (Exception ignored) { } }, "wiim-ssdp");
                t.setDaemon(true); t.start(); ts.add(t);
            }
            for (Thread t : ts) try { t.join(listenMs + 1500L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        } finally { guard.release(); }
        return found;
    }

    private void searchOn(InetAddress nic, int listenMs, Map<String, String> found, String st) throws Exception {
        try (MulticastSocket s = new MulticastSocket(new InetSocketAddress(nic, 0))) {
            try { s.setNetworkInterface(NetworkInterface.getByInetAddress(nic)); } catch (Exception ignored) { }
            s.setTimeToLive(2); s.setSoTimeout(300);
            InetAddress grp = InetAddress.getByName("239.255.255.250");
            byte[] m = SsdpParser.msearch(st, 2).getBytes(StandardCharsets.US_ASCII);
            long end = System.currentTimeMillis() + listenMs, next = 0; int round = 0; byte[] buf = new byte[4096];
            while (System.currentTimeMillis() < end) {
                if (round < 3 && System.currentTimeMillis() >= next) { try { s.send(new DatagramPacket(m, m.length, grp, 1900)); } catch (Exception ignored) { } round++; next = System.currentTimeMillis() + 1000; }
                try { accept(s, buf, found); } catch (SocketTimeoutException ignored) { }
            }
        }
    }

    /** Unicast M-SEARCH to one host (many devices ignore multicast on power-saving Wi-Fi). Returns the LOCATION or "". */
    public String probe(String host, int listenMs) {
        if (!WiiMEndpointResolver.isPrivateLanHost(host)) return "";
        Map<String, String> found = new LinkedHashMap<>();
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(300);
            InetAddress ip = InetAddress.getByName(host);
            byte[] m = SsdpParser.msearch(ST_RENDERER, 1).getBytes(StandardCharsets.US_ASCII);
            long end = System.currentTimeMillis() + listenMs, next = 0; int round = 0; byte[] buf = new byte[4096];
            while (System.currentTimeMillis() < end && found.isEmpty()) {
                if (round < 3 && System.currentTimeMillis() >= next) { s.send(new DatagramPacket(m, m.length, ip, 1900)); round++; next = System.currentTimeMillis() + 800; }
                try { accept(s, buf, found); } catch (SocketTimeoutException ignored) { }
            }
        } catch (Exception ignored) { }
        return found.isEmpty() ? "" : found.keySet().iterator().next();
    }

    private static void accept(DatagramSocket s, byte[] buf, Map<String, String> found) throws Exception {
        DatagramPacket p = new DatagramPacket(buf, buf.length);
        s.receive(p);
        String src = p.getAddress().getHostAddress();
        if (!WiiMEndpointResolver.isPrivateLanHost(src)) return;
        String reply = new String(p.getData(), 0, p.getLength(), StandardCharsets.US_ASCII);
        if (!SsdpParser.isSearchResponse(reply)) return;
        String loc = SsdpParser.location(reply);
        if (!loc.isEmpty() && found.size() < 64) found.putIfAbsent(loc, src);
    }
}
