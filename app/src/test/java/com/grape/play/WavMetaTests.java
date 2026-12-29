package com.grape.play;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.junit.Test;

public class WavMetaTests {
    private static byte[] cat(byte[]... p) { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] x : p) o.write(x, 0, x.length); return o.toByteArray(); }
    private static byte[] a(String s) { try { return s.getBytes("ISO-8859-1"); } catch (Exception e) { throw new AssertionError(e); } }
    private static byte[] u(String s) { try { return s.getBytes("UTF-8"); } catch (Exception e) { throw new AssertionError(e); } }
    private static byte[] le(int v, int n) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) (v >> (8 * i)); return b; }
    private static byte[] be(int v) { return new byte[]{(byte) (v >> 24), (byte) (v >> 16), (byte) (v >> 8), (byte) v}; }
    private static byte[] chunk(String id, byte[] body) { return cat(a(id), le(body.length, 4), body, (body.length & 1) == 1 ? new byte[1] : new byte[0]); }
    private static byte[] frame(String id, byte[] body) { return cat(a(id), be(body.length), new byte[2], body); }
    private static byte[] wav(byte[]... chunks) {
        byte[] body = cat(a("WAVE"), chunk("fmt ", cat(le(1, 2), le(2, 2), le(48000, 4), le(288000, 4), le(6, 2), le(24, 2))), cat(chunks));
        return cat(a("RIFF"), le(body.length, 4), body);
    }
    private static ByteSource src(byte[] d) {
        return new ByteSource() {
            public long length() { return d.length; }
            public int readAt(long pos, byte[] b, int off, int len) throws IOException { if (pos >= d.length) return -1; int n = (int) Math.min(len, d.length - pos); System.arraycopy(d, (int) pos, b, off, n); return n; }
            public void close() {}
        };
    }

    @Test public void readsInfoListAfterData() throws Exception {
        byte[] info = cat(a("INFO"), chunk("INAM", u("Bài hát\0")), chunk("IART", u("Ca sĩ\0")), chunk("IPRD", a("Album\0")), chunk("ITRK", a("3/12\0")), chunk("ICRD", a("2024-01-02\0")));
        WavMeta.Meta m = WavMeta.read(src(wav(chunk("data", new byte[288001]), chunk("LIST", info))), false);
        assertEquals("Bài hát", m.title); assertEquals("Ca sĩ", m.artist); assertEquals("Album", m.album);
        assertEquals(3, m.track); assertEquals(2024, m.year);
        assertEquals(48000, m.sampleRate); assertEquals(24, m.bits); assertEquals(2, m.channels);
        assertEquals(1000, m.durationMs());
    }

    @Test public void id3WinsAndCarriesCover() throws Exception {
        byte[] frames = cat(frame("TIT2", cat(new byte[]{3}, u("Tên ID3"))), frame("TPE2", cat(new byte[]{0}, a("Nhiều"))),
            frame("APIC", cat(new byte[]{0}, a("image/jpeg\0"), new byte[]{3}, a("\0"), new byte[]{(byte) 0xff, (byte) 0xd8, 7})));
        byte[] tag = cat(a("ID3"), new byte[]{3, 0, 0, 0, 0, (byte) (frames.length >> 7), (byte) (frames.length & 127)}, frames);
        byte[] info = cat(a("INFO"), chunk("INAM", a("Tên INFO\0")));
        byte[] file = wav(chunk("LIST", info), chunk("data", new byte[10]), chunk("id3 ", tag));
        WavMeta.Meta m = WavMeta.read(src(file), true);
        assertEquals("Tên ID3", m.title);
        assertArrayEquals(new byte[]{(byte) 0xff, (byte) 0xd8, 7}, m.picture);
        assertNull(WavMeta.read(src(file), false).picture);
    }

    @Test public void brokenOrForeignFilesDoNotThrow() throws Exception {
        assertNull(WavMeta.read(src(a("fLaC0000000000000000")), false));
        byte[] bad = wav(cat(a("LIST"), le(0x7fffffff, 4), a("INFO")));
        assertEquals("", WavMeta.read(src(bad), true).title);
        byte[] badTag = wav(chunk("id3 ", cat(a("ID3"), new byte[]{3, 0, 0, 0, 0, 0, 40}, a("APIC"), be(1000), new byte[20])));
        assertNull(WavMeta.read(src(badTag), true).picture);
    }
}
