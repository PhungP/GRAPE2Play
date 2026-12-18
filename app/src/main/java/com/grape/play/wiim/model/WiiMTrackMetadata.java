package com.grape.play.wiim.model;

/** Track metadata from getMetaInfo (plain text). Empty string = not provided; sentinels like "unknow" are normalised to "". */
public final class WiiMTrackMetadata {
    public static final WiiMTrackMetadata EMPTY = new WiiMTrackMetadata("", "", "", "");
    public final String title, artist, album, artUrl;
    public WiiMTrackMetadata(String title, String artist, String album, String artUrl) {
        this.title = title; this.artist = artist; this.album = album; this.artUrl = artUrl;
    }
    public boolean isEmpty() { return title.isEmpty() && artist.isEmpty() && album.isEmpty(); }
    /** Prefer this (from getMetaInfo) and fall back field by field to [other] (e.g. decoded getPlayerStatus text). */
    public WiiMTrackMetadata orElse(String t, String a, String al) {
        return new WiiMTrackMetadata(title.isEmpty() ? t : title, artist.isEmpty() ? a : artist, album.isEmpty() ? al : album, artUrl);
    }
}
