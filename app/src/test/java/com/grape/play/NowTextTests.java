package com.grape.play;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class NowTextTests {
    private static final String NA = "Không rõ nghệ sĩ";

    @Test public void taggedFileShowsFileNameThenTitleArtistAlbum() {
        String big = NowText.big("/storage/emulated/0/Music/01. Tam Anh.flac", "", "Tấm Ảnh");
        assertEquals("01. Tam Anh", big);
        assertEquals("Tấm Ảnh · Ca Sỹ · Mùa Thu", NowText.sub(big, "Tấm Ảnh", "Ca Sỹ", "Mùa Thu"));
    }

    @Test public void untaggedFileDoesNotRepeatNameOrShowUnknownArtistAndKeepsHyphen() {
        String big = NowText.big("smb://id/x/Bai Hat.wav", "", "Bai Hat");
        assertEquals("Bai Hat", big);
        assertEquals("Hoang Thuc Linh-Mua Thu La Bay", NowText.sub(big, "Bai Hat", NA, "Hoang Thuc Linh-Mua Thu La Bay"));
    }

    @Test public void idPathsUseStoredFileNameElseTitle() {
        assertEquals("02 Song", NowText.big("gd://s/abc123", "02 Song.mp3", "Song"));
        assertEquals("Song", NowText.big("gd://s/abc123", "", "Song"));
        assertEquals("Song", NowText.big("http://10.0.0.2/item/55.flac", "", "Song"));
        assertEquals("", NowText.sub("Song", "Song", NA, "Tệp ngoài"));
    }

    @Test public void phoneShowsTagTitleThenArtistAlbumOnly() {
        assertEquals("Tấm Ảnh", NowText.song("01. Tam Anh", "Tấm Ảnh"));
        assertEquals("Ca Sỹ · Mùa Thu", NowText.artistAlbum("Ca Sỹ", "Mùa Thu"));
    }

    @Test public void phoneFallsBackToFileNameAndHidesPlaceholders() {
        assertEquals("01. Tam Anh", NowText.song("01. Tam Anh", " "));
        assertEquals("01. Tam Anh", NowText.song("01. Tam Anh", "Không tên"));
        assertEquals("", NowText.artistAlbum(NA, "Không rõ album"));
    }
}
