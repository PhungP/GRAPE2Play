package com.grape.play.wiim;

import com.grape.play.wiim.api.UpnpAvClient;
import com.grape.play.wiim.control.UpnpPlaybackController;
import com.grape.play.wiim.control.WiiMCommandResult;
import com.grape.play.wiim.device.WiiMDevice;
import com.grape.play.wiim.device.WiiMDeviceRegistry;
import com.grape.play.wiim.discovery.DeviceDescriptionParser;
import com.grape.play.wiim.discovery.SsdpScanner;
import com.grape.play.wiim.discovery.WiiMDiscovery;
import com.grape.play.wiim.model.WiiMPlaybackState;
import com.grape.play.wiim.monitor.UpnpPollEngine;
import com.grape.play.wiim.monitor.WiiMSnapshot;
import java.io.IOException;
import java.util.*;

/** Generic UPnP AV renderer support (JBL / Yamaha MusicCast style devices): description, SOAP polling, control, registry. */
final class WiiMUpnpTests {
    static void check(boolean ok, String n) { WiiMTests.check(ok, n); }
    static void eq(Object a, Object b, String n) { WiiMTests.eq(a, b, n); }

    static final String DESC = "<root><URLBase>http://10.0.0.20:49154/</URLBase><device><deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType><friendlyName>JBL L75ms</friendlyName><manufacturer>JBL</manufacturer><modelName>L75ms</modelName><UDN>uuid:abc-123</UDN>"
        + "<serviceList><service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType><controlURL>/AVT/ctl</controlURL></service>"
        + "<service><serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType><controlURL>/RC/ctl</controlURL></service></serviceList></device></root>";
    static final String DIDL = "&lt;DIDL-Lite&gt;&lt;item&gt;&lt;dc:title&gt;Hotel California&lt;/dc:title&gt;&lt;upnp:artist&gt;Eagles&lt;/upnp:artist&gt;&lt;upnp:album&gt;Hotel &amp;amp; Co&lt;/upnp:album&gt;"
        + "&lt;res sampleFrequency=\"96000\" bitsPerSample=\"24\" bitrate=\"288000\"&gt;http://x/a.flac&lt;/res&gt;&lt;/item&gt;&lt;/DIDL-Lite&gt;";

    static String reply(String action, String inner) { return "<s:Envelope><s:Body><u:" + action + "Response>" + inner + "</u:" + action + "Response></s:Body></s:Envelope>"; }

    static UpnpAvClient fake(final List<String> log, final String[] state, final boolean fail) {
        UpnpAvClient.Soap s = (type, path, action, body) -> {
            log.add(path + " " + action + " " + body);
            if (fail) throw new IOException("connect failed");
            switch (action) {
                case "GetTransportInfo": return reply(action, "<CurrentTransportState>" + state[0] + "</CurrentTransportState>");
                case "GetPositionInfo": return reply(action, "<TrackDuration>0:05:23</TrackDuration><RelTime>0:01:02.500</RelTime><TrackMetaData>" + DIDL + "</TrackMetaData>");
                case "GetVolume": return reply(action, "<CurrentVolume>42</CurrentVolume>");
                case "GetMute": return reply(action, "<CurrentMute>0</CurrentMute>");
                default: return reply(action, "");
            }
        };
        return UpnpAvClient.forTest(s, "urn:schemas-upnp-org:service:AVTransport:1", "/AVT/ctl", "urn:schemas-upnp-org:service:RenderingControl:1", "/RC/ctl");
    }

    static void run() {
        DeviceDescriptionParser.Description d = DeviceDescriptionParser.parse(DESC);
        check(d != null && d.isAvRenderer() && !d.isLinkplay(), "description: AV renderer, not LinkPlay");
        eq(d.controlUrls.get(d.serviceType(":service:AVTransport:")), "/AVT/ctl", "AVTransport control url");
        check(UpnpAvClient.create("http://10.0.0.20:49154/desc.xml", d) != null, "client built from description");
        check(UpnpAvClient.create("http://10.0.0.20:49154/desc.xml", DeviceDescriptionParser.parse("<root><device><friendlyName>TV</friendlyName></device></root>")) == null, "no AVTransport -> no client");

        // polling a playing device
        List<String> log = new ArrayList<>(); String[] st = {"PLAYING"};
        UpnpPollEngine e = new UpnpPollEngine(fake(log, st, false), () -> 1000L);
        WiiMSnapshot s = e.poll();
        eq(s.connection, WiiMSnapshot.Connection.ONLINE, "online");
        eq(s.playback.status, WiiMPlaybackState.Status.PLAY, "playing");
        eq(s.track.title, "Hotel California", "title from DIDL"); eq(s.track.artist, "Eagles", "artist"); eq(s.track.album, "Hotel & Co", "album unescaped");
        eq(s.playback.positionMs, 62500L, "position h:mm:ss.fff"); eq(s.playback.durationMs, 323000L, "duration");
        eq(s.playback.volume, 42, "volume"); eq(s.playback.mute, 0, "mute");
        eq(s.audio.sampleRateHz, 96000, "sample rate from res"); eq(s.audio.bitDepth, 24, "bit depth"); eq(s.audio.bitRateKbps, 2304, "bitrate bytes/s -> kbps");
        eq(s.playback.loopRaw, -99, "repeat unknown on generic UPnP");
        eq(e.nextDelayMs(), UpnpPollEngine.PLAYING_MS, "fast while playing");
        st[0] = "STOPPED"; log.clear(); s = e.poll();
        eq(s.playback.status, WiiMPlaybackState.Status.STOP, "stopped"); check(s.track.isEmpty(), "no track when stopped");
        check(!log.toString().contains("GetPositionInfo"), "position not read while stopped");
        st[0] = "PAUSED_PLAYBACK"; eq(e.poll().playback.status, WiiMPlaybackState.Status.PAUSE, "paused");
        st[0] = "TRANSITIONING"; eq(e.poll().playback.status, WiiMPlaybackState.Status.LOADING, "transitioning = loading");

        // unreachable -> degraded then offline, back-off
        UpnpPollEngine bad = new UpnpPollEngine(fake(new ArrayList<>(), st, true), () -> 5L);
        eq(bad.poll().connection, WiiMSnapshot.Connection.DEGRADED, "1 failure degraded"); bad.poll();
        eq(bad.poll().connection, WiiMSnapshot.Connection.OFFLINE, "3 failures offline");
        check(bad.nextDelayMs() >= UpnpPollEngine.BACKOFF_BASE_MS, "back-off after failures");

        // control
        log.clear(); UpnpPlaybackController c = new UpnpPlaybackController(fake(log, st, false));
        eq(c.resume(), WiiMCommandResult.OK, "play ok"); eq(c.pause(), WiiMCommandResult.OK, "pause ok");
        eq(c.setVolume(150), WiiMCommandResult.OK, "volume ok"); eq(c.setMute(true), WiiMCommandResult.OK, "mute ok");
        eq(c.seekToMs(75000, 323000), WiiMCommandResult.OK, "seek ok");
        String l = log.toString();
        check(l.contains("Play <InstanceID>0</InstanceID><Speed>1</Speed>"), "Play body");
        check(l.contains("<DesiredVolume>100</DesiredVolume>"), "volume clamped to 100");
        check(l.contains("<DesiredMute>1</DesiredMute>"), "mute body");
        check(l.contains("<Unit>REL_TIME</Unit><Target>0:01:15</Target>"), "seek REL_TIME h:mm:ss");
        eq(c.setLoopRaw(1), WiiMCommandResult.UNSUPPORTED, "repeat unsupported");
        eq(new UpnpPlaybackController(fake(new ArrayList<>(), st, true)).next(), WiiMCommandResult.UNREACHABLE, "network error -> unreachable");
        UpnpAvClient noRc = UpnpAvClient.forTest((t, p, a, b) -> reply(a, ""), "urn:x:AVTransport:1", "/a", "", "");
        eq(new UpnpPlaybackController(noRc).setVolume(10), WiiMCommandResult.UNSUPPORTED, "no RenderingControl -> volume unsupported");
        eq(noRc.volume(), -1, "no volume without RenderingControl");

        // discovery: generic AV renderer returned next to nothing else; registry keeps the location
        WiiMDiscovery.Http http = new WiiMDiscovery.Http() {
            public String describe(String url) throws IOException { if (url.contains("10.0.0.20")) return DESC; throw new IOException("x"); }
            public com.grape.play.wiim.api.WiiMHttpTransport transportFor(String host) { return p -> { throw new IOException("not linkplay"); }; }
        };
        Map<String, String> locs = new LinkedHashMap<>(); locs.put("http://10.0.0.20:49154/desc.xml", "10.0.0.20");
        List<WiiMDevice> got = new WiiMDiscovery(new SsdpScanner(null), http, () -> 7L).discoverFromLocations(locs);
        eq(got.size(), 1, "generic renderer discovered");
        eq(got.get(0).uuid, "abc-123", "uuid from UDN"); eq(got.get(0).name, "JBL L75ms", "friendly name"); eq(got.get(0).project, "L75ms", "model"); eq(got.get(0).firmware, "JBL", "manufacturer");
        check(got.get(0).isUpnp(), "marked as UPnP");
        WiiMDeviceRegistry r = new WiiMDeviceRegistry(); r.upsert(got.get(0));
        WiiMDevice back = WiiMDeviceRegistry.fromJson(r.toJson()).get("abc-123");
        check(back != null && back.isUpnp() && back.location.equals("http://10.0.0.20:49154/desc.xml"), "location survives persistence");
        check(WiiMDeviceRegistry.fromJson("{\"v\":1,\"devices\":[{\"uuid\":\"U\",\"name\":\"n\",\"host\":\"10.0.0.1\"}]}").get("U").location.isEmpty(), "old registry entries stay WiiM");
    }
}
