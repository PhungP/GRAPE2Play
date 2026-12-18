package com.grape.play.wiim.discovery;

import java.util.Locale;

/** Parses SSDP datagrams. Pure string logic. */
public final class SsdpParser {
    private SsdpParser() {}
    public static String msearch(String st, int mx) {
        return "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: " + mx + "\r\nST: " + st + "\r\nUSER-AGENT: Android UPnP/1.1 GRAPE2Play-WiiM/1\r\n\r\n";
    }
    /** Value of an HTTP-style header (case-insensitive), or "". */
    public static String header(String reply, String name) {
        if (reply == null) return "";
        String key = name.toLowerCase(Locale.ROOT) + ":";
        for (String line : reply.split("\r?\n")) if (line.toLowerCase(Locale.ROOT).startsWith(key)) return line.substring(key.length()).trim();
        return "";
    }
    /** LOCATION if it is an http URL, else "". */
    public static String location(String reply) {
        String l = header(reply, "location");
        return (l.length() <= 512 && l.toLowerCase(Locale.ROOT).startsWith("http://")) ? l : "";
    }
    public static boolean isSearchResponse(String reply) { return reply != null && reply.startsWith("HTTP/1.1 200"); }
}
