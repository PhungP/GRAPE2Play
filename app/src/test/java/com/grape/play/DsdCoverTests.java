package com.grape.play;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import java.io.ByteArrayOutputStream;
import org.junit.Test;

/** Ảnh bìa nhúng (ID3 APIC) của file DSF và DFF. */
public class DsdCoverTests {
    private static final byte[] IMG = {(byte) 0xff, (byte) 0xd8, 1, 2, 3, 0, 4};

    private static byte[] id3WithCover() throws Exception {
        ByteArrayOutputStream f = new ByteArrayOutputStream();
        f.write(0); f.write("image/jpeg".getBytes("ISO-8859-1")); f.write(0); f.write(3); f.write(0); f.write(IMG);
        byte[] body = f.toByteArray();
        ByteArrayOutputStream t = new ByteArrayOutputStream();
        t.write("ID3".getBytes("ISO-8859-1")); t.write(3); t.write(0); t.write(0);
        int n = 10 + body.length;
        t.write(0); t.write(0); t.write(n >> 7); t.write(n & 0x7f);
        t.write("APIC".getBytes("ISO-8859-1")); t.write(0); t.write(0); t.write(0); t.write(body.length); t.write(0); t.write(0);
        t.write(body);
        return t.toByteArray();
    }

    private static byte[] join(byte[] a, byte[] b) {
        byte[] r = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    @Test public void dsfCover() throws Exception {
        byte[] audio = DsdPcmTests.dsf(0, 1000, 1);
        byte[] f = join(audio, id3WithCover());
        DsdPcmTests.le64(f, 20, audio.length);
        assertArrayEquals(IMG, DsdPcm.readPicture(FlacPcmTests.mem(f)));
    }

    @Test public void dsfWithoutTagHasNoCover() throws Exception {
        assertNull(DsdPcm.readPicture(FlacPcmTests.mem(DsdPcmTests.dsf(0, 1000, 1))));
    }

    @Test public void dffCoverAfterSoundData() throws Exception {
        byte[] tag = id3WithCover();
        byte[] head = new byte[16 + 12 + 8 + 12];
        DsdPcmTests.put(head, 0, "FRM8"); DsdPcmTests.put(head, 12, "DSD ");
        DsdPcmTests.put(head, 16, "DSD "); head[16 + 11] = 8;   // khối âm thanh 8 byte
        DsdPcmTests.put(head, 36, "ID3 "); head[36 + 11] = (byte) tag.length;
        assertArrayEquals(IMG, DsdPcm.readPicture(FlacPcmTests.mem(join(head, tag))));
    }
}
