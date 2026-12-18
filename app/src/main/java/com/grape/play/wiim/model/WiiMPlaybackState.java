package com.grape.play.wiim.model;

/** Immutable playback state parsed from getPlayerStatus. Pure Java: no Android, no app imports. -1 = unknown. */
public final class WiiMPlaybackState {
    public enum Status { PLAY, PAUSE, STOP, LOADING, NONE, UNKNOWN }
    public final Status status;
    public final long positionMs, durationMs;
    public final int volume;        // 0..100, -1 unknown
    public final int mute;          // 0/1, -1 unknown
    public final int loopRaw;       // raw "loop" value, -99 unknown (meaning depends on device profile)
    public final int mode;          // raw source mode (see API research doc), -1 unknown
    public final int queueCount, queueIndex;
    public final String title, artist, album;   // already hex-decoded

    public WiiMPlaybackState(Status status, long positionMs, long durationMs, int volume, int mute, int loopRaw, int mode,
                             int queueCount, int queueIndex, String title, String artist, String album) {
        this.status = status; this.positionMs = positionMs; this.durationMs = durationMs; this.volume = volume; this.mute = mute;
        this.loopRaw = loopRaw; this.mode = mode; this.queueCount = queueCount; this.queueIndex = queueIndex;
        this.title = title; this.artist = artist; this.album = album;
    }
    public boolean isPlaying() { return status == Status.PLAY; }
}
