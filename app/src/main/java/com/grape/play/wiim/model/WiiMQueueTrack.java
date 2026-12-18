package com.grape.play.wiim.model;

/** One entry of the device's play queue (read-only). Strings are cleaned; empty = not provided. [durationMs] -1 = unknown. */
public final class WiiMQueueTrack {
    public final int index;            // 1-based position in the queue
    public final String id, title, artist, album, artUrl;
    public final long durationMs;
    public WiiMQueueTrack(int index, String id, String title, String artist, String album, String artUrl, long durationMs) {
        this.index = index; this.id = id; this.title = title; this.artist = artist; this.album = album; this.artUrl = artUrl; this.durationMs = durationMs;
    }
}
