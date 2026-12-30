package com.grape.play;

import java.util.Locale;

/**
 * Spike S0: đọc descriptor USB thô (từ UsbDeviceConnection.getRawDescriptors) và tóm tắt phần USB Audio Class thành văn bản.
 * Thuần Java, chỉ ĐỌC byte, không đụng thiết bị. Không có số seri/chuỗi (descriptor thô chỉ chứa chỉ số chuỗi).
 * UAC1: tần số liệt kê trong descriptor. UAC2: tần số nằm ở clock source (đọc bằng control request), KHÔNG có trong descriptor.
 */
public final class UsbDescParser {
    private UsbDescParser() {}

    private static int u8(byte[] b, int p) { return p < b.length ? b[p] & 0xff : 0; }
    private static int u16(byte[] b, int p) { return u8(b, p) | (u8(b, p + 1) << 8); }
    private static int u24(byte[] b, int p) { return u8(b, p) | (u8(b, p + 1) << 8) | (u8(b, p + 2) << 16); }

    private static String hex(byte[] b, int off, int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = off; i < off + len && i < b.length; i++) sb.append(String.format(Locale.US, "%02x", b[i] & 0xff));
        return sb.toString();
    }

    private static String className(int c) {
        switch (c) { case 1: return "Audio"; case 2: return "CDC"; case 3: return "HID"; case 8: return "Mass storage"; case 14: return "Video"; case 0xef: return "Misc"; case 0xff: return "Vendor"; default: return "class " + c; }
    }

    private static String sync(int attr) {
        switch ((attr >> 2) & 3) { case 0: return "none"; case 1: return "async"; case 2: return "adaptive"; default: return "sync"; }
    }
    private static String usage(int attr) {
        switch ((attr >> 4) & 3) { case 0: return "data"; case 1: return "feedback"; case 2: return "implicit-feedback-data"; default: return "reserved"; }
    }
    private static String xfer(int attr) {
        switch (attr & 3) { case 0: return "control"; case 1: return "isochronous"; case 2: return "bulk"; default: return "interrupt"; }
    }

    /** Tóm tắt cả cây descriptor; trả văn bản nhiều dòng. Không ném lỗi với dữ liệu hỏng (dừng và ghi chú). */
    public static String summarize(byte[] d) {
        StringBuilder o = new StringBuilder();
        if (d == null || d.length < 18) return "Descriptor quá ngắn hoặc rỗng (" + (d == null ? 0 : d.length) + " byte).\n";
        o.append(String.format(Locale.US, "Tổng %d byte. USB bcd=0x%04x, VID=%04x PID=%04x, bcdDevice=0x%04x, class=%d, cấu hình=%d\n",
                d.length, u16(d, 2), u16(d, 8), u16(d, 10), u16(d, 12), u8(d, 4), u8(d, 17)));
        int p = 0, uac = 0, curIf = -1, curAlt = -1, curSub = -1;
        boolean inAudio = false;
        while (p + 2 <= d.length) {
            int len = u8(d, p), type = u8(d, p + 1);
            if (len < 2 || p + len > d.length) { o.append("(descriptor hỏng/cắt tại byte ").append(p).append(")\n"); break; }
            if (type == 0x04 && len >= 9) { // INTERFACE
                curIf = u8(d, p + 2); curAlt = u8(d, p + 3);
                int cls = u8(d, p + 5); curSub = u8(d, p + 6);
                inAudio = cls == 1;
                if (inAudio) o.append(String.format(Locale.US, "Interface %d alt %d: Audio class, subclass=%s, proto=0x%02x, endpoint=%d\n",
                        curIf, curAlt, curSub == 1 ? "Control" : curSub == 2 ? "Streaming" : curSub == 3 ? "MIDI" : String.valueOf(curSub), u8(d, p + 7), u8(d, p + 4)));
                else o.append(String.format(Locale.US, "Interface %d alt %d: %s (class=%d, subclass=%d, proto=%d), endpoint=%d\n",
                        curIf, curAlt, className(cls), cls, curSub, u8(d, p + 7), u8(d, p + 4)));
            } else if (type == 0x0b && len >= 8) { // INTERFACE ASSOCIATION
                o.append(String.format(Locale.US, "IAD: interface đầu=%d, số interface=%d, class=%d (%s), subclass=%d, proto=0x%02x\n",
                        u8(d, p + 2), u8(d, p + 3), u8(d, p + 4), className(u8(d, p + 4)), u8(d, p + 5), u8(d, p + 6)));
            } else if (type == 0x21 && !inAudio && len >= 9) { // HID
                o.append(String.format(Locale.US, "  HID descriptor: bcdHID=0x%04x, số descriptor=%d, loại=0x%02x, độ dài report descriptor=%d byte\n",
                        u16(d, p + 2), u8(d, p + 5), u8(d, p + 6), u16(d, p + 7)));
            } else if (type == 0x24 && inAudio && len >= 3) { // CS_INTERFACE
                int sub = u8(d, p + 2);
                if (curSub == 1 && uac == 2 && sub == 0x0a && len >= 8) {
                    int at = u8(d, p + 4);
                    o.append(String.format(Locale.US, "  Clock source id=%d: %s, bmControls=0x%02x (tần số: %s)\n", u8(d, p + 3),
                            (at & 3) == 0 ? "external" : (at & 3) == 1 ? "internal fixed" : (at & 3) == 2 ? "internal variable" : "internal programmable", u8(d, p + 5),
                            (u8(d, p + 5) & 3) == 3 ? "đọc/ghi" : (u8(d, p + 5) & 3) == 1 ? "chỉ đọc" : "không có"));
                } else if (curSub == 1 && uac == 2 && sub == 0x0b && len >= 6) {
                    o.append(String.format(Locale.US, "  Clock selector id=%d, số pin=%d\n", u8(d, p + 3), u8(d, p + 4)));
                } else if (curSub == 1 && uac == 2 && sub == 0x02 && len >= 17) {
                    o.append(String.format(Locale.US, "  Input terminal id=%d, type=0x%04x, clock=%d, kênh=%d\n", u8(d, p + 3), u16(d, p + 4), u8(d, p + 7), u8(d, p + 8)));
                } else if (curSub == 1 && uac == 2 && sub == 0x03 && len >= 12) {
                    o.append(String.format(Locale.US, "  Output terminal id=%d, type=0x%04x, nguồn=%d, clock=%d\n", u8(d, p + 3), u16(d, p + 4), u8(d, p + 7), u8(d, p + 8)));
                } else if (curSub == 1 && uac == 2 && sub == 0x06 && len >= 10) {
                    int mc = u8(d, p + 5);
                    o.append(String.format(Locale.US, "  Feature unit id=%d, nguồn=%d, điều khiển master=0x%08x (mute: %s, volume: %s)\n", u8(d, p + 3), u8(d, p + 4),
                            (u8(d, p + 5) | u8(d, p + 6) << 8 | u8(d, p + 7) << 16) | (long) u8(d, p + 8) << 24,
                            (mc & 3) == 3 ? "có" : (mc & 3) == 1 ? "chỉ đọc" : "không", ((mc >> 2) & 3) == 3 ? "có" : ((mc >> 2) & 3) == 1 ? "chỉ đọc" : "không"));
                    for (int ch = 1; ch < (len - 6) / 4; ch++) {
                        int c = u8(d, p + 5 + ch * 4);
                        o.append(String.format(Locale.US, "    kênh %d: mute: %s, volume: %s\n", ch, (c & 3) == 3 ? "có" : (c & 3) == 1 ? "chỉ đọc" : "không", ((c >> 2) & 3) == 3 ? "có" : ((c >> 2) & 3) == 1 ? "chỉ đọc" : "không"));
                    }
                } else if (curSub == 1 && sub == 1 && len >= 5) { uac = u16(d, p + 3) >= 0x0200 ? 2 : 1; o.append(String.format(Locale.US, "  AC header: bcdADC=0x%04x (UAC%d)\n", u16(d, p + 3), uac)); }
                else if (curSub == 2 && sub == 1) {
                    if (uac == 2 && len >= 16) o.append(String.format(Locale.US, "  AS_GENERAL (UAC2): terminalLink=%d, formatType=%d, bmFormats=0x%08x (bit0=PCM, bit1=PCM8, bit2=IEEE_FLOAT, bit31=RAW_DATA/DSD), kênh=%d\n",
                            u8(d, p + 3), u8(d, p + 5), (u8(d, p + 6) | u8(d, p + 7) << 8 | u8(d, p + 8) << 16) | (long) u8(d, p + 9) << 24, u8(d, p + 10)));
                    else if (len >= 7) o.append(String.format(Locale.US, "  AS_GENERAL (UAC1): terminalLink=%d, wFormatTag=0x%04x (1=PCM, 2=PCM8, 3=IEEE_FLOAT, 0x8001+=type-III/khác)\n", u8(d, p + 3), u16(d, p + 5)));
                } else if (curSub == 2 && sub == 2) {
                    if (uac == 2 && len >= 6) o.append(String.format(Locale.US, "  FORMAT_TYPE_I (UAC2): subslot=%d byte, bitResolution=%d\n", u8(d, p + 4), u8(d, p + 5)));
                    else if (len >= 8) {
                        int n = u8(d, p + 7);
                        o.append(String.format(Locale.US, "  FORMAT_TYPE_I (UAC1): kênh=%d, subframe=%d byte, bitResolution=%d, ", u8(d, p + 4), u8(d, p + 5), u8(d, p + 6)));
                        if (n == 0 && len >= 14) o.append("tần số liên tục ").append(u24(d, p + 8)).append("-").append(u24(d, p + 11)).append(" Hz\n");
                        else { o.append("tần số rời rạc:"); for (int i = 0; i < n && p + 8 + i * 3 + 3 <= p + len; i++) o.append(' ').append(u24(d, p + 8 + i * 3)); o.append(" Hz\n"); }
                    }
                }
            } else if (type == 0x05 && curIf >= 0 && len >= 7) { // ENDPOINT
                int addr = u8(d, p + 2), attr = u8(d, p + 3);
                o.append(String.format(Locale.US, "  Endpoint 0x%02x (%s): %s, sync=%s, usage=%s, maxPacket=%d, interval=%d\n",
                        addr, (addr & 0x80) != 0 ? "IN" : "OUT", xfer(attr), sync(attr), usage(attr), u16(d, p + 4) & 0x7ff, u8(d, p + 6)));
            }
            p += len;
        }
        if (uac == 0) o.append("Không thấy giao diện Audio Control (có thể không phải thiết bị USB Audio).\n");
        return o.toString();
    }
}
