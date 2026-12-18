package com.grape.play.wiim.discovery;

import com.grape.play.wiim.api.JdkPlainHttp;
import com.grape.play.wiim.api.JdkWiiMTransport;
import com.grape.play.wiim.api.WiiMEndpointResolver;
import com.grape.play.wiim.api.WiiMHttpTransport;
import com.grape.play.wiim.api.WiiMResponseParser;
import com.grape.play.wiim.device.WiiMDevice;
import com.grape.play.wiim.model.WiiMDeviceInfo;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Discovery pipeline: SSDP → device description → LinkPlay check → getStatusEx (identity). Also [identify] for a cached or user-typed IP (no multicast needed).
 * Network access is injected so the pipeline is testable; defaults use the JDK transports.
 */
public final class WiiMDiscovery {
    public interface Http { String describe(String url) throws IOException; WiiMHttpTransport transportFor(String host); }
    private final SsdpScanner scanner; private final Http http; private final java.util.function.LongSupplier clock;

    public WiiMDiscovery(SsdpScanner scanner) { this(scanner, new Http() {
        public String describe(String url) throws IOException { return JdkPlainHttp.get(url, 3000); }
        public WiiMHttpTransport transportFor(String host) { return new JdkWiiMTransport(host, null); }
    }, System::currentTimeMillis); }
    public WiiMDiscovery(SsdpScanner scanner, Http http, java.util.function.LongSupplier clock) { this.scanner = scanner; this.http = http; this.clock = clock; }

    /** Full scan. LinkPlay devices are identified through getStatusEx; other UPnP AV renderers are returned as generic devices; anything else is ignored. */
    public List<WiiMDevice> discover(List<java.net.InetAddress> nics, int listenMs) {
        return discoverFromLocations(scanner.scan(nics, listenMs));
    }

    /** Second half of [discover], separated so it can be tested without sockets. Keys of [locs] are LOCATION URLs. */
    public List<WiiMDevice> discoverFromLocations(Map<String, String> locs) {
        List<WiiMDevice> out = new ArrayList<>(); java.util.Set<String> hosts = new java.util.HashSet<>();
        for (String loc : locs.keySet()) {
            try {
                String host = new URL(loc).getHost();
                if (!hosts.add(host)) continue;
                WiiMDevice d = identifyFromDescription(loc, host);
                if (d != null) out.add(d);
            } catch (Exception ignored) { }
        }
        return out;
    }

    private WiiMDevice identifyFromDescription(String loc, String host) throws IOException {
        DeviceDescriptionParser.Description d = DeviceDescriptionParser.parse(http.describe(loc));
        if (d == null) return null;
        if (d.isLinkplay()) return identify(host);
        return upnpDevice(d, loc, host);
    }

    /** A generic UPnP AV renderer (JBL, Yamaha MusicCast, ...) from its description; null if it has no AVTransport. */
    private WiiMDevice upnpDevice(DeviceDescriptionParser.Description d, String loc, String host) {
        if (!d.isAvRenderer() || !WiiMEndpointResolver.isPrivateLanHost(host)) return null;
        String udn = d.udn.startsWith("uuid:") ? d.udn.substring(5) : d.udn;
        String name = d.friendlyName.isEmpty() ? (d.modelName.isEmpty() ? host : d.modelName) : d.friendlyName;
        String model = d.modelName.isEmpty() ? "UPnP" : d.modelName;
        return new WiiMDevice(udn.isEmpty() ? "upnp-" + host : udn, name, host, d.manufacturer, model, null, clock.getAsLong(), loc);
    }

    /** Asks getStatusEx on [host] (cached IP / manual entry / after a description match). Null if unreachable or not a LinkPlay device. */
    public WiiMDevice identify(String host) {
        if (!WiiMEndpointResolver.isPrivateLanHost(host)) return null;
        try {
            WiiMHttpTransport t = http.transportFor(host);
            WiiMDeviceInfo i = WiiMResponseParser.parseStatusEx(t.get(WiiMEndpointResolver.request(WiiMEndpointResolver.GET_STATUS_EX)));
            if (i == null || i.uuid.isEmpty()) return identifyUpnp(host);
            String pin = t instanceof JdkWiiMTransport ? ((JdkWiiMTransport) t).pinnedSha256() : null;
            return new WiiMDevice(i.uuid, i.name.isEmpty() ? host : i.name, host, i.firmware, i.project, pin, clock.getAsLong());
        } catch (Exception e) { return identifyUpnp(host); }
    }

    /** Not a LinkPlay device: ask the host for its UPnP description (unicast M-SEARCH) and accept it as a generic AV renderer. */
    private WiiMDevice identifyUpnp(String host) {
        try {
            String loc = scanner.probe(host, 2500);
            if (loc.isEmpty()) return null;
            return upnpDevice(DeviceDescriptionParser.parse(http.describe(loc)), loc, host);
        } catch (Exception e) { return null; }
    }
}
