package com.grape.play.wiim.model;

/** Audio format reported by getMetaInfo. 0 = unknown. sampleRateHz in Hz, bitDepth in bits, bitRateKbps in kbit/s. */
public final class WiiMAudioInfo {
    public static final WiiMAudioInfo UNKNOWN = new WiiMAudioInfo(0, 0, 0);
    public final int sampleRateHz, bitDepth, bitRateKbps;
    public WiiMAudioInfo(int sampleRateHz, int bitDepth, int bitRateKbps) {
        this.sampleRateHz = sampleRateHz; this.bitDepth = bitDepth; this.bitRateKbps = bitRateKbps;
    }
    public boolean isKnown() { return sampleRateHz > 0 || bitDepth > 0 || bitRateKbps > 0; }
}
