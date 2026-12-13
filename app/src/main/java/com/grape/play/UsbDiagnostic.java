package com.grape.play;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Báo cáo chẩn đoán USB Audio (logic thuần, có test): phân biệt BỐN mức định dạng — Source, Requested Output, Android Reported, Hardware Verified.
 * "Hardware Verified" KHÔNG BAO GIỜ được app tự đặt: luôn là NOT VERIFIED, vì app không quan sát được dữ liệu tại DAC.
 * Không có số seri, địa chỉ thiết bị, mạng, tên người dùng hay đường dẫn file trong báo cáo.
 */
public final class UsbDiagnostic {
    public static final String HW_NOT_VERIFIED = "NOT VERIFIED — no hardware evidence (the app cannot observe the data at the DAC)";
    public static final String SEC_SOURCE = "1_source_audio_format", SEC_REQUESTED = "2_requested_output_format",
        SEC_ANDROID = "3_android_reported_output_format", SEC_HARDWARE = "4_hardware_verified_output_format";

    private final java.util.TreeMap<String, LinkedHashMap<String, String>> sections = new java.util.TreeMap<>();   // khoá đánh số: luôn đúng thứ tự 0..5
    private final List<String> errors = new ArrayList<>();

    public UsbDiagnostic() { sections.computeIfAbsent(SEC_HARDWARE, k -> new LinkedHashMap<>()).put("status", HW_NOT_VERIFIED); }

    public UsbDiagnostic put(String section, String key, String value) {
        if (SEC_HARDWARE.equals(section) && "status".equals(key)) return this;   // không ai (kể cả mã khác) được nâng trạng thái này
        sections.computeIfAbsent(section, k -> new LinkedHashMap<>()).put(key, value == null ? "" : value);
        return this;
    }
    public UsbDiagnostic error(String line) { if (line != null && !line.isEmpty() && errors.size() < 40) errors.add(line); return this; }

    /** Hardware Verified chỉ có thể là false từ phía app. */
    public boolean hardwareVerified() { return false; }
    public List<String> errors() { return errors; }
    public String get(String section, String key) { Map<String, String> m = sections.get(section); return m == null ? null : m.get(key); }

    public String toText() {
        StringBuilder b = new StringBuilder("GRAPE2Play — USB Audio diagnostic\n");
        for (Map.Entry<String, LinkedHashMap<String, String>> s : sections.entrySet()) {
            b.append("\n[").append(s.getKey()).append("]\n");
            for (Map.Entry<String, String> kv : s.getValue().entrySet()) b.append(kv.getKey()).append(": ").append(kv.getValue().replace('\n', ' ')).append('\n');
        }
        b.append("\n[errors]\n");
        if (errors.isEmpty()) b.append("(none recorded)\n"); else for (String e : errors) b.append(e.replace('\n', ' ')).append('\n');
        return b.toString();
    }

    public String toJson() {
        StringBuilder b = new StringBuilder("{\n");
        for (Map.Entry<String, LinkedHashMap<String, String>> s : sections.entrySet()) {
            b.append("  ").append(q(s.getKey())).append(": {");
            boolean first = true;
            for (Map.Entry<String, String> kv : s.getValue().entrySet()) { b.append(first ? "\n" : ",\n").append("    ").append(q(kv.getKey())).append(": ").append(q(kv.getValue())); first = false; }
            b.append("\n  },\n");
        }
        b.append("  \"errors\": [");
        for (int i = 0; i < errors.size(); i++) b.append(i == 0 ? "" : ", ").append(q(errors.get(i)));
        return b.append("],\n  \"hardware_verified\": false\n}\n").toString();
    }

    static String q(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default: if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
            }
        }
        return b.append('"').toString();
    }
}
