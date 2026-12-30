package com.grape.play;

import java.util.ArrayList;
import java.util.List;

/**
 * Đọc từ descriptor thô những gì đường USB độc quyền cần ở một DAC UAC2 bất kỳ: nhánh phát stereo PCM, clock, Feature Unit âm lượng,
 * endpoint phản hồi (DAC bất đồng bộ). Chỉ đọc byte. Thiết bị không đáp ứng thì [alt] trả null và người gọi dùng đường thường.
 */
public final class UsbAudioConfig {
    public static final class Alt {
        public int asIf, alt, subslot, bits, channels, terminal, endpoint, maxPacket, interval, sync, fbEndpoint;
        boolean pcm;
    }
    public static final class Config {
        public int acIf = -1;
        final List<Alt> alts = new ArrayList<>();
        final List<int[]> terminals = new ArrayList<>();   // {id, clockId}
        final List<int[]> selectors = new ArrayList<>();   // {id, pin1, pin2, ...}
        final List<int[]> features = new ArrayList<>();    // {id, sourceId}
        final List<Integer> clocks = new ArrayList<>();

        /**
         * Nhánh phát dùng được cho PCM stereo [bytes] byte mỗi mẫu (2 hoặc 3): endpoint iso OUT một gói mỗi vi khung;
         * DAC bất đồng bộ phải có endpoint phản hồi riêng. null = không có.
         */
        public Alt alt(int bytes) {
            for (Alt a : alts)
                if (a.pcm && a.channels == 2 && a.subslot == bytes && a.bits == bytes * 8 && a.endpoint != 0 && a.interval == 1
                        && (a.maxPacket >> 11) == 0 && (a.sync != 1 || a.fbEndpoint != 0)) return a;
            return null;
        }
        /** Clock của input terminal nối với nhánh phát này (có thể là id của clock selector); -1 nếu không rõ. */
        public int clockOf(Alt a) { for (int[] t : terminals) if (t[0] == a.terminal) return t[1]; return -1; }
        /** Các clock nối vào selector [id]; null nếu [id] không phải selector (tức là clock source). */
        public int[] selectorPins(int id) {
            for (int[] s : selectors) if (s[0] == id) return java.util.Arrays.copyOfRange(s, 1, s.length);
            return null;
        }
        public boolean isClockSource(int id) { return clocks.contains(id); }
        /** Feature Unit ngay sau input terminal của nhánh phát; -1 nếu không có. */
        public int featureOf(Alt a) { for (int[] f : features) if (f[1] == a.terminal) return f[0]; return -1; }
    }

    private static int u8(byte[] b, int p) { return p < b.length ? b[p] & 0xff : 0; }

    /** null nếu không phải thiết bị USB Audio Class 2. */
    public static Config parse(byte[] d) {
        if (d == null) return null;
        Config c = new Config();
        boolean uac2 = false;
        int p = 0, sub = -1, ifNum = -1;
        Alt cur = null;
        while (p + 2 <= d.length) {
            int len = u8(d, p), type = u8(d, p + 1);
            if (len < 2 || p + len > d.length) break;
            if (type == 0x04 && len >= 9) {
                ifNum = u8(d, p + 2); sub = u8(d, p + 5) == 1 ? u8(d, p + 6) : -1; cur = null;
                if (sub == 1 && c.acIf < 0) c.acIf = ifNum;
                if (sub == 2 && u8(d, p + 3) != 0) { cur = new Alt(); cur.asIf = ifNum; cur.alt = u8(d, p + 3); c.alts.add(cur); }
            } else if (type == 0x24 && len >= 3 && sub == 1) {
                int s = u8(d, p + 2);
                if (s == 0x01 && len >= 5) uac2 |= (u8(d, p + 3) | u8(d, p + 4) << 8) >= 0x0200;
                else if (s == 0x02 && len >= 17) c.terminals.add(new int[]{u8(d, p + 3), u8(d, p + 7)});
                else if (s == 0x06 && len >= 6) c.features.add(new int[]{u8(d, p + 3), u8(d, p + 4)});
                else if (s == 0x0a && len >= 8) c.clocks.add(u8(d, p + 3));
                else if (s == 0x0b && len >= 5 && len >= 5 + u8(d, p + 4)) {
                    int[] sel = new int[1 + u8(d, p + 4)]; sel[0] = u8(d, p + 3);
                    for (int i = 1; i < sel.length; i++) sel[i] = u8(d, p + 4 + i);
                    c.selectors.add(sel);
                }
            } else if (type == 0x24 && len >= 3 && cur != null) {
                int s = u8(d, p + 2);
                if (s == 0x01 && len >= 16) { cur.terminal = u8(d, p + 3); cur.pcm = u8(d, p + 5) == 1 && (u8(d, p + 6) & 1) != 0; cur.channels = u8(d, p + 10); }
                else if (s == 0x02 && len >= 6) { cur.subslot = u8(d, p + 4); cur.bits = u8(d, p + 5); }
            } else if (type == 0x05 && len >= 7 && cur != null) {
                int addr = u8(d, p + 2), attr = u8(d, p + 3);
                if ((attr & 3) != 1) { p += len; continue; }
                if ((addr & 0x80) == 0) { cur.endpoint = addr; cur.sync = (attr >> 2) & 3; cur.maxPacket = u8(d, p + 4) | u8(d, p + 5) << 8; cur.interval = u8(d, p + 6); }
                else if (((attr >> 4) & 3) == 1) cur.fbEndpoint = addr;
            }
            p += len;
        }
        return uac2 && c.acIf >= 0 && !c.alts.isEmpty() ? c : null;
    }
}
