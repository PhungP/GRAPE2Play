package com.grape.play;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.ByteBuffer;

/**
 * Đọc thẻ và ảnh bìa của file WAV: chunk LIST/INFO và chunk "id3 " (ID3v2.3/2.4). MediaMetadataRetriever thường bỏ qua cả hai.
 * Chỉ đọc; dữ liệu hỏng thì trả về phần đã đọc được. Thẻ ID3 được ưu tiên hơn INFO.
 */
public final class WavMeta {
    private WavMeta() {}
    private static final int MAX_TAG = 8 << 20, MAX_CHUNKS = 256;

    public static final class Meta {
        public String title = "", artist = "", album = "", albumArtist = "", genre = "", composer = "";
        public int track, disc, year, sampleRate, bits, channels;
        public long dataBytes, byteRate;
        public byte[] picture;
        public long durationMs() { return byteRate > 0 ? dataBytes * 1000L / byteRate : 0L; }
    }

    private static long le32(byte[] b, int p) { return (b[p] & 0xffL) | (b[p + 1] & 0xffL) << 8 | (b[p + 2] & 0xffL) << 16 | (b[p + 3] & 0xffL) << 24; }
    private static int le16(byte[] b, int p) { return (b[p] & 0xff) | (b[p + 1] & 0xff) << 8; }
    private static int be32(byte[] b, int p) { return (b[p] & 0xff) << 24 | (b[p + 1] & 0xff) << 16 | (b[p + 2] & 0xff) << 8 | (b[p + 3] & 0xff); }
    private static int syncsafe(byte[] b, int p) { return (b[p] & 0x7f) << 21 | (b[p + 1] & 0x7f) << 14 | (b[p + 2] & 0x7f) << 7 | (b[p + 3] & 0x7f); }
    private static String ascii(byte[] b, int p, int n) { return new String(b, p, n, Charset.forName("ISO-8859-1")); }

    private static int read(ByteSource s, long pos, byte[] b) throws IOException {
        int got = 0;
        while (got < b.length) { int n = s.readAt(pos + got, b, got, b.length - got); if (n <= 0) break; got += n; }
        return got;
    }

    /** null = không phải file RIFF/WAVE. [withPicture] = false thì không giữ ảnh. */
    public static Meta read(ByteSource s, boolean withPicture) throws IOException {
        byte[] h = new byte[12];
        if (read(s, 0, h) < 12 || !ascii(h, 0, 4).equals("RIFF") || !ascii(h, 8, 4).equals("WAVE")) return null;
        Meta m = new Meta();
        long len = s.length(), pos = 12;
        byte[] info = null, id3 = null;
        byte[] ch = new byte[8];
        for (int i = 0; i < MAX_CHUNKS && (len <= 0 || pos + 8 <= len); i++) {
            if (read(s, pos, ch) < 8) break;
            String id = ascii(ch, 0, 4);
            long size = le32(ch, 4), body = pos + 8;
            if (id.equals("fmt ") && size >= 16) {
                byte[] f = new byte[16];
                if (read(s, body, f) == 16) { m.channels = le16(f, 2); m.sampleRate = (int) le32(f, 4); m.byteRate = le32(f, 8); m.bits = le16(f, 14); }
            } else if (id.equals("data")) {
                m.dataBytes = len > 0 ? Math.min(size, len - body) : size;
            } else if ((id.equals("LIST") || id.equalsIgnoreCase("id3 ")) && size > 4 && size <= MAX_TAG) {
                byte[] b = new byte[(int) size];
                int got = read(s, body, b);
                if (got == b.length) {
                    if (id.equals("LIST")) { if (ascii(b, 0, 4).equals("INFO")) info = b; }
                    else id3 = b;
                }
            }
            pos = body + size + (size & 1);
        }
        if (info != null) readInfo(info, m);
        if (id3 != null) readId3(id3, m, withPicture);
        return m;
    }

    /** INFO không khai báo bảng mã: thử UTF-8 trước, không hợp lệ thì ISO-8859-1. */
    private static String infoText(byte[] b, int p, int n) {
        while (n > 0 && b[p + n - 1] == 0) n--;
        try {
            return Charset.forName("UTF-8").newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b, p, n)).toString().trim();
        } catch (java.nio.charset.CharacterCodingException e) { return new String(b, p, n, Charset.forName("ISO-8859-1")).trim(); }
    }

    private static int leadingInt(String v) {
        int n = 0, i = 0;
        while (i < v.length() && i < 9 && v.charAt(i) >= '0' && v.charAt(i) <= '9') n = n * 10 + (v.charAt(i++) - '0');
        return n;
    }
    private static int yearOf(String v) { int y = v.length() >= 4 ? leadingInt(v.substring(0, 4)) : 0; return y >= 1000 && y <= 2999 ? y : 0; }

    private static void readInfo(byte[] b, Meta m) {
        int p = 4;
        while (p + 8 <= b.length) {
            String id = ascii(b, p, 4);
            long n = le32(b, p + 4);
            if (n < 0 || n > b.length - p - 8) break;
            String v = infoText(b, p + 8, (int) n);
            if (!v.isEmpty()) switch (id) {
                case "INAM": m.title = v; break;
                case "IART": m.artist = v; break;
                case "IPRD": m.album = v; break;
                case "IGNR": m.genre = v; break;
                case "IMUS": m.composer = v; break;
                case "ICRD": m.year = yearOf(v); break;
                case "ITRK": case "IPRT": m.track = leadingInt(v); break;
                default: break;
            }
            p += 8 + (int) n + ((int) n & 1);
        }
    }

    private static String id3Text(byte[] b, int p, int n) {
        if (n < 2) return "";
        int enc = b[p];
        String cs = enc == 1 ? "UTF-16" : enc == 2 ? "UTF-16BE" : enc == 3 ? "UTF-8" : "ISO-8859-1";
        String v = new String(b, p + 1, n - 1, Charset.forName(cs));
        int z = v.indexOf('\u0000');
        return (z >= 0 ? v.substring(0, z) : v).trim();
    }

    private static void readId3(byte[] b, Meta m, boolean withPicture) {
        if (b.length < 10 || !ascii(b, 0, 3).equals("ID3")) return;
        int ver = b[3];
        if (ver != 3 && ver != 4) return;
        int end = Math.min(b.length, 10 + syncsafe(b, 6));
        int p = 10;
        if ((b[5] & 0x40) != 0 && p + 4 <= end) p += ver == 4 ? syncsafe(b, p) : be32(b, p) + 4;   // bỏ qua extended header
        boolean front = false;
        while (p >= 10 && p + 10 <= end) {
            String id = ascii(b, p, 4);
            if (id.charAt(0) == 0) break;
            int n = ver == 4 ? syncsafe(b, p + 4) : be32(b, p + 4);
            if (n <= 0 || n > end - p - 10) break;
            int f = p + 10;
            if (id.charAt(0) == 'T') {
                String v = id3Text(b, f, n);
                if (!v.isEmpty()) switch (id) {
                    case "TIT2": m.title = v; break;
                    case "TPE1": m.artist = v; break;
                    case "TALB": m.album = v; break;
                    case "TPE2": m.albumArtist = v; break;
                    case "TCON": m.genre = v; break;
                    case "TCOM": m.composer = v; break;
                    case "TRCK": m.track = leadingInt(v); break;
                    case "TPOS": m.disc = leadingInt(v); break;
                    case "TDRC": case "TYER": m.year = yearOf(v); break;
                    default: break;
                }
            } else if (id.equals("APIC") && withPicture && !front) {
                // encoding, MIME\0, loại ảnh, mô tả\0 (2 byte 0 nếu UTF-16), dữ liệu ảnh
                int enc = b[f], q = f + 1, e = f + n;
                while (q < e && b[q] != 0) q++;
                q++;
                if (q < e) {
                    int type = b[q] & 0xff;
                    q++;
                    if (enc == 1 || enc == 2) { while (q + 1 < e && (b[q] != 0 || b[q + 1] != 0)) q += 2; q += 2; }
                    else { while (q < e && b[q] != 0) q++; q++; }
                    if (q < e && (m.picture == null || type == 3)) { m.picture = java.util.Arrays.copyOfRange(b, q, e); front = type == 3; }
                }
            }
            p = f + n;
        }
    }
}
