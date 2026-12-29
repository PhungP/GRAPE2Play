package com.grape.play;

/** Chỉnh màu giao diện (giữ nguyên tông): tương phản +10% quanh mức giữa và bão hoà +10% quanh độ sáng; giữ nguyên alpha. */
public final class ColorTune {
    private ColorTune() {}
    public static final double CONTRAST = 1.10, SATURATION = 1.10;

    public static int tune(int argb) {
        double r = ((argb >> 16) & 255) / 255.0, g = ((argb >> 8) & 255) / 255.0, b = (argb & 255) / 255.0;
        double l = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        return (argb & 0xff000000) | channel(r, l) << 16 | channel(g, l) << 8 | channel(b, l);
    }

    private static int channel(double c, double luma) {
        double s = luma + (c - luma) * SATURATION;
        double v = (s - 0.5) * CONTRAST + 0.5;
        return (int) Math.round(Math.max(0, Math.min(1, v)) * 255);
    }
}
