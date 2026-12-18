package com.grape.play.wiim;

import com.grape.play.wiim.api.*;
import com.grape.play.wiim.device.WiiMDevice;
import com.grape.play.wiim.discovery.*;
import com.grape.play.wiim.monitor.*;
import java.util.List;
import java.util.Map;

/** DEV TOOL (not part of the test run): read-only live check against a real device. Usage: java ... WiiMLiveProbe <ip>. Sends only GET getStatusEx/getPlayerStatus/getMetaInfo + SSDP M-SEARCH. */
public final class WiiMLiveProbe {
    public static void main(String[] a) throws Exception {
        String host = a[0];
        SsdpScanner sc = new SsdpScanner(null);
        String loc = sc.probe(host, 4000);
        System.out.println("unicast SSDP LOCATION: " + (loc.isEmpty() ? "(none)" : "ok"));
        Map<String, String> multi = sc.scan(SsdpScanner.localIpv4(), 4000);
        System.out.println("multicast SSDP replies: " + multi.size() + (multi.containsValue(host) ? " (device included)" : " (device NOT seen via multicast)"));
        WiiMDiscovery d = new WiiMDiscovery(sc);
        WiiMDevice dev = d.identify(host);
        System.out.println("identify: " + (dev == null ? "FAILED" : "ok project=" + dev.project + " fw=" + dev.firmware + " pinned=" + (dev.certSha256 != null)));
        if (dev == null) return;
        List<WiiMDevice> viaDiscover = d.discover(SsdpScanner.localIpv4(), 4000);
        boolean seen = false; for (WiiMDevice x : viaDiscover) if (x.uuid.equals(dev.uuid)) seen = true;
        System.out.println("discover() found " + viaDiscover.size() + " linkplay device(s); target included=" + seen);
        // pin enforcement: a transport pinned to a different fingerprint must refuse
        try { new JdkWiiMTransport(host, "00".repeat(32)).get(WiiMEndpointResolver.request("getStatusEx")); System.out.println("pin mismatch: NOT enforced (BAD)"); }
        catch (Exception e) { System.out.println("pin mismatch refused: ok"); }
        // correct pin works
        try { new JdkWiiMTransport(host, dev.certSha256).get(WiiMEndpointResolver.request("getStatusEx")); System.out.println("correct pin accepted: ok"); } catch (Exception e) { System.out.println("correct pin FAILED: " + e); }
        // 3 monitor cycles
        WiiMPollEngine e = new WiiMPollEngine(new JdkWiiMTransport(host, dev.certSha256), System::currentTimeMillis);
        for (int i = 0; i < 3; i++) {
            WiiMSnapshot s = e.poll();
            System.out.println("poll " + i + ": " + s.connection + " status=" + (s.playback == null ? "-" : s.playback.status) + " track=\"" + s.track.title + "\" audio=" + s.audio.sampleRateHz + "/" + s.audio.bitDepth + " next=" + e.nextDelayMs() + "ms");
            Thread.sleep(500);
        }
        WiiMSnapshot s = e.snapshot();
        if (s.track.artUrl.length() > 0) {
            byte[] img = new JdkWiiMTransport(host, dev.certSha256).getBytes(s.track.artUrl, 4_000_000);
            System.out.println("artwork bytes: " + img.length + " magic=" + String.format("%02x%02x", img[0], img[1]));
        }
        // wrong host must be refused for artwork
        try { new JdkWiiMTransport(host, dev.certSha256).getBytes("https://10.9.9.9/x.jpg", 100); System.out.println("art host guard: BAD"); } catch (Exception ex) { System.out.println("art host guard: ok"); }
    }
}
