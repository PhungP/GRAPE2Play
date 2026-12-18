package com.grape.play.wiim.api;

import com.grape.play.wiim.control.WiiMCommandResult;
import com.grape.play.wiim.model.WiiMPreset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Reads the device's presets (`getPresetInfo`) and starts one (`MCUKeyShortClick:n`). UNVERIFIED on real hardware: the reply layout
 * {"preset_num":N,"preset_list":[{"number":1,"name":"..","url":"..","source":"..","picurl":".."}]} and the 1-based key number come from community
 * documentation (pywiim / forum), not from a device. Blocking; never throws.
 */
public final class WiiMPresetClient {
    public static final int MAX = 20;
    private final WiiMHttpTransport t;
    public WiiMPresetClient(WiiMHttpTransport t) { this.t = t; }

    /** Configured presets (empty slots are skipped), or an empty list on any failure / unsupported device. */
    public List<WiiMPreset> fetch() {
        try { return parse(t.get(WiiMEndpointResolver.request(WiiMEndpointResolver.GET_PRESET_INFO))); } catch (Exception e) { return Collections.emptyList(); }
    }

    public WiiMCommandResult play(int number) {
        if (number < 1 || number > MAX) return WiiMCommandResult.FAILED;
        String body;
        try { body = t.get(WiiMEndpointResolver.request(WiiMEndpointResolver.presetKey(number))); } catch (Exception e) { return WiiMCommandResult.UNREACHABLE; }
        if (WiiMResponseParser.isOk(body)) return WiiMCommandResult.OK;
        return WiiMResponseParser.isUnknownCommand(body) ? WiiMCommandResult.UNSUPPORTED : WiiMCommandResult.FAILED;
    }

    @SuppressWarnings("unchecked")
    static List<WiiMPreset> parse(String body) {
        List<WiiMPreset> out = new ArrayList<>();
        Map<String, Object> o = MiniJson.asObject(MiniJson.tryParse(body));
        if (o == null || !(o.get("preset_list") instanceof List)) return out;
        int idx = 0;
        for (Object e : (List<Object>) o.get("preset_list")) {
            idx++;
            Map<String, Object> p = MiniJson.asObject(e);
            if (p == null || out.size() >= MAX) continue;
            String name = WiiMResponseParser.clean(HexText.decodeOrSame(WiiMResponseParser.text(p, "name")));
            if (name.isEmpty()) continue;
            int n = (int) WiiMResponseParser.num(p, "number", idx);
            if (n < 1 || n > MAX) continue;
            out.add(new WiiMPreset(n, name, WiiMResponseParser.clean(WiiMResponseParser.text(p, "source")), WiiMResponseParser.artUrl(WiiMResponseParser.text(p, "picurl"))));
        }
        return out;
    }
}
