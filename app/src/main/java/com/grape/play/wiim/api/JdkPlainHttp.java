package com.grape.play.wiim.api;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Plain-HTTP GET for UPnP device descriptions (port 49152). Private-LAN hosts only, no redirects, 256 KB cap. */
public final class JdkPlainHttp {
    private JdkPlainHttp() {}
    public static String get(String url, int timeoutMs) throws IOException {
        URL u = new URL(url);
        if (!u.getProtocol().equals("http") || !WiiMEndpointResolver.isPrivateLanHost(u.getHost())) throw new IOException("not allowed: " + url);
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setInstanceFollowRedirects(false); c.setConnectTimeout(timeoutMs); c.setReadTimeout(timeoutMs); c.setUseCaches(false);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; int n;
                while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > 256 * 1024) throw new IOException("too large"); }
                return o.toString("UTF-8");
            }
        } finally { c.disconnect(); }
    }

    /** Plain-HTTP GET of binary data (cover art). Private-LAN host only, no redirects, [maxBytes] cap. */
    public static byte[] getBytes(String url, int timeoutMs, int maxBytes) throws IOException {
        URL u = new URL(url);
        if (!u.getProtocol().equals("http") || !WiiMEndpointResolver.isPrivateLanHost(u.getHost())) throw new IOException("not allowed");
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setInstanceFollowRedirects(false); c.setConnectTimeout(timeoutMs); c.setReadTimeout(timeoutMs); c.setUseCaches(false);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
                while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > maxBytes) throw new IOException("too large"); }
                return o.toByteArray();
            }
        } finally { c.disconnect(); }
    }

    /** SOAP POST to a UPnP control URL. Private-LAN host only, no redirects, [maxBytes] response cap. */
    public static String soap(String host, int port, String path, String serviceType, String action, String bodyXml, int timeoutMs, int maxBytes) throws IOException {
        return soap(host, port, path, serviceType, action, bodyXml, timeoutMs, maxBytes, true);
    }

    /** As above; [requireLan]=false only for loopback fakes in tests. */
    static String soap(String host, int port, String path, String serviceType, String action, String bodyXml, int timeoutMs, int maxBytes, boolean requireLan) throws IOException {
        if ((requireLan && !WiiMEndpointResolver.isPrivateLanHost(host)) || !path.startsWith("/")) throw new IOException("not allowed");
        String env = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:" + action + " xmlns:u=\"" + serviceType + "\">" + bodyXml + "</u:" + action + "></s:Body></s:Envelope>";
        HttpURLConnection c = (HttpURLConnection) new URL("http", host, port, path).openConnection();
        c.setInstanceFollowRedirects(false); c.setConnectTimeout(timeoutMs); c.setReadTimeout(timeoutMs); c.setUseCaches(false); c.setDoOutput(true); c.setRequestMethod("POST");
        c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\""); c.setRequestProperty("SOAPACTION", "\"" + serviceType + "#" + action + "\"");
        try {
            c.getOutputStream().write(env.getBytes("UTF-8"));
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; int n;
                while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > maxBytes) throw new IOException("too large"); }
                return o.toString("UTF-8");
            }
        } finally { c.disconnect(); }
    }
}
