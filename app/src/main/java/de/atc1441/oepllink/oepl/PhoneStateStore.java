package de.atc1441.oepllink.oepl;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import androidx.annotation.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import de.atc1441.oepllink.core.MusicInfo;

/**
 * What the phone is doing right now, kept for the display to draw.
 * <p>
 * A display is asleep almost all of the time, so a notification that arrives has nowhere to go:
 * it is remembered here until the next connection and drawn then. The list is capped and one
 * entry is kept per app and title, so a chat that keeps editing the same message does not push
 * everything else off the card.
 */
public final class PhoneStateStore {
    private static final int MAX_NOTIFICATIONS = 12;

    public static class Note {
        public final long when;
        public final String source;
        public final String title;
        public final String body;

        public Note(final long when, final String source, final String title, final String body) {
            this.when = when;
            this.source = source;
            this.title = title;
            this.body = body;
        }
    }

    private static final Deque<Note> NOTES = new ArrayDeque<>(MAX_NOTIFICATIONS);
    @Nullable
    private static MusicInfo music;
    private static boolean playing;

    private PhoneStateStore() {
    }

    /**
     * Writes down one notification. The key is the app plus the title rather than the system's
     * own id, because what makes a card unreadable is the same conversation appearing eight
     * times, and every one of those carries a new id.
     */
    public static synchronized void remember(final long when, @Nullable final String source,
                                             @Nullable final String title,
                                             @Nullable final String body) {
        final String heading = trimmed(title);
        final String text = trimmed(body);
        if (heading == null && text == null) {
            return;
        }
        final String app = trimmed(source);
        NOTES.removeIf(n -> equal(n.source, app) && equal(n.title, heading));
        NOTES.addFirst(new Note(when > 0 ? when : System.currentTimeMillis(), app, heading, text));
        while (NOTES.size() > MAX_NOTIFICATIONS) {
            NOTES.removeLast();
        }
    }

    /** Drops one entry again, for a notification the user has dismissed. */
    public static synchronized void forget(@Nullable final String source,
                                           @Nullable final String title) {
        final String app = trimmed(source);
        final String heading = trimmed(title);
        NOTES.removeIf(n -> equal(n.source, app) && equal(n.title, heading));
    }

    public static synchronized void clear() {
        NOTES.clear();
    }

    public static synchronized List<Note> notifications() {
        return new ArrayList<>(NOTES);
    }

    public static synchronized void setMusic(@Nullable final MusicInfo info,
                                             final boolean isPlaying) {
        music = info;
        playing = isPlaying;
    }

    @Nullable
    public static synchronized MusicInfo music() {
        return music;
    }

    public static synchronized boolean musicPlaying() {
        return playing;
    }

    /** The phone's own battery level, or -1 when it cannot be read. */
    public static int phoneBattery(final Context context) {
        try {
            final Intent status = context.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (status == null) {
                return -1;
            }
            final int level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            final int scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            return (level < 0 || scale <= 0) ? -1 : level * 100 / scale;
        } catch (final Exception e) {
            return -1;
        }
    }

    @Nullable
    private static String trimmed(@Nullable final String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static boolean equal(@Nullable final String a, @Nullable final String b) {
        return a == null ? b == null : a.equals(b);
    }
}
