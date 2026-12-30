package com.grape.play;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Spike S0.5: phân tích (thuần Java) để ĐỌC tần số clock UAC2 bằng control transfer. Không claim, không ghi, không gửi audio.
 * Control request UAC2 (CUR=0x01, RANGE=0x02), selector CS_SAM_FREQ_CONTROL=0x01, recipient=interface (Audio Control).
 */
public final class UsbClockProbe {
    private UsbClockProbe() {}
    public static final int REQ_CUR = 0x01, REQ_RANGE = 0x02, CS_SAM_FREQ = 0x01;
    /** bmRequestType: IN | CLASS | INTERFACE */
    public static final int REQ_TYPE_IN = 0xA1;

    private static int u8(byte[] b, int p) { return p < b.length ? b[p] & 0xff : 0; }
    private static long u32(byte[] b, int p) { return (u8(b, p) | u8(b, p + 1) << 8 | u8(b, p + 2) << 16) | (long) u8(b, p + 3) << 24; }

    /** Trả về {acInterface, clockId1, clockId2, ...} từ descriptor thô; rỗng nếu không phải UAC2. */
    public static int[] findClocks(byte[] d) {
        List<Integer> out = new ArrayList<>();
        int p = 0, acIf = -1, curSub = -1; boolean uac2 = false;
        while (d != null && p + 2 <= d.length) {
            int len = u8(d, p), type = u8(d, p + 1);
            if (len < 2 || p + len > d.length) break;
            if (type == 0x04 && len >= 9) { curSub = u8(d, p + 5) == 1 ? u8(d, p + 6) : -1; if (curSub == 1 && acIf < 0) acIf = u8(d, p + 2); }
            else if (type == 0x24 && curSub == 1) {
                int sub = u8(d, p + 2);
                if (sub == 1 && len >= 5 && (u8(d, p + 3) | u8(d, p + 4) << 8) >= 0x0200) uac2 = true;
                else if (sub == 0x0a && uac2 && len >= 8) out.add(u8(d, p + 3));
            }
            p += len;
        }
        if (!uac2 || out.isEmpty() || acIf < 0) return new int[0];
        int[] r = new int[out.size() + 1]; r[0] = acIf;
        for (int i = 0; i < out.size(); i++) r[i + 1] = out.get(i);
        return r;
    }

    public static int wValue() { return CS_SAM_FREQ << 8; }
    public static int wIndex(int clockId, int acInterface) { return (clockId << 8) | acInterface; }

    /** Số subrange khai báo trong 2 byte đầu của RANGE. -1 nếu dữ liệu quá ngắn. */
    public static int rangeCount(byte[] r) { return r == null || r.length < 2 ? -1 : u8(r, 0) | u8(r, 1) << 8; }

    /** Tóm tắt RANGE đầy đủ: mỗi subrange 12 byte (min,max,res), kiểu uint32 Hz. */
    public static String summarizeRange(byte[] r) {
        int n = rangeCount(r);
        if (n < 0) return "RANGE quá ngắn";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            int p = 2 + i * 12;
            if (p + 12 > r.length) { sb.append("(cắt ở subrange ").append(i).append(")"); break; }
            long min = u32(r, p), max = u32(r, p + 4), res = u32(r, p + 8);
            if (i > 0) sb.append("; ");
            if (min == max) sb.append(min).append(" Hz");
            else sb.append(String.format(Locale.US, "%d-%d Hz (bước %d)", min, max, res));
        }
        return n + " subrange: " + sb;
    }

    public static String summarizeCur(byte[] c) { return c == null || c.length < 4 ? "CUR quá ngắn" : u32(c, 0) + " Hz"; }

    /** Feature Unit của UAC2: mỗi phần tử {id, sourceId}. Rỗng nếu không phải UAC2. Dùng để đọc/đặt mute của nhánh phát. */
    public static int[][] featureUnits(byte[] d) {
        if (d == null || findClocks(d).length == 0) return new int[0][];
        java.util.ArrayList<int[]> out = new java.util.ArrayList<>();
        int i = 0;
        while (i + 2 < d.length) {
            int len = u8(d, i);
            if (len < 2 || i + len > d.length) break;
            if (len >= 6 && u8(d, i + 1) == 0x24 && u8(d, i + 2) == 0x06) out.add(new int[]{u8(d, i + 3), u8(d, i + 4)});
            i += len;
        }
        return out.toArray(new int[0][]);
    }
    /** Các kênh (0 = master) mà Feature Unit cho biết có điều khiển âm lượng; DAC có thể chỉ khai ở từng kênh, không ở master. */
    public static int[] volumeChannels(byte[] d, int unitId) {
        if (d == null) return new int[0];
        int i = 0;
        while (i + 2 < d.length) {
            int len = u8(d, i);
            if (len < 2 || i + len > d.length) break;
            if (len >= 10 && u8(d, i + 1) == 0x24 && u8(d, i + 2) == 0x06 && u8(d, i + 3) == unitId) {
                java.util.ArrayList<Integer> out = new java.util.ArrayList<>();
                for (int ch = 0; ch < (len - 6) / 4; ch++) if ((u8(d, i + 5 + ch * 4) & 0x0c) != 0) out.add(ch);
                int[] a = new int[out.size()];
                for (int k = 0; k < a.length; k++) a[k] = out.get(k);
                return a;
            }
            i += len;
        }
        return new int[0];
    }
    /** Âm lượng UAC2: số 16-bit có dấu, đơn vị 1/256 dB; 0x8000 = tắt tiếng hẳn. */
    public static String volumeDb(byte[] b, int at) {
        if (b == null || at + 2 > b.length) return "không đọc được";
        short v = (short) (u8(b, at) | u8(b, at + 1) << 8);
        return v == Short.MIN_VALUE ? "-inf" : String.format(java.util.Locale.US, "%.2f dB", v / 256.0);
    }
    /** GET_RANGE âm lượng: số dải (2 byte) rồi mỗi dải MIN, MAX, RES. */
    public static String volumeRange(byte[] b, int length) {
        if (b == null || length < 8) return "không đọc được";
        int n = u8(b, 0) | u8(b, 1) << 8;
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < n && 2 + 6 * (k + 1) <= length; k++) {
            if (k > 0) s.append("; ");
            s.append(volumeDb(b, 2 + 6 * k)).append(" .. ").append(volumeDb(b, 4 + 6 * k)).append(" bước ").append(volumeDb(b, 6 + 6 * k));
        }
        return s.length() == 0 ? "không đọc được" : s.toString();
    }
    public static int wValueVolume(int channel) { return 0x0200 | channel; }
    /** wValue cho MUTE (CS=1) kênh master (0) và CLOCK_VALID (CS=2). */
    public static int wValueMute() { return 0x0100; }
    public static int wValueClockValid() { return 0x0200; }
}
