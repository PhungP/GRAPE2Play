package com.grape.play;

import static com.grape.play.MixerPlan.*;
import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Test LOGIC thuần của Android USB Bit-perfect (MixerPlan). Không gọi Android thật: không chứng minh hành vi HAL/DAC. */
public class MixerPlanTests {
    private static final List<Attr> USB_16_24 = Arrays.asList(
        new Attr(44100, MASK_STEREO, ENC_16, true), new Attr(48000, MASK_STEREO, ENC_16, true), new Attr(96000, MASK_STEREO, ENC_16, true),
        new Attr(96000, MASK_STEREO, ENC_24, true), new Attr(96000, MASK_STEREO, ENC_FLOAT, false));

    private static Snap snap(int sdk, boolean usb, boolean sup, boolean on) {
        Snap s = new Snap(); s.sdk = sdk; s.usbPresent = usb; s.supported = sup; s.enabled = on; return s;
    }

    @Test public void belowApi34() { assertEquals(Headline.API_UNAVAILABLE, headline(snap(33, true, true, true))); assertFalse(modeActive(true, 33, true, true)); }
    @Test public void noUsb() { assertEquals(Headline.NO_USB_ROUTE, headline(snap(34, false, true, true))); assertFalse(modeActive(true, 34, false, true)); }
    @Test public void api34ButNotSupported() { assertEquals(Headline.NOT_SUPPORTED, headline(snap(34, true, false, true))); assertFalse(modeActive(true, 34, true, false)); }
    @Test public void supportedButOffKeepsAndroidOutput() { assertEquals(Headline.OFF, headline(snap(34, true, true, false))); assertFalse(modeActive(false, 34, true, true)); }
    @Test public void waitingForFormat() { assertEquals(Headline.WAITING_FORMAT, headline(snap(34, true, true, true))); }

    @Test public void formatIncompatibleNeverRequests() {
        Snap s = snap(34, true, true, true); s.hasFormat = true; s.formatOk = false; s.requested = true; s.requestOk = true; s.confirmedByAndroid = true;
        assertEquals(Headline.FORMAT_INCOMPATIBLE, headline(s));
    }
    @Test public void rejectedIsNotAccepted() {
        Snap s = snap(34, true, true, true); s.hasFormat = true; s.formatOk = true; s.requested = true; s.requestOk = false;
        assertEquals(Headline.REQUEST_REJECTED, headline(s));
        s.requested = false; assertEquals(Headline.REQUEST_REJECTED, headline(s));
    }
    @Test public void acceptedIsNeverVerified() {
        Snap s = snap(34, true, true, true); s.hasFormat = true; s.formatOk = true; s.requested = true; s.requestOk = true; s.confirmedByAndroid = true;
        assertEquals(Headline.ACCEPTED_NOT_VERIFIED, headline(s));
        s.confirmedByAndroid = false; assertEquals(Headline.REQUESTED_UNCONFIRMED, headline(s));
        for (Headline h : Headline.values()) assertFalse("không có trạng thái Verified", h.name().contains("VERIFIED") && !h.name().contains("NOT_VERIFIED"));
    }

    @Test public void dspBypassOnlyWhenActive() {
        assertTrue(modeActive(true, 34, true, true));
        assertFalse(modeActive(true, 34, true, false));
        assertFalse(modeActive(false, 34, true, true));
        assertFalse(modeActive(true, 30, true, true));
    }

    @Test public void sinkOutputEncodingMatchesMedia3() {
        // Media3 1.3.1 DefaultAudioSink: không float → mọi PCM về 16-bit; float → 24/32/float thành float, 16-bit vẫn 16-bit
        assertEquals(ENC_16, sinkOutputEncoding(ENC_16, false)); assertEquals(ENC_16, sinkOutputEncoding(ENC_24, false));
        assertEquals(ENC_16, sinkOutputEncoding(ENC_32, false)); assertEquals(ENC_16, sinkOutputEncoding(ENC_FLOAT, false));
        assertEquals(ENC_16, sinkOutputEncoding(ENC_16, true)); assertEquals(ENC_FLOAT, sinkOutputEncoding(ENC_24, true));
        assertEquals(ENC_FLOAT, sinkOutputEncoding(ENC_32, true)); assertEquals(ENC_FLOAT, sinkOutputEncoding(ENC_FLOAT, true));
    }

    @Test public void sampleValuePreservation() {
        assertTrue(sampleValuesPreserved(ENC_16, ENC_16));
        assertTrue(sampleValuesPreserved(ENC_24, ENC_FLOAT));
        assertFalse(sampleValuesPreserved(ENC_24, ENC_16));
        assertFalse(sampleValuesPreserved(ENC_32, ENC_16));
        assertFalse(sampleValuesPreserved(ENC_32, ENC_FLOAT));
    }

    /** Chứng minh số học: 24-bit → float32 (nhân 2^-31 trên số 32-bit đã dịch 8) là chính xác cho mọi mẫu thử, 32-bit thì không. */
    @Test public void int24ToFloatExactButInt32Not() {
        int[] s24 = {0, 1, -1, 8388607, -8388608, 4194305, -123457, 5592405};
        for (int v : s24) { float f = (float) ((v << 8) * (1.0 / 2147483648.0)); assertEquals(v, Math.round(f * 8388608.0), 0); assertEquals(v / 8388608.0, f, 0.0); }
        int v32 = 0x40000001; float f = (float) (v32 * (1.0 / 2147483648.0)); assertNotEquals((double) v32 / 2147483648.0, (double) f, 0.0);
    }

    @Test public void pickRequiresExactBitPerfectMatch() {
        assertNotNull(pick(USB_16_24, 44100, MASK_STEREO, ENC_16));
        assertNull("sai tần số", pick(USB_16_24, 192000, MASK_STEREO, ENC_16));
        assertNull("float có nhưng KHÔNG phải BIT_PERFECT", pick(USB_16_24, 96000, MASK_STEREO, ENC_FLOAT));
        // nguồn 24-bit, Hi-res tắt → sink xuất 16-bit: attr 16-bit khớp (yêu cầu được gửi) nhưng mẫu KHÔNG nguyên vẹn (cắt 24→16), UI phải nói rõ
        int out = sinkOutputEncoding(ENC_24, false);
        assertNotNull(pick(USB_16_24, 96000, MASK_STEREO, out)); assertFalse(sampleValuesPreserved(ENC_24, out));
        // attr 24-bit packed của thiết bị không bao giờ được chọn: DefaultAudioSink 1.3.1 không xuất 24-bit packed
        assertNotEquals(ENC_24, sinkOutputEncoding(ENC_24, true)); assertNotEquals(ENC_24, sinkOutputEncoding(ENC_24, false));
        assertNull(pick(USB_16_24, 44100, MASK_MONO, ENC_16));
        assertNull(pick(Collections.emptyList(), 44100, MASK_STEREO, ENC_16));
        assertNull(pick(null, 44100, MASK_STEREO, ENC_16));
    }

    @Test public void sampleRateSwitchingReselects() {
        int[] rates = {44100, 48000, 96000, 192000};
        boolean[] expect = {true, true, true, false};
        for (int i = 0; i < rates.length; i++) assertEquals(expect[i], pick(USB_16_24, rates[i], MASK_STEREO, ENC_16) != null);
    }

    @Test public void channelMasks() { assertEquals(MASK_MONO, channelMask(1)); assertEquals(MASK_STEREO, channelMask(2)); assertEquals(0, channelMask(6)); }
    @Test public void anyBitPerfect() {
        assertTrue(MixerPlan.anyBitPerfect(USB_16_24));
        assertFalse(MixerPlan.anyBitPerfect(Arrays.asList(new Attr(48000, MASK_STEREO, ENC_16, false))));
        assertFalse(MixerPlan.anyBitPerfect(null));
    }
}
