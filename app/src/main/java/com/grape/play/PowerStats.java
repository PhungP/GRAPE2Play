package com.grape.play;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Phần thuần Java của việc đo dòng pin (chế độ thử nghiệm): lọc mẫu hợp lệ, thống kê theo trạng thái đo, tạo WAV im lặng.
 * Giá trị dòng điện giữ NGUYÊN như máy trả về (đơn vị và dấu khác nhau giữa các máy), không tự quy đổi.
 */
public final class PowerStats {
    private PowerStats() {}

    public static final long INTERVAL_MS = 5_000L;
    /** Bỏ đoạn đầu mỗi lượt đo: dòng điện chưa ổn định (vừa tắt màn hình, vừa đổi trạng thái). */
    public static final long SETTLE_MS = 30_000L;
    /** Hai mẫu cách nhau quá mức này = tiến trình bị hệ thống tạm dừng, số liệu có lỗ hổng. */
    public static final long GAP_MS = 3 * INTERVAL_MS;
    public static final int NO_READING = Integer.MIN_VALUE;

    public static final class Sample {
        final String state; final long sinceStartMs; final int current; final boolean screenOn, plugged;
        public Sample(String state, long sinceStartMs, int current, boolean screenOn, boolean plugged) {
            this.state = state; this.sinceStartMs = sinceStartMs; this.current = current; this.screenOn = screenOn; this.plugged = plugged;
        }
    }

    public static boolean usable(Sample s) {
        return !s.screenOn && !s.plugged && s.current != NO_READING && s.sinceStartMs >= SETTLE_MS;
    }

    public static final class Row {
        public final String state; public final int used, skipped; public final long median, mean, min, max;
        Row(String state, int used, int skipped, long median, long mean, long min, long max) {
            this.state = state; this.used = used; this.skipped = skipped; this.median = median; this.mean = mean; this.min = min; this.max = max;
        }
    }

    public static List<Row> summarize(List<Sample> samples) {
        Map<String, List<Sample>> by = new LinkedHashMap<>();
        for (Sample s : samples) by.computeIfAbsent(s.state, k -> new ArrayList<>()).add(s);
        List<Row> out = new ArrayList<>();
        for (Map.Entry<String, List<Sample>> e : by.entrySet()) {
            long[] v = e.getValue().stream().filter(PowerStats::usable).mapToLong(s -> s.current).sorted().toArray();
            int skipped = e.getValue().size() - v.length;
            if (v.length == 0) { out.add(new Row(e.getKey(), 0, skipped, 0, 0, 0, 0)); continue; }
            int m = v.length / 2;
            long median = v.length % 2 == 1 ? v[m] : (v[m - 1] + v[m]) / 2;
            out.add(new Row(e.getKey(), v.length, skipped, median, Arrays.stream(v).sum() / v.length, v[0], v[v.length - 1]));
        }
        return out;
    }

    /** WAV 16-bit stereo 44,1 kHz toàn số 0 (im lặng tuyệt đối). */
    public static byte[] silentWav(int seconds) {
        int data = seconds * 44100 * 4;
        ByteArrayOutputStream h = new ByteArrayOutputStream(44);
        text(h, "RIFF"); le(h, 36 + data, 4); text(h, "WAVE");
        text(h, "fmt "); le(h, 16, 4); le(h, 1, 2); le(h, 2, 2); le(h, 44100, 4); le(h, 44100 * 4, 4); le(h, 4, 2); le(h, 16, 2);
        text(h, "data"); le(h, data, 4);
        byte[] out = new byte[44 + data];
        System.arraycopy(h.toByteArray(), 0, out, 0, 44);
        return out;
    }

    private static void text(ByteArrayOutputStream o, String s) { for (int i = 0; i < s.length(); i++) o.write(s.charAt(i)); }
    private static void le(ByteArrayOutputStream o, int v, int n) { for (int i = 0; i < n; i++) o.write((v >>> (8 * i)) & 255); }
}
