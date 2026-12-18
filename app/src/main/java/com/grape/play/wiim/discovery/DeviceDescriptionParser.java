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
        Description(String f, String m, String mo, String u, String b, List<String> s) { friendlyName = f; manufacturer = m; modelName = mo; udn = u; urlBase = b; serviceTypes = s; }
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
        String name = tag(xml, "friendlyName"), model = tag(xml, "modelName");
        if (name.isEmpty() && model.isEmpty() && svc.isEmpty()) return null;
        return new Description(name, tag(xml, "manufacturer"), model, tag(xml, "UDN"), tag(xml, "URLBase"), svc);
    }
}
