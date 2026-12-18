package com.grape.play.wiim.model;

import java.util.Collections;
import java.util.List;

/** The device's current play queue as reported by the PlayQueue UPnP service. [currentIndex] is 1-based, 0 = unknown. */
public final class WiiMQueue {
    public final String name, source;
    public final int total, currentIndex;
    public final List<WiiMQueueTrack> tracks;
    public WiiMQueue(String name, String source, int total, int currentIndex, List<WiiMQueueTrack> tracks) {
        this.name = name; this.source = source; this.total = total; this.currentIndex = currentIndex; this.tracks = Collections.unmodifiableList(tracks);
    }
    public boolean isEmpty() { return tracks.isEmpty(); }
    /** The entry to highlight: the reported index if valid, otherwise the first entry whose title equals [title]. 0 = none. */
    public int highlight(String title) {
        if (currentIndex >= 1 && currentIndex <= tracks.size()) {
            String t = tracks.get(currentIndex - 1).title;
            if (title == null || title.isEmpty() || t.equals(title)) return currentIndex;
        }
        if (title != null && !title.isEmpty()) for (WiiMQueueTrack k : tracks) if (k.title.equals(title)) return k.index;
        return currentIndex >= 1 && currentIndex <= tracks.size() ? currentIndex : 0;
    }
}
