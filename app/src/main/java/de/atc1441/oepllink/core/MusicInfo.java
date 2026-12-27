package de.atc1441.oepllink.core;

import androidx.annotation.Nullable;

/** What is playing on the phone, as much of it as a card shows. */
public class MusicInfo {
    @Nullable
    private final String artist;
    @Nullable
    private final String album;
    @Nullable
    private final String track;

    public MusicInfo(@Nullable final String artist, @Nullable final String album,
                     @Nullable final String track) {
        this.artist = artist;
        this.album = album;
        this.track = track;
    }

    @Nullable
    public String getArtist() {
        return artist;
    }

    @Nullable
    public String getAlbum() {
        return album;
    }

    @Nullable
    public String getTrack() {
        return track;
    }

    public boolean hasAnything() {
        return !Strings.isEmpty(track) || !Strings.isEmpty(artist);
    }
}
