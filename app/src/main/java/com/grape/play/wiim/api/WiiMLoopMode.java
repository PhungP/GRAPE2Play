package com.grape.play.wiim.api;

/**
 * Repeat/shuffle numbering is NOT consistent across sources (see docs/WIIM_MODE_API_RESEARCH.md §3). Both tables below are third-party and UNVERIFIED
 * on real hardware; Phase 2+ must calibrate per device/firmware before enabling the controls. Unknown values map to null (UI shows read-only).
 */
public final class WiiMLoopMode {
    private WiiMLoopMode() {}
    public enum Repeat { OFF, ALL, ONE }
    public enum Scheme { WIIM2MQTT, FORUM }
    public static final class Mode {
        public final Repeat repeat; public final boolean shuffle;
        public Mode(Repeat r, boolean s) { repeat = r; shuffle = s; }
        @Override public boolean equals(Object o) { return o instanceof Mode && ((Mode) o).repeat == repeat && ((Mode) o).shuffle == shuffle; }
        @Override public int hashCode() { return repeat.hashCode() * 2 + (shuffle ? 1 : 0); }
        @Override public String toString() { return repeat + (shuffle ? "+shuffle" : ""); }
    }

    /** Reads the "loop" field of getPlayerStatus. */
    public static Mode decode(Scheme sc, int raw) {
        if (sc == Scheme.WIIM2MQTT) switch (raw) {
            case 0: return new Mode(Repeat.ALL, false);
            case 1: return new Mode(Repeat.ONE, false);
            case 2: return new Mode(Repeat.ALL, true);
            case 3: return new Mode(Repeat.OFF, true);
            case 4: return new Mode(Repeat.OFF, false);
            case 5: return new Mode(Repeat.ONE, true);
            default: return null;
        }
        switch (raw) {   // FORUM: 0 normal, 1 loop track, 2 shuffle, 3 loop all
            case 0: return new Mode(Repeat.OFF, false);
            case 1: return new Mode(Repeat.ONE, false);
            case 2: return new Mode(Repeat.OFF, true);
            case 3: return new Mode(Repeat.ALL, false);
            default: return null;
        }
    }

    /** Value to send with setPlayerCmd:loopmode:N, or null if the scheme cannot express the combination. */
    public static Integer encode(Scheme sc, Mode m) {
        if (m == null) return null;
        if (sc == Scheme.WIIM2MQTT) {
            if (m.repeat == Repeat.ALL) return m.shuffle ? 2 : -1;
            if (m.repeat == Repeat.ONE) return m.shuffle ? 5 : 1;
            return m.shuffle ? 3 : 0;
        }
        if (m.repeat == Repeat.OFF) return m.shuffle ? 2 : 0;
        if (m.shuffle) return null;
        return m.repeat == Repeat.ONE ? 1 : 3;
    }
}
