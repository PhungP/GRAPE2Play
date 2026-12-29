package com.grape.play;

/** Thang mức nghe của đường USB độc quyền P2.2 (dB so với file gốc). Lõi native kẹp cùng mức trần (stream_core.h). */
public final class ExclusiveLevel {
    public static final int MIN_DB = -50, MAX_DB = -15, DEFAULT_DB = -40;
    /** Số nấc của VolumeProvider: mỗi nấc 2 dB, nấc cuối là trần (chỉ 1 dB). */
    public static final int STEPS = (MAX_DB - MIN_DB + 1) / 2;

    /** Thang âm lượng phần cứng DAC khi Bit-perfect: -74..0 dB (dải DAC đã đọc), mặc định giữa thanh trượt. Trên HW_SAFE_DB phải được người dùng đồng ý. */
    public static final int HW_MIN_DB = -74, HW_MAX_DB = 0, HW_DEFAULT_DB = -37, HW_SAFE_DB = -15;

    private ExclusiveLevel() {}

    public static int clampHw(int db) { return Math.max(HW_MIN_DB, Math.min(HW_MAX_DB, db)); }

    /** Giá trị SET_CUR của UAC2: 16-bit có dấu, đơn vị 1/256 dB, little-endian. Luôn kẹp về [HW_MIN_DB, HW_MAX_DB]. */
    public static byte[] hwBytes(int db) {
        int v = clampHw(db) * 256;
        return new byte[]{(byte) v, (byte) (v >> 8)};
    }

    public static int clamp(int db) { return Math.max(MIN_DB, Math.min(MAX_DB, db)); }

    /** Bước lên/xuống. Trần là số lẻ nên đi xuống từ trần trở lại thang chẵn (-15 -> -16 -> -18 ...), để còn về đúng -40. */
    public static int step(int oldDb, int deltaDb) {
        int n = oldDb + deltaDb;
        if ((oldDb & 1) != 0 && deltaDb != 0 && (deltaDb & 1) == 0) n += deltaDb < 0 ? 1 : -1;
        return clamp(n);
    }

    public static int indexOf(int db) { return (clamp(db) - MIN_DB + 1) / 2; }

    public static int dbAt(int index) { return clamp(MIN_DB + 2 * index); }
}
