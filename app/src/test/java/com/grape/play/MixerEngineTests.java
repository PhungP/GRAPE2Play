package com.grape.play;

import static com.grape.play.MixerPlan.*;
import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Test bộ quyết định USB Bit-perfect bằng Platform GIẢ (không phải Android/DAC thật): chỉ chứng minh logic quản lý trạng thái. */
public class MixerEngineTests {
    static final List<Attr> BP = Arrays.asList(new Attr(44100, MASK_STEREO, ENC_16, true), new Attr(48000, MASK_STEREO, ENC_16, true), new Attr(96000, MASK_STEREO, ENC_16, true));
    static final List<Attr> BP_FLOAT = Arrays.asList(new Attr(96000, MASK_STEREO, ENC_16, true), new Attr(96000, MASK_STEREO, ENC_FLOAT, true));

    static final class Fake implements Platform {
        final List<Attr> calls = new ArrayList<>(); boolean ok = true, confirm = true, boom; Attr cur;
        public boolean[] set(Attr a) { calls.add(a); if (boom) throw new IllegalStateException("fake"); cur = ok && confirm ? a : null; return new boolean[]{ok, ok && confirm}; }
        public Attr current() { return cur; }
    }

    static Env env(List<Attr> attrs, int rate, int enc) {
        Env e = new Env(); e.sdk = 34; e.enabled = true; e.apply = true; e.usbConnected = true; e.targetPresent = true; e.routed = true;
        e.deviceId = "7"; e.attrs = attrs; e.hasSink = true; e.rate = rate; e.channels = 2; e.inputEnc = enc; return e;
    }

    @Test public void belowApi34DoesNothing() {
        Env e = env(BP, 44100, ENC_16); e.sdk = 33; Fake f = new Fake(); Outcome o = evaluate(e, new Session(), f);
        assertEquals(Headline.API_UNAVAILABLE, o.headline); assertTrue(f.calls.isEmpty()); assertFalse(o.dspBypass);
    }
    @Test public void api34NotSupportedLeavesAndroidOutput() {
        Env e = env(Arrays.asList(new Attr(44100, MASK_STEREO, ENC_16, false)), 44100, ENC_16); Fake f = new Fake(); Outcome o = evaluate(e, new Session(), f);
        assertEquals(Headline.NOT_SUPPORTED, o.headline); assertTrue(f.calls.isEmpty()); assertFalse("DSP không bị bypass khi không hỗ trợ", o.dspBypass);
    }
    @Test public void noUsbDevice() {
        Env e = env(BP, 44100, ENC_16); e.targetPresent = false; e.usbConnected = false; Fake f = new Fake(); Outcome o = evaluate(e, new Session(), f);
        assertEquals(Headline.NO_USB_ROUTE, o.headline); assertTrue(f.calls.isEmpty()); assertFalse(o.dspBypass);
    }
    @Test public void offByDefaultNeverCallsAndroid() {
        Env e = env(BP, 44100, ENC_16); e.enabled = false; Fake f = new Fake(); Outcome o = evaluate(e, new Session(), f);
        assertEquals(Headline.OFF, o.headline); assertTrue(f.calls.isEmpty()); assertFalse(o.dspBypass);
    }
    @Test public void acceptedIsNotVerifiedAndBypassesDsp() {
        Fake f = new Fake(); Outcome o = evaluate(env(BP, 44100, ENC_16), new Session(), f);
        assertEquals(Headline.ACCEPTED_NOT_VERIFIED, o.headline); assertTrue(o.dspBypass); assertEquals(1, f.calls.size()); assertTrue(o.requestSent);
    }
    @Test public void requestIsSentOncePerFormatAndResentOnRateSwitch() {
        Fake f = new Fake(); Session ss = new Session();
        evaluate(env(BP, 44100, ENC_16), ss, f); evaluate(env(BP, 44100, ENC_16), ss, f);
        assertEquals("cùng định dạng: không gửi lặp", 1, f.calls.size());
        evaluate(env(BP, 48000, ENC_16), ss, f); assertEquals("đổi tần số: gửi lại", 2, f.calls.size()); assertEquals(48000, f.calls.get(1).rate);
        Outcome o = evaluate(env(BP, 192000, ENC_16), ss, f);
        assertEquals("tần số không có trong thiết bị: không gửi", 2, f.calls.size()); assertEquals(Headline.FORMAT_INCOMPATIBLE, o.headline);
    }
    @Test public void detachThenReattachResendsRequest() {
        Fake f = new Fake(); Session ss = new Session();
        evaluate(env(BP, 44100, ENC_16), ss, f);
        Env gone = env(BP, 44100, ENC_16); gone.targetPresent = false; gone.usbConnected = false;
        assertEquals(Headline.NO_USB_ROUTE, evaluate(gone, ss, f).headline);
        ss.reset();                                         // UsbBitPerfect.onDevicesChanged()
        Env back = env(BP, 44100, ENC_16); back.deviceId = "9";
        Outcome o = evaluate(back, ss, f);
        assertEquals(2, f.calls.size()); assertEquals(Headline.ACCEPTED_NOT_VERIFIED, o.headline);
    }
    @Test public void rejectedKeepsPlayingAndRetriesNextTime() {
        Fake f = new Fake(); f.ok = false; Session ss = new Session();
        Outcome o = evaluate(env(BP, 44100, ENC_16), ss, f);
        assertEquals(Headline.REQUEST_REJECTED, o.headline); assertFalse(ss.lastConfirmed);
        evaluate(env(BP, 44100, ENC_16), ss, f); assertEquals("chưa xác nhận → thử lại", 2, f.calls.size());
        f.ok = true; assertEquals(Headline.ACCEPTED_NOT_VERIFIED, evaluate(env(BP, 44100, ENC_16), ss, f).headline);
    }
    @Test public void androidExceptionIsContained() {
        Fake f = new Fake(); f.boom = true;
        Outcome o = evaluate(env(BP, 44100, ENC_16), new Session(), f);
        assertEquals(Headline.REQUEST_REJECTED, o.headline); assertFalse(o.detail.isEmpty());
    }
    @Test public void notConfirmedOnReadback() {
        Fake f = new Fake(); f.confirm = false;
        assertEquals(Headline.REQUESTED_UNCONFIRMED, evaluate(env(BP, 44100, ENC_16), new Session(), f).headline);
    }
    @Test public void listenerReadBackWithoutSending() {
        Fake f = new Fake(); Session ss = new Session(); evaluate(env(BP, 44100, ENC_16), ss, f); f.calls.clear();
        Env e = env(BP, 44100, ENC_16); e.apply = false;
        assertEquals(Headline.ACCEPTED_NOT_VERIFIED, evaluate(e, ss, f).headline);
        f.cur = null;                                        // Android đã bỏ yêu cầu (vd. app khác đổi)
        assertEquals(Headline.REQUESTED_UNCONFIRMED, evaluate(e, ss, f).headline); assertTrue("đọc lại không gửi", f.calls.isEmpty());
    }
    @Test public void pcm16() { Outcome o = evaluate(env(BP, 44100, ENC_16), new Session(), new Fake()); assertEquals(Headline.ACCEPTED_NOT_VERIFIED, o.headline); assertTrue(o.sourceNote.contains("giữ nguyên")); }
    @Test public void pcm24HiresOffIsTruncatedTo16AndSaysSo() {
        Outcome o = evaluate(env(BP, 96000, ENC_24), new Session(), new Fake());
        assertTrue(o.wanted.startsWith("16-bit")); assertTrue(o.sourceNote.contains("không giữ nguyên"));
    }
    @Test public void pcm24HiresOnNeedsFloatBitPerfect() {
        Env e = env(BP, 96000, ENC_24); e.hires = true; Fake f = new Fake(); Outcome o = evaluate(e, new Session(), f);
        assertEquals("thiết bị không có float BIT_PERFECT", Headline.FORMAT_INCOMPATIBLE, o.headline); assertTrue(f.calls.isEmpty());
        e = env(BP_FLOAT, 96000, ENC_24); e.hires = true; o = evaluate(e, new Session(), f);
        assertEquals(Headline.ACCEPTED_NOT_VERIFIED, o.headline); assertTrue(o.wanted.startsWith("float32")); assertTrue(o.sourceNote.contains("giữ nguyên"));
    }
    @Test public void pcm32HiresFloatIsNotLossless() {
        Env e = env(BP_FLOAT, 96000, ENC_32); e.hires = true; Outcome o = evaluate(e, new Session(), new Fake());
        assertTrue(o.sourceNote.contains("không giữ nguyên"));
    }
    @Test public void unsupportedChannelCountIsIncompatible() {
        Env e = env(BP, 44100, ENC_16); e.channels = 6; Fake f = new Fake();
        assertEquals(Headline.FORMAT_INCOMPATIBLE, evaluate(e, new Session(), f).headline); assertTrue(f.calls.isEmpty());
    }
    @Test public void waitingForFirstTrack() {
        Env e = env(BP, 44100, ENC_16); e.hasSink = false; Fake f = new Fake(); Outcome o = evaluate(e, new Session(), f);
        assertEquals(Headline.WAITING_FORMAT, o.headline); assertTrue(f.calls.isEmpty()); assertTrue("đã bật: DSP bypass ngay", o.dspBypass);
    }
    @Test public void neverClaimsVerifiedAnywhere() {
        Fake f = new Fake();
        for (int sdk : new int[]{26, 33, 34, 35}) for (boolean on : new boolean[]{false, true}) for (int enc : new int[]{ENC_16, ENC_24, ENC_32, ENC_FLOAT}) {
            Env e = env(BP_FLOAT, 96000, enc); e.sdk = sdk; e.enabled = on; Outcome o = evaluate(e, new Session(), f);
            assertTrue(o.headline == Headline.ACCEPTED_NOT_VERIFIED || !o.headline.name().equals("VERIFIED"));
        }
    }

    // ---- UsbDiagnostic
    @Test public void diagnosticHardwareAlwaysNotVerified() {
        UsbDiagnostic d = new UsbDiagnostic();
        d.put(UsbDiagnostic.SEC_HARDWARE, "status", "VERIFIED");           // thử ghi đè: bị bỏ qua
        assertFalse(d.hardwareVerified());
        assertEquals(UsbDiagnostic.HW_NOT_VERIFIED, d.get(UsbDiagnostic.SEC_HARDWARE, "status"));
        assertTrue(d.toText().contains("NOT VERIFIED")); assertTrue(d.toJson().contains("\"hardware_verified\": false"));
    }
    @Test public void diagnosticFourLevelsAreDistinctSections() {
        UsbDiagnostic d = new UsbDiagnostic().put(UsbDiagnostic.SEC_SOURCE, "bits", "24").put(UsbDiagnostic.SEC_REQUESTED, "x", "1").put(UsbDiagnostic.SEC_ANDROID, "y", "2");
        String t = d.toText();
        int a = t.indexOf(UsbDiagnostic.SEC_SOURCE), b = t.indexOf(UsbDiagnostic.SEC_REQUESTED), c = t.indexOf(UsbDiagnostic.SEC_ANDROID), h = t.indexOf(UsbDiagnostic.SEC_HARDWARE);
        assertTrue(a >= 0 && b > a && c > b && h > c);
    }
    @Test public void diagnosticJsonEscapes() {
        UsbDiagnostic d = new UsbDiagnostic().put("s", "k\"1", "a\\b\n\"c\"\t\u0001").error("lỗi \"x\"\nline2");
        String j = d.toJson();
        assertTrue(j.contains("\"k\\\"1\": \"a\\\\b\\n\\\"c\\\"\\t\\u0001\"")); assertTrue(j.contains("\"lỗi \\\"x\\\"\\nline2\""));
        assertFalse(j.contains("\u0001"));
    }
    @Test public void diagnosticErrorsAreBounded() {
        UsbDiagnostic d = new UsbDiagnostic(); for (int i = 0; i < 100; i++) d.error("e" + i);
        assertEquals(40, d.errors().size()); d.error(""); d.error(null); assertEquals(40, d.errors().size());
        assertTrue(new UsbDiagnostic().toText().contains("(none recorded)"));
    }
}
