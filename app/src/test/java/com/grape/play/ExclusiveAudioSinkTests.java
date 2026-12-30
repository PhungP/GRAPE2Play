package com.grape.play;

import static org.junit.Assert.*;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.exoplayer.audio.AudioSink;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import kotlin.Unit;
import org.junit.Before;
import org.junit.Test;

/** P2.2: hợp đồng của ExclusiveAudioSink với writer giả (không USB, không Android) — chạy trên JVM. */
public class ExclusiveAudioSinkTests {
    /** Writer giả: ring dung lượng cố định; "drain(n)" mô phỏng URB đã phát n khung. */
    static final class FakeWriter implements IsoWriter {
        final int cap, fbytes; final List<String> ops = new ArrayList<>(); long accepted, played; boolean hold = true, expectSilence, closed; String err = ""; Long flushBase; int flushes;
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        FakeWriter(int cap, int fbytes) { this.cap = cap; this.fbytes = fbytes; }
        public int write(ByteBuffer src, int frames) {
            if (!err.isEmpty()) return -1;
            int n = (int) Math.min(frames, cap - (accepted - played)); if (n <= 0) return 0;
            byte[] b = new byte[n * fbytes]; ByteBuffer d = src.duplicate(); d.get(b); bytes.write(b, 0, b.length); accepted += n; return n;
        }
        public boolean requestFlushAndWait(long base) { ops.add("flush"); flushBase = base; flushes++; accepted = 0; played = 0; bytes.reset(); return true; }
        public long positionFrames() { return played; }
        public void setHold(boolean h) { hold = h; ops.add(h ? "hold" : "release"); }
        public boolean heldSilent() { return hold; }
        public void setExpectSilence(boolean v) { expectSilence = v; }
        public String error() { return err; }
        public String stats() { return "fake"; }
        public String close() { closed = true; return "closed"; }
        void drain(long n) { played = Math.min(accepted, played + n); }
    }

    final List<String> fb = new ArrayList<>();           // các lệnh tới AudioSink dự phòng
    PlaybackParameters speed = PlaybackParameters.DEFAULT;
    String why = null;                                   // null = cho phép
    final List<Integer> opened = new ArrayList<>(); final List<Integer> openedBps = new ArrayList<>();
    final List<FakeWriter> writers = new ArrayList<>();
    int writerCap = 1000; boolean failOpen = false;
    AudioSink fallback; ExclusiveAudioSink sink;
    final List<String> paths = new ArrayList<>();         // lý do đi đường thường sau mỗi lần chọn (null = độc quyền)

    @Before public void setUp() {
        fallback = (AudioSink) Proxy.newProxyInstance(AudioSink.class.getClassLoader(), new Class[] {AudioSink.class}, (p, m, a) -> {
            fb.add(m.getName());
            if (m.getName().equals("setPlaybackParameters")) { speed = (PlaybackParameters) a[0]; return null; }
            if (m.getName().equals("getPlaybackParameters")) return speed;
            Class<?> r = m.getReturnType();
            if (r == boolean.class) return false; if (r == int.class) return 0; if (r == long.class) return 0L;
            return null;
        });
        sink = new ExclusiveAudioSink(fallback, () -> why, (rate, bps) -> {
            if (failOpen) return null; opened.add(rate); openedBps.add(bps); FakeWriter w = new FakeWriter(writerCap, 2 * bps); writers.add(w); return w;
        }, s -> Unit.INSTANCE, w -> { paths.add(w); return Unit.INSTANCE; });
    }

    static Format fmt(int enc, int ch, int rate) {
        return new Format.Builder().setSampleMimeType("audio/raw").setPcmEncoding(enc).setChannelCount(ch).setSampleRate(rate).build();
    }
    static Format pcm16(int rate) { return fmt(C.ENCODING_PCM_16BIT, 2, rate); }
    static ByteBuffer frames(int from, int n) { ByteBuffer b = ByteBuffer.allocate(n * 4); for (int i = 0; i < n; i++) b.putInt(from + i); b.flip(); return b; }
    FakeWriter w0() { return writers.get(0); }
    boolean fbHas(String m) { return fb.contains(m); }

    @Test public void usesExclusiveFor16bit44k48k() throws Exception {
        sink.play(); sink.configure(pcm16(44100), 0, null);
        assertEquals(List.of(44100), opened); assertFalse(fbHas("configure"));
        sink.configure(pcm16(44100), 0, null); assertEquals("cùng định dạng giữ phiên", 1, opened.size());
    }

    @Test public void fallsBackForUnsupportedFormats() throws Exception {
        sink.configure(fmt(C.ENCODING_PCM_FLOAT, 2, 44100), 0, null); sink.configure(pcm16(192000), 0, null);
        sink.configure(fmt(C.ENCODING_PCM_16BIT, 1, 44100), 0, null); sink.configure(pcm16(88200), 0, null);
        assertTrue("không mở phiên USB cho định dạng chưa hỗ trợ", opened.isEmpty());
        int n = 0; for (String s : fb) if (s.equals("configure")) n++; assertEquals(4, n);
        why = "cờ tắt"; sink.configure(pcm16(44100), 0, null); assertTrue(opened.isEmpty());
    }

    @Test public void fallsBackWhenSpeedChangedOrOpenFails() throws Exception {
        speed = new PlaybackParameters(1.5f); sink.configure(pcm16(44100), 0, null); assertTrue(opened.isEmpty());
        speed = PlaybackParameters.DEFAULT; failOpen = true; fb.clear(); sink.play(); sink.configure(pcm16(48000), 0, null);
        assertTrue("mở lỗi -> AudioTrack", fbHas("configure"));
    }

    @Test public void handleBufferKeepsOrderAndHandlesPartialAcceptance() throws Exception {
        writerCap = 100; sink.configure(pcm16(44100), 0, null); sink.play();
        ByteBuffer in = frames(0, 250); ByteBuffer copy = in.duplicate(); int guard = 0;
        while (!sink.handleBuffer(in, 1000, 1)) { assertTrue(in.position() % 4 == 0); w0().drain(60); if (++guard > 50) fail("không tiến triển"); }
        assertFalse(in.hasRemaining());
        byte[] got = w0().bytes.toByteArray(), exp = new byte[250 * 4]; copy.get(exp);
        // flush làm reset; ở đây không flush nên toàn bộ byte phải khớp theo thứ tự
        assertArrayEquals("không mất/trùng/đảo khung", exp, got);
    }

    @Test public void oddTrailingBytesAreDropped() throws Exception {
        sink.play(); sink.configure(pcm16(44100), 0, null); ByteBuffer b = ByteBuffer.allocate(6); b.putInt(7); b.putShort((short) 9); b.flip();
        assertTrue(sink.handleBuffer(b, 0, 1)); assertEquals(1, w0().accepted);
    }

    @Test public void positionUsesPlayedFramesAndSegments() throws Exception {
        writerCap = 5000; sink.configure(pcm16(44100), 0, null); sink.play();
        assertEquals("chưa có dữ liệu", AudioSink.CURRENT_POSITION_NOT_SET, sink.getCurrentPositionUs(false));
        assertTrue(sink.handleBuffer(frames(0, 1000), 2_000_000L, 1));
        assertEquals("chưa phát khung nào = đúng mốc bắt đầu", 2_000_000L, sink.getCurrentPositionUs(false));
        w0().drain(441); assertEquals(2_010_000L, sink.getCurrentPositionUs(false));
        sink.handleDiscontinuity(); assertTrue(sink.handleBuffer(frames(0, 1000), 9_000_000L, 1));
        w0().drain(441); assertEquals("đã sang đoạn 2 chưa: khung 882 < 1000", 2_020_000L, sink.getCurrentPositionUs(false));
        w0().drain(1000); assertEquals("khung 1882: 882 khung trong đoạn 2", 9_000_000L + 882L * 1_000_000L / 44100, sink.getCurrentPositionUs(false));
    }

    @Test public void pausePlayControlsHold() throws Exception {
        sink.configure(pcm16(48000), 0, null); sink.play(); assertTrue("chưa có dữ liệu: còn giữ", w0().hold);
        sink.handleBuffer(frames(0, 50), 0, 1); assertFalse(w0().hold);
        sink.pause(); assertTrue(w0().hold); assertFalse("không đụng AudioTrack khi đang độc quyền", fbHas("play") || fbHas("pause"));
    }

    @Test public void flushResetsEverything() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.play(); sink.handleBuffer(frames(0, 500), 5_000_000L, 1); assertTrue(sink.hasPendingData());
        sink.flush(); assertEquals(Long.valueOf(0), w0().flushBase); assertFalse(sink.hasPendingData());
        assertEquals(AudioSink.CURRENT_POSITION_NOT_SET, sink.getCurrentPositionUs(false));
        sink.handleBuffer(frames(0, 100), 100L, 1); assertEquals(100L, sink.getCurrentPositionUs(false));
    }

    @Test public void endOfStreamSemantics() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.play(); sink.handleBuffer(frames(0, 300), 0, 1);
        sink.playToEndOfStream(); assertTrue(w0().expectSilence); assertFalse("còn dữ liệu chưa phát", sink.isEnded());
        w0().drain(300); assertTrue(sink.isEnded()); assertFalse(sink.hasPendingData());
        sink.handleBuffer(frames(0, 10), 0, 1); assertFalse("có dữ liệu mới -> hết im lặng chủ ý", w0().expectSilence); assertFalse(sink.isEnded());
    }

    @Test public void formatChangeWaitsForOldDataThenReopens() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.play(); sink.handleBuffer(frames(0, 400), 0, 1);
        sink.configure(pcm16(48000), 0, null); assertEquals("chưa mở phiên mới khi còn dữ liệu cũ", 1, opened.size());
        assertFalse("phải đợi phát nốt dữ liệu cũ", sink.handleBuffer(frames(0, 50), 0, 1));
        w0().drain(400); assertTrue(sink.handleBuffer(frames(0, 50), 0, 1));
        assertEquals(List.of(44100, 48000), opened); assertTrue(w0().closed); assertEquals(50, writers.get(1).accepted);
    }

    @Test public void idleSwitchToFallbackClosesWriter() throws Exception {
        sink.play(); sink.configure(pcm16(44100), 0, null); sink.configure(fmt(C.ENCODING_PCM_24BIT, 2, 176400), 0, null);
        assertTrue(w0().closed); assertTrue(fbHas("configure"));
    }

    @Test public void reportsNormalPathForDsdRateAndOpenFailure() throws Exception {
        sink.play(); sink.configure(pcm16(44100), 0, null);
        assertNull(paths.get(paths.size() - 1));
        sink.configure(fmt(C.ENCODING_PCM_24BIT, 2, 176400), 0, null);   // DSD chuyển sang PCM
        assertNotNull(paths.get(paths.size() - 1));
        sink.configure(pcm16(44100), 0, null);
        assertNull(paths.get(paths.size() - 1));
        failOpen = true; sink.configure(pcm16(48000), 0, null);
        assertNotNull(paths.get(paths.size() - 1));
    }

    @Test public void resetAndReleaseCloseWriter() throws Exception {
        sink.play(); sink.configure(pcm16(44100), 0, null); sink.reset(); assertTrue(w0().closed); assertTrue(fbHas("reset"));
        sink.play(); sink.configure(pcm16(44100), 0, null); sink.release(); assertTrue(writers.get(1).closed); assertTrue(fbHas("release"));
    }

    @Test public void writerErrorBecomesWriteException() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.play(); w0().err = "thiết bị bị rút";
        try { sink.handleBuffer(frames(0, 10), 0, 1); fail("phải ném WriteException"); } catch (AudioSink.WriteException e) { assertFalse(e.isRecoverable); }
    }

    @Test public void fallbackPathPassesThrough() throws Exception {
        why = "cờ tắt"; sink.configure(pcm16(44100), 0, null); sink.play(); sink.pause(); sink.handleBuffer(frames(0, 4), 0, 1); sink.playToEndOfStream(); sink.flush();
        for (String m : List.of("configure", "play", "pause", "handleBuffer", "playToEndOfStream", "flush")) assertTrue(m, fbHas(m));
        assertTrue(opened.isEmpty());
    }

    static Format pcm24(int rate) { return fmt(C.ENCODING_PCM_24BIT, 2, rate); }

    @Test public void stays_heldUntilFirstDataAfterOpenAndFlush() throws Exception {
        sink.play(); sink.configure(pcm16(44100), 0, null);
        assertTrue(w0().hold);
        assertTrue(sink.handleBuffer(frames(0, 50), 0, 1)); assertFalse(w0().hold);
        sink.flush(); assertTrue(w0().hold);
        assertTrue(sink.handleBuffer(frames(0, 50), 0, 1)); assertFalse(w0().hold);
    }

    @Test public void uses192kOnlyFor24bit() throws Exception {
        sink.play(); sink.configure(pcm24(192000), 0, null);
        assertEquals(java.util.Collections.singletonList(192000), opened);
        assertEquals(java.util.Collections.singletonList(3), openedBps);
    }

    @Test public void uses24bitAnd96k() throws Exception {
        sink.play(); sink.configure(pcm24(96000), 0, null);
        assertEquals(List.of(96000), opened); assertEquals(List.of(3), openedBps); assertFalse(fbHas("configure"));
        sink.configure(pcm24(96000), 0, null); assertEquals("cùng định dạng giữ phiên", 1, opened.size());
    }

    @Test public void frameSizeFollowsBitDepth() throws Exception {
        writerCap = 5000; sink.configure(pcm24(44100), 0, null); sink.play();
        ByteBuffer b = ByteBuffer.allocate(6 * 10 + 4); for (int i = 0; i < b.capacity(); i++) b.put((byte) i); b.flip();
        assertTrue(sink.handleBuffer(b, 0, 1)); assertEquals("10 khung 24-bit, 4 byte lẻ bị bỏ", 10, w0().accepted);
        assertEquals(60, w0().bytes.size()); w0().drain(441 > 10 ? 10 : 10);
        assertEquals("vị trí tính theo khung, không theo byte", 10L * 1_000_000L / 44100, sink.getCurrentPositionUs(false));
    }

    @Test public void bitDepthChangeReopensWithNewFrameSize() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.play(); sink.handleBuffer(frames(0, 100), 0, 1);
        sink.configure(pcm24(44100), 0, null); assertEquals("còn dữ liệu cũ: chưa mở", 1, opened.size());
        w0().drain(100); ByteBuffer b = ByteBuffer.allocate(60); assertTrue(sink.handleBuffer(b, 0, 1));
        assertEquals(List.of(44100, 44100), opened); assertEquals(List.of(2, 3), openedBps); assertTrue(w0().closed); assertEquals(10, writers.get(1).accepted);
    }

    @Test public void flushFadesOutBeforeClearingAndRestoresHold() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.play(); sink.handleBuffer(frames(0, 50), 0, 1); w0().ops.clear();
        sink.flush(); assertEquals(List.of("hold", "flush"), w0().ops);
        sink.handleBuffer(frames(0, 50), 0, 1); assertEquals("có dữ liệu mới thì thả", List.of("hold", "flush", "release"), w0().ops);
        sink.pause(); w0().ops.clear(); sink.flush(); assertEquals("đang pause: vẫn giữ sau flush", List.of("hold", "flush"), w0().ops); assertTrue(w0().hold);
    }

    // ---- P2.2 mở chậm: chưa bấm phát thì KHÔNG mở phiên USB ----
    @Test public void configureWhilePausedDoesNotOpenUsb() throws Exception {
        sink.configure(pcm16(44100), 0, null);
        assertTrue("chưa bấm phát: không mở phiên", opened.isEmpty()); assertFalse("cũng không cấu hình AudioTrack", fbHas("configure"));
        assertTrue(sink.handleBuffer(frames(0, 300), 7_000_000L, 1));
        assertTrue("vẫn chưa mở khi chỉ đệm dữ liệu", opened.isEmpty());
        assertTrue("ExoPlayer thấy có dữ liệu -> vào READY được", sink.hasPendingData());
        assertEquals("vị trí đứng ở mốc bắt đầu", 7_000_000L, sink.getCurrentPositionUs(false));
        assertFalse("không đụng AudioTrack khi đang chờ", fbHas("play") || fbHas("pause") || fbHas("handleBuffer"));
    }

    @Test public void playOpensSessionAndDeliversBufferedDataInOrder() throws Exception {
        writerCap = 100000; sink.configure(pcm16(44100), 0, null);
        ByteBuffer a = frames(0, 300); ByteBuffer copy = a.duplicate(); assertTrue(sink.handleBuffer(a, 5_000_000L, 1));
        sink.play();
        assertEquals(List.of(44100), opened); assertFalse("mở xong thì thả giữ im lặng", w0().hold);
        byte[] exp = new byte[300 * 4]; copy.get(exp); assertArrayEquals("dữ liệu đệm vào writer đủ, đúng thứ tự", exp, w0().bytes.toByteArray());
        assertEquals("mốc vị trí được giữ", 5_000_000L, sink.getCurrentPositionUs(false));
        assertTrue(sink.handleBuffer(frames(300, 10), 0, 1)); assertEquals(310, w0().accepted);
        sink.pause(); sink.play(); assertEquals("pause/play sau đó KHÔNG mở lại phiên", 1, opened.size());
    }

    @Test public void bufferedDataBeyondWriterCapacityKeepsBackpressureAndOrder() throws Exception {
        writerCap = 100; sink.configure(pcm16(44100), 0, null);
        ByteBuffer a = frames(0, 250); ByteBuffer copy = a.duplicate(); assertTrue(sink.handleBuffer(a, 0, 1));
        sink.play(); assertEquals(100, w0().accepted);
        ByteBuffer b = frames(250, 50); int guard = 0;
        while (!sink.handleBuffer(b, 0, 1)) { w0().drain(80); if (++guard > 20) fail("không tiến triển"); }
        byte[] exp = new byte[300 * 4]; copy.get(exp, 0, 250 * 4); frames(250, 50).get(exp, 250 * 4, 50 * 4);
        assertArrayEquals(exp, w0().bytes.toByteArray());
    }

    @Test public void pausedHoldingBufferIsBoundedAndAppliesBackpressure() throws Exception {
        sink.configure(pcm16(44100), 0, null);
        ByteBuffer big = frames(0, 60000);
        assertFalse("đệm tạm tối đa 1 s (44100 khung): phần dư ExoPlayer phải giữ lại", sink.handleBuffer(big, 0, 1));
        assertEquals(60000 * 4 - 44100 * 4, big.remaining()); assertTrue(opened.isEmpty());
    }

    @Test public void flushWhileDeferredClearsHoldingAndNeverOpens() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.handleBuffer(frames(0, 200), 100L, 1);
        sink.flush(); assertFalse(sink.hasPendingData()); assertEquals(AudioSink.CURRENT_POSITION_NOT_SET, sink.getCurrentPositionUs(false));
        assertTrue(opened.isEmpty()); sink.handleBuffer(frames(0, 50), 900L, 1); assertEquals(900L, sink.getCurrentPositionUs(false));
        sink.play(); assertEquals(1, opened.size()); assertEquals(50, w0().accepted);
    }

    @Test public void openFailureAtPlayFallsBackToAudioTrack() throws Exception {
        failOpen = true; sink.configure(pcm16(44100), 0, null); sink.handleBuffer(frames(0, 10), 0, 1);
        sink.play(); assertTrue(fbHas("configure")); assertTrue(fbHas("play")); assertTrue(opened.isEmpty());
    }

    @Test public void formatChangeWhilePausedReplacesDeferredWithoutOpening() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.handleBuffer(frames(0, 20), 0, 1);
        sink.configure(pcm16(48000), 0, null); sink.handleBuffer(frames(0, 20), 0, 1);
        assertTrue(opened.isEmpty()); sink.play(); assertEquals(List.of(48000), opened);
    }

    @Test public void resetWhileDeferredNeverOpens() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.handleBuffer(frames(0, 20), 0, 1);
        sink.reset(); assertTrue(opened.isEmpty()); assertFalse(sink.hasPendingData()); sink.play(); assertTrue(opened.isEmpty());
    }

    @Test public void endOfStreamWhileDeferredWaitsUntilPlayedOut() throws Exception {
        sink.configure(pcm16(44100), 0, null); sink.handleBuffer(frames(0, 20), 0, 1);
        sink.playToEndOfStream(); assertFalse(sink.isEnded());
        sink.play(); assertTrue("kết thúc chủ ý được truyền cho writer", w0().expectSilence); assertFalse(sink.isEnded());
        w0().drain(20); assertTrue(sink.isEnded());
    }
}
