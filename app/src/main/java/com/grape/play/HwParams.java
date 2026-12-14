package com.grape.play;

/** Phân tích nội dung /proc/asound/cardN/pcm0p/sub0/hw_params (định dạng ALSA thật tại DAC USB). Thuần Java, có test. */
public final class HwParams {
    public final String format;   // vd S24_3LE
    public final int rate;        // Hz
    public final int channels;
    private HwParams(String f, int r, int c) { format = f; rate = r; channels = c; }

    /** @return null nếu luồng đang đóng ("closed") hoặc không đọc ra được. */
    public static HwParams parse(String text) {
        if (text == null) return null;
        String f = null; int r = 0, c = 0;
        for (String line : text.split("\n")) {
            int i = line.indexOf(':');
            if (i < 0) continue;
            String k = line.substring(0, i).trim(), v = line.substring(i + 1).trim();
            try {
                if (k.equals("format")) f = v;
                else if (k.equals("channels")) c = Integer.parseInt(v);
                else if (k.equals("rate")) r = Integer.parseInt(v.split("[ (]")[0]);
            } catch (NumberFormatException ignored) { }
        }
        return (f == null || r <= 0 || c <= 0) ? null : new HwParams(f, r, c);
    }

    /** Số bit dữ liệu hữu dụng của định dạng ALSA (S16_LE→16, S24_3LE→24, S24_LE→24 trong 32 bit, S32_LE→32); 0 nếu lạ. */
    public int validBits() {
        if (format.startsWith("S16") || format.startsWith("U16")) return 16;
        if (format.startsWith("S24") || format.startsWith("U24")) return 24;
        if (format.startsWith("S32") || format.startsWith("U32")) return 32;
        if (format.startsWith("FLOAT")) return 32;
        return 0;
    }

    /** So tần số: chỉ so sự kiện đo được, không kết luận "bit-perfect". */
    public String compareRate(int sinkRate) {
        if (sinkRate <= 0) return "không có tần số đầu vào AudioSink để so";
        return sinkRate == rate ? "tần số ALSA khớp tần số vào AudioSink (" + rate + " Hz)"
            : "tần số ALSA " + rate + " Hz KHÁC tần số vào AudioSink " + sinkRate + " Hz: có chuyển đổi tần số ở đâu đó giữa app và DAC";
    }

    @Override public String toString() { return format + " " + rate + " Hz " + channels + "ch"; }
}
