package com.grape.play;

import java.util.Locale;

/**
 * Phân loại ổ lưu trữ (thuần Java, có test). Android KHÔNG công khai loại USB/thẻ SD, nên chỉ kết luận khi có bằng chứng:
 *  - ổ trong (primary/emulated) → TV;
 *  - mô tả hệ thống đúng bằng chuỗi chung ("SD card", "USB drive"…, không phải nhãn do người dùng đặt) → SD / USB;
 *  - không có mô tả chung: đúng MỘT ổ tháo rời và có thiết bị USB lưu trữ đang cắm → USB (suy luận, có thể sai hiếm gặp);
 *  - còn lại → EXTERNAL (biểu tượng ổ ngoài trung tính, không đoán).
 */
public final class StorageRules {
    private StorageRules() {}
    public enum Kind { TV, USB, SD, EXTERNAL }

    private static final String[] SD = {"sd card", "sdcard", "sd-card", "thẻ sd", "the sd", "thẻ nhớ sd", "sd-karte", "carte sd", "tarjeta sd", "scheda sd"};
    private static final String[] USB = {"usb drive", "usb storage", "usb flash drive", "usb disk", "usb", "ổ usb", "o usb", "usb-laufwerk", "clé usb", "unidad usb"};

    /** 1 = SD, 2 = USB, 0 = không phải mô tả chung. So khớp NGUYÊN CHUỖI (không chứa) để nhãn do người dùng đặt không bị hiểu nhầm. */
    public static int genericHint(String description) {
        if (description == null) return 0;
        String d = description.trim().toLowerCase(Locale.ROOT);
        for (String s : SD) if (d.equals(s)) return 1;
        for (String s : USB) if (d.equals(s)) return 2;
        return 0;
    }

    public static Kind classify(boolean internal, String description, int removableVolumes, int usbMassStorageDevices) {
        if (internal) return Kind.TV;
        int h = genericHint(description);
        if (h == 1) return Kind.SD;
        if (h == 2) return Kind.USB;
        if (removableVolumes == 1 && usbMassStorageDevices >= 1) return Kind.USB;
        return Kind.EXTERNAL;
    }

    /** Dung lượng dễ đọc: "12,3 GB". */
    public static String size(long bytes, boolean vi) {
        double g = bytes / 1073741824.0;
        String u = g >= 1000 ? "TB" : "GB"; double v = g >= 1000 ? g / 1024.0 : g;
        String s = String.format(Locale.ROOT, v >= 100 ? "%.0f" : "%.1f", v);
        return (vi ? s.replace('.', ',') : s) + " " + u;
    }
}
