package com.grape.play;

import java.util.List;

/**
 * Logic thuần (có test) cho "Android USB Bit-perfect" (AudioManager mixer attributes, Android 14+).
 * KHÔNG dùng lớp Android: dữ liệu vào là số nguyên đã lấy từ AudioMixerAttributes/AudioFormat/Media3.
 * Mã hoá dùng cùng giá trị với android.media.AudioFormat và androidx.media3.common.C: 16-bit=2, 8-bit=3, float=4, 24-bit packed=21, 32-bit=22.
 *
 * Nguyên tắc trung thực: "Android chấp nhận yêu cầu" KHÔNG phải "bit-perfect đã được xác minh". Trạng thái cuối cùng của mọi trường hợp là
 * ACCEPTED_NOT_VERIFIED hoặc thấp hơn; không có đường nào trả về VERIFIED.
 */
public final class MixerPlan {
    private MixerPlan() {}

    public static final int ENC_16 = 2, ENC_8 = 3, ENC_FLOAT = 4, ENC_24 = 21, ENC_32 = 22;
    public static final int MASK_MONO = 4, MASK_STEREO = 12;      // CHANNEL_OUT_MONO / CHANNEL_OUT_STEREO
    public static final int SDK_MIN = 34;

    /** Một mixer attribute mà thiết bị công bố (đã lọc/ghi rõ có phải BIT_PERFECT không). */
    public static final class Attr {
        public final int rate, channelMask, encoding; public final boolean bitPerfect;
        public Attr(int rate, int channelMask, int encoding, boolean bitPerfect) { this.rate = rate; this.channelMask = channelMask; this.encoding = encoding; this.bitPerfect = bitPerfect; }
    }

    /** Định dạng mà DefaultAudioSink (Media3 1.3.1) thực sự đưa vào AudioTrack, tính từ định dạng PCM vào sink và cấu hình Hi-res (không suy từ tên). */
    public static int sinkOutputEncoding(int inputEnc, boolean floatOutputEnabled) {
        boolean high = inputEnc == ENC_24 || inputEnc == ENC_32 || inputEnc == ENC_FLOAT;      // Util.isEncodingHighResolutionPcm (LE)
        if (floatOutputEnabled && high) return ENC_FLOAT;
        return ENC_16;                                                                          // ToInt16PcmAudioProcessor: mọi PCM khác → 16-bit
    }

    public static int channelMask(int channels) { return channels == 1 ? MASK_MONO : channels == 2 ? MASK_STEREO : 0; }

    /** Giá trị mẫu có tới AudioTrack nguyên vẹn không (chỉ nói về bước chuyển của app/ExoPlayer; không nói về mixer/DAC). */
    public static boolean sampleValuesPreserved(int inputEnc, int outEnc) {
        if (inputEnc == outEnc) return true;
        if (inputEnc == ENC_24 && outEnc == ENC_FLOAT) return true;     // 24-bit int → float32: biểu diễn chính xác (mantissa 24-bit, hệ số 2^-31 nguyên)
        if (inputEnc == ENC_8 && outEnc == ENC_16) return true;
        return false;                                                   // 24/32→16 cắt bit; 32→float mất tối đa 8 bit thấp
    }

    /** Tìm attribute BIT_PERFECT khớp CHÍNH XÁC tần số, kênh, mã hoá của AudioTrack sắp tạo; không có → null (không đoán/không gần đúng). */
    public static Attr pick(List<Attr> supported, int rate, int channelMask, int enc) {
        if (supported == null) return null;
        for (Attr a : supported) if (a.bitPerfect && a.rate == rate && a.channelMask == channelMask && a.encoding == enc) return a;
        return null;
    }

    public static boolean anyBitPerfect(List<Attr> supported) {
        if (supported == null) return false;
        for (Attr a : supported) if (a.bitPerfect) return true;
        return false;
    }

    public enum Headline {
        API_UNAVAILABLE,        // Android < 14
        NO_USB_ROUTE,           // không có thiết bị USB audio (đã chọn/đang định tuyến)
        NOT_SUPPORTED,          // API có nhưng thiết bị/HAL không công bố BIT_PERFECT
        OFF,                    // hỗ trợ, người dùng chưa bật
        WAITING_FORMAT,         // đã bật, chưa có bài đang phát để biết định dạng
        FORMAT_INCOMPATIBLE,    // không có mixer attribute khớp định dạng đang phát
        REQUEST_REJECTED,       // Android trả false / lỗi
        REQUESTED_UNCONFIRMED,  // đã gọi, không đọc lại được xác nhận
        ACCEPTED_NOT_VERIFIED   // Android báo đã áp dụng; KHÔNG phải bằng chứng bit-perfect ở DAC
    }

    public static final class Snap {
        public int sdk; public boolean usbPresent, routedByAndroid, supported, enabled, hasFormat, formatOk;
        public boolean requested, requestOk, confirmedByAndroid;
    }

    public static Headline headline(Snap s) {
        if (s.sdk < SDK_MIN) return Headline.API_UNAVAILABLE;
        if (!s.usbPresent) return Headline.NO_USB_ROUTE;
        if (!s.supported) return Headline.NOT_SUPPORTED;
        if (!s.enabled) return Headline.OFF;
        if (!s.hasFormat) return Headline.WAITING_FORMAT;
        if (!s.formatOk) return Headline.FORMAT_INCOMPATIBLE;
        if (!s.requested || !s.requestOk) return Headline.REQUEST_REJECTED;
        return s.confirmedByAndroid ? Headline.ACCEPTED_NOT_VERIFIED : Headline.REQUESTED_UNCONFIRMED;
    }

    /** Chế độ "đang hoạt động" = người dùng đã bật VÀ thiết bị USB hỗ trợ: khi đó app bỏ qua EQ/DSP (không sửa mẫu). Không đổi gì với Android Output thường. */
    public static boolean modeActive(boolean enabled, int sdk, boolean usbPresent, boolean supported) {
        return enabled && sdk >= SDK_MIN && usbPresent && supported;
    }

    // ------------------------------------------------------------------ bộ quyết định (thuần, test được bằng Platform giả)

    public static String encName(int e) { return e == ENC_16 ? "16-bit" : e == ENC_24 ? "24-bit" : e == ENC_32 ? "32-bit" : e == ENC_FLOAT ? "float32" : "enc" + e; }
    public static String maskName(int m) { return m == MASK_MONO ? "mono" : m == MASK_STEREO ? "stereo" : "mask" + m; }
    public static String fmt(Attr a) { return encName(a.encoding) + "/" + (a.rate / 1000.0) + " kHz/" + maskName(a.channelMask); }

    /** Phần nền tảng (Android thật hoặc giả trong test). set() có thể ném ngoại lệ → coi là bị từ chối. Trả {setTrả true, đọc lại thấy đúng}. */
    public interface Platform { boolean[] set(Attr a); Attr current(); }

    /** Trạng thái giữa các lần đánh giá: khoá yêu cầu đã gửi gần nhất (thiết bị+định dạng) để không gửi lặp. */
    public static final class Session {
        public String lastKey = ""; public boolean lastConfirmed;
        public void reset() { lastKey = ""; lastConfirmed = false; }
    }

    public static final class Env {
        public int sdk; public boolean enabled, apply, usbConnected, targetPresent, routed, hasSink, hires;
        public String deviceId = ""; public List<Attr> attrs = java.util.Collections.emptyList();
        public int rate, channels, inputEnc;
    }

    public static final class Outcome {
        public Headline headline; public boolean dspBypass, routed, requestSent;
        public String supported = "", wanted = "", sourceNote = "", detail = "";
    }

    /** Có cần gửi lại yêu cầu không: khác khoá (đổi thiết bị/định dạng/tần số, cắm lại DAC) hoặc lần trước chưa được Android xác nhận. */
    public static boolean needApply(String key, Session ss) { return !key.equals(ss.lastKey) || !ss.lastConfirmed; }

    public static Outcome evaluate(Env e, Session ss, Platform p) {
        Outcome o = new Outcome();
        Snap s = new Snap(); s.sdk = e.sdk; s.enabled = e.enabled; s.usbPresent = e.usbConnected; s.routedByAndroid = e.routed;
        if (e.sdk < SDK_MIN) { o.headline = headline(s); return o; }                                 // dưới Android 14: không chạm gì
        if (!e.targetPresent) { s.usbPresent = false; o.headline = headline(s); return o; }         // không có USB để đích tới
        s.usbPresent = true; o.routed = e.routed;
        s.supported = anyBitPerfect(e.attrs);
        StringBuilder sup = new StringBuilder();
        for (Attr a : e.attrs) if (a.bitPerfect) { if (sup.length() > 0) sup.append(" · "); sup.append(fmt(a)); }
        o.supported = sup.toString();
        s.hasFormat = e.hasSink;
        if (s.supported && e.hasSink) {
            int outEnc = sinkOutputEncoding(e.inputEnc, e.hires), mask = channelMask(e.channels);
            o.wanted = fmt(new Attr(e.rate, mask, outEnc, true));
            o.sourceNote = sampleValuesPreserved(e.inputEnc, outEnc) ? "Giá trị mẫu giữ nguyên qua ExoPlayer" : "ExoPlayer đổi " + encName(e.inputEnc) + " → " + encName(outEnc) + " (không giữ nguyên mẫu)";
            Attr pick = pick(e.attrs, e.rate, mask, outEnc);
            s.formatOk = pick != null;
            if (pick == null) o.detail = "Thiết bị không công bố BIT_PERFECT đúng định dạng này.";
            else if (e.enabled && e.apply) {
                String key = e.deviceId + "|" + fmt(pick);
                if (needApply(key, ss)) {
                    boolean ok = false, conf = false;
                    try { boolean[] r = p.set(pick); ok = r[0]; conf = r[1]; } catch (RuntimeException ex) { o.detail = "Android báo lỗi khi gửi yêu cầu: " + ex.getClass().getSimpleName(); }
                    s.requested = true; s.requestOk = ok; s.confirmedByAndroid = conf; o.requestSent = true;
                    ss.lastKey = key; ss.lastConfirmed = conf;
                    if (!ok && o.detail.isEmpty()) o.detail = "Android từ chối yêu cầu BIT_PERFECT.";
                } else { s.requested = true; s.requestOk = true; s.confirmedByAndroid = true; }
            } else if (e.enabled) {                                    // chỉ đọc lại trạng thái hiện có, không gửi
                Attr cur = null; try { cur = p.current(); } catch (RuntimeException ex) { /* coi như không đọc được */ }
                s.requested = true; s.requestOk = true;
                s.confirmedByAndroid = cur != null && cur.bitPerfect && cur.rate == pick.rate && cur.channelMask == pick.channelMask && cur.encoding == pick.encoding;
                ss.lastConfirmed = s.confirmedByAndroid;
            }
        }
        o.dspBypass = modeActive(e.enabled, e.sdk, true, s.supported);
        o.headline = headline(s);
        return o;
    }
}
