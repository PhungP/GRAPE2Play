package com.grape.play.wiim.discovery;

import com.grape.play.wiim.api.JdkPlainHttp;
import com.grape.play.wiim.api.WiiMEndpointResolver;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Finds UPnP media servers (ContentDirectory: NAS, Plex, MinimServer, JRiver...) = the music library. SSDP → description → ContentDirectory check. */
public final class MediaServerDiscovery {
    public static final class Server {
        public final String udn, name, host, location;
        public Server(String udn, String name, String host, String location) { this.udn = udn; this.name = name; this.host = host; this.location = location; }
    }
    public interface Http { String describe(String url) throws IOException; }
    private final SsdpScanner scanner; private final Http http;
    public MediaServerDiscovery(SsdpScanner scanner) { this(scanner, url -> JdkPlainHttp.get(url, 3000)); }
    public MediaServerDiscovery(SsdpScanner scanner, Http http) { this.scanner = scanner; this.http = http; }

    public List<Server> discover(List<InetAddress> nics, int listenMs) { return fromLocations(scanner.scan(nics, listenMs, SsdpScanner.ST_SERVER)); }

    /** Separated from [discover] so it can be tested without sockets. Keys of [locs] are LOCATION URLs. */
    public List<Server> fromLocations(Map<String, String> locs) {
        List<Server> out = new ArrayList<>(); java.util.Set<String> seen = new java.util.HashSet<>();
        for (String loc : locs.keySet()) {
            try {
                String host = new URL(loc).getHost();
                if (!WiiMEndpointResolver.isPrivateLanHost(host)) continue;
                DeviceDescriptionParser.Description d = DeviceDescriptionParser.parse(http.describe(loc));
                if (d == null || d.serviceType(":service:ContentDirectory:").isEmpty()) continue;
                String udn = d.udn.startsWith("uuid:") ? d.udn.substring(5) : d.udn;
                if (udn.isEmpty()) udn = "server-" + host;
                if (!seen.add(udn)) continue;
                out.add(new Server(udn, d.friendlyName.isEmpty() ? host : d.friendlyName, host, loc));
            } catch (Exception ignored) { }
        }
        return out;
    }
}
