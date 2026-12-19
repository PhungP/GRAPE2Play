package com.grape.play.wiim.api;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * HTTPS transport for ONE WiiM device. WiiM serves httpapi.asp over HTTPS with a self-signed certificate (observed on a WiiM Ultra, fw 5.2.836052; HTTP 80 closed).
 * Trust is scoped: this object only ever connects to [host] (validated private-LAN IPv4), uses its own SSLSocketFactory (the JVM/Android defaults are never touched),
 * and applies trust-on-first-use pinning of the certificate SHA-256 for the life of the instance (or a fingerprint supplied by the caller): a different certificate later = IOException.
 * Redirects are disabled, responses are size-capped, and artwork fetches are restricted to the same host.
 */
public final class JdkWiiMTransport implements WiiMHttpTransport {
    public static final int MAX_BODY = 512 * 1024;
    public static final int MAX_ART = 16 * 1024 * 1024;   // hi-res covers can be 5+ MB (e.g. 3145x3167 jpeg); decoded downsampled
    private final String host; private final int port; private final int connectMs, readMs;
    private volatile String pin;                 // hex SHA-256 of the leaf certificate, null until first connection
    private final SSLSocketFactory sf; private final HostnameVerifier hv;

    public JdkWiiMTransport(String host, String pinnedSha256OrNull) { this(host, 443, pinnedSha256OrNull, 3000, 5000); }
    public JdkWiiMTransport(String host, int port, String pinnedSha256OrNull, int connectMs, int readMs) {
        if (!WiiMEndpointResolver.isPrivateLanHost(host)) throw new IllegalArgumentException("not a private LAN IPv4: " + host);
        this.host = host; this.port = port; this.connectMs = connectMs; this.readMs = readMs; this.pin = pinnedSha256OrNull;
        try {
            SSLContext c = SSLContext.getInstance("TLS");
            c.init(null, new TrustManager[]{new PinTrust()}, new SecureRandom());
            sf = c.getSocketFactory();
        } catch (Exception e) { throw new IllegalStateException(e); }
        final String h = host;
        hv = (name, session) -> h.equals(name);   // we connect by IP literal; names other than the configured host are refused
    }

    public String host() { return host; }
    /** Certificate fingerprint learned (or supplied); persist it to keep pinning across runs. */
    public String pinnedSha256() { return pin; }

    @Override public String get(String pathAndQuery) throws IOException {
        if (pathAndQuery == null || !pathAndQuery.startsWith("/")) throw new IOException("bad path");
        return new String(fetch("https://" + host + (port == 443 ? "" : ":" + port) + pathAndQuery, MAX_BODY), java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Fetches bytes (artwork) from an absolute https/http URL; the host MUST equal this device's host. */
    public byte[] getBytes(String absoluteUrl, int maxBytes) throws IOException { return fetch(absoluteUrl, Math.min(maxBytes, MAX_ART)); }

    private byte[] fetch(String url, int max) throws IOException {
        URL u = new URL(url);
        if (!u.getHost().equals(host)) throw new IOException("host not allowed: " + u.getHost());
        String p = u.getProtocol();
        if (!p.equals("https") && !p.equals("http")) throw new IOException("scheme not allowed");
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        if (c instanceof HttpsURLConnection) { ((HttpsURLConnection) c).setSSLSocketFactory(sf); ((HttpsURLConnection) c).setHostnameVerifier(hv); }
        c.setInstanceFollowRedirects(false); c.setConnectTimeout(connectMs); c.setReadTimeout(readMs); c.setUseCaches(false);
        c.setRequestProperty("Accept", "*/*"); c.setRequestProperty("Connection", "close");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            long len = c.getContentLengthLong();
            if (len > max) throw new IOException("response too large");
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
                while ((n = in.read(b)) > 0) { out.write(b, 0, n); if (out.size() > max) throw new IOException("response too large"); }
                return out.toByteArray();
            }
        } finally { c.disconnect(); }
    }

    private final class PinTrust implements X509TrustManager {
        @Override public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException { throw new CertificateException("client auth not supported"); }
        @Override public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            if (chain == null || chain.length == 0) throw new CertificateException("no certificate");
            String fp;
            try { fp = hex(MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded())); } catch (Exception e) { throw new CertificateException(e); }
            synchronized (JdkWiiMTransport.this) {
                if (pin == null) pin = fp;
                else if (!pin.equalsIgnoreCase(fp)) throw new CertificateException("certificate changed (pin mismatch)");
            }
        }
        @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x & 0xFF)); return s.toString(); }
}
