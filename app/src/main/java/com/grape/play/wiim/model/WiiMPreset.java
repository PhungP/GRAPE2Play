package com.grape.play.wiim.model;

/** One preset slot of a LinkPlay/WiiM device (a saved radio station / playlist / stream). [number] is 1-based. */
public final class WiiMPreset {
    public final int number; public final String name, source, picUrl;
    public WiiMPreset(int number, String name, String source, String picUrl) { this.number = number; this.name = name; this.source = source; this.picUrl = picUrl; }
}
