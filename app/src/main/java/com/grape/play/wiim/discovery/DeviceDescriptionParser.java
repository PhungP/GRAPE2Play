package com.grape.play.wiim.discovery;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads a UPnP device description (XML) with regexes so it runs without an XML library. Never throws; missing fields are "". */
public final class DeviceDescriptionParser {
    private DeviceDescriptionParser() {}
    public static final class Description {
        public final String friendlyName, manufacturer, modelName, udn, urlBase;
        public final List<String> serviceTypes;
        /** serviceType -> controlURL (as written in the description; may be relative). */
        public final java.util.Map<String, String> controlUrls;
        Description(String f, String m, String mo, String u, String b, List<String> s, java.util.Map<String, String> c) { friendlyName = f; manufacturer = m; modelName = mo; udn = u; urlBase = b; serviceTypes = s; controlUrls = c; }
        /** Full serviceType string of the first service whose type contains [fragment] (e.g. ":service:AVTransport:"), or "". */
        public String serviceType(String fragment) { for (String s : serviceTypes) if (s.contains(fragment)) return s; return ""; }
        /** A generic UPnP AV renderer: it exposes AVTransport (RenderingControl is optional: no volume without it). */
        public boolean isAvRenderer() { return !serviceType(":service:AVTransport:").isEmpty(); }
        /** LinkPlay-based renderer (WiiM, Arylic, Audio Pro...): has the proprietary PlayQueue service or a LinkPlay manufacturer. */
        public boolean isLinkplay() {
            if (manufacturer.toLowerCase(java.util.Locale.ROOT).contains("linkplay")) return true;
            for (String s : serviceTypes) if (s.contains("schemas-wiimu-com")) return true;
            return false;
        }
        public boolean isWiim() { return isLinkplay() && (modelName + " " + friendlyName).toLowerCase(java.util.Locale.ROOT).contains("wiim"); }
    }
    private static final int F = Pattern.DOTALL | Pattern.CASE_INSENSITIVE;
    private static String tag(String xml, String name) {
        Matcher m = Pattern.compile("<" + name + "(?:\\s[^>]*)?>(.*?)</" + name + ">", F).matcher(xml);
        if (!m.find()) return "";
        String v = m.group(1).replaceAll("(?s)<!\\[CDATA\\[|\\]\\]>", "").trim();
        return v.length() > 256 ? v.substring(0, 256) : v;
    }
    public static Description parse(String xml) {
        if (xml == null || xml.length() > 256 * 1024) return null;
        List<String> svc = new ArrayList<>();
        Matcher m = Pattern.compile("<serviceType>(.*?)</serviceType>", F).matcher(xml);
        while (m.find() && svc.size() < 32) svc.add(m.group(1).trim());
        java.util.Map<String, String> ctl = new java.util.LinkedHashMap<>();
        Matcher sm = Pattern.compile("<service>(.*?)</service>", F).matcher(xml);
        while (sm.find() && ctl.size() < 32) { String t = tag(sm.group(1), "serviceType"), c = tag(sm.group(1), "controlURL"); if (!t.isEmpty() && !c.isEmpty()) ctl.putIfAbsent(t, c); }
        String name = tag(xml, "friendlyName"), model = tag(xml, "modelName");
        if (name.isEmpty() && model.isEmpty() && svc.isEmpty()) return null;
        return new Description(name, tag(xml, "manufacturer"), model, tag(xml, "UDN"), tag(xml, "URLBase"), svc, ctl);
    }
}
