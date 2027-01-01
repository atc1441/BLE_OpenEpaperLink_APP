package de.atc1441.oepllink.oepl;

import android.content.SharedPreferences;

import androidx.annotation.ColorRes;

import de.atc1441.oepllink.R;

/**
 * How long a display has gone without a word, and whether that is long enough to say so out
 * loud.
 * <p>
 * A panel on a wall fails silently. The battery runs out, somebody takes it down, the phone
 * stops being allowed to wake up for it - and in every one of those cases the card keeps
 * showing the last picture it was given, which is a Tuesday in perfect weather for as long as
 * anybody cares to look at it. The display list cannot tell that from a panel that is being
 * kept up to date, and neither can the person reading it: a card that was correct last week
 * looks exactly like a card that was correct ten minutes ago.
 * <p>
 * So the list marks it. Amber once a display has been quiet for several times its own rhythm,
 * red once it has been quiet long enough that something is almost certainly wrong. Two marks
 * and no more, because the only thing a mark has to achieve at arm's length is to be noticed.
 * <p>
 * <b>The rhythm is the display's own.</b> A panel set to update once a day is not in trouble
 * for being a day old, and one set to update every quarter of an hour is in trouble long
 * before that, so the thresholds are multiples of that display's own interval rather than
 * hours picked here. The quiet window is added on top: a display that is deliberately left
 * alone from ten at night until seven in the morning must not be amber every single breakfast.
 */
public final class Silence {

    /** How a display stands, as far as being heard from goes. */
    public enum Level {
        /**
         * Nothing has ever been heard from it and it has no moment to count from either, so
         * there is nothing to say - an older entry from before the app wrote down when a
         * display was added.
         */
        UNKNOWN,
        /** Heard from recently enough for its own rhythm. */
        FINE,
        /** Quiet for several rounds now: the amber mark. */
        QUIET,
        /** Quiet far beyond anything its rhythm explains: the red mark. */
        LOST;

        /** Whether this is a state the list should put a colour on. */
        public boolean worthMarking() {
            return this == QUIET || this == LOST;
        }
    }

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;

    /** How many rounds of its own rhythm a display may miss before each mark comes on. */
    private static final int ROUNDS_TO_WATCH = 3;
    private static final int ROUNDS_TO_LOSE = 8;

    /**
     * The floors and ceilings the rhythm is held between. The floors keep a display that
     * updates every few minutes from turning amber while somebody is still walking back from
     * the kitchen; the ceilings keep an interval of a week from switching the marks off
     * altogether, because a panel nobody has heard in a fortnight is worth a red mark whatever
     * its schedule says.
     */
    static final long WATCH_AT_LEAST = 2 * HOUR;
    static final long WATCH_AT_MOST = 2 * DAY;
    static final long LOST_AT_LEAST = 8 * HOUR;
    static final long LOST_AT_MOST = 7 * DAY;

    private Silence() {
    }

    /**
     * The last moment anything at all was known of this display: an advertisement it sent, a
     * connection it answered, a run that got through, a picture it took. The most recent of
     * them, because any one of them proves it was there.
     */
    public static long lastSign(final SharedPreferences prefs) {
        long newest = 0L;
        newest = Math.max(newest, prefs.getLong(OEPLStatusStore.LAST_ADVERT_MILLIS, 0L));
        newest = Math.max(newest, prefs.getLong(OEPLStatusStore.LAST_CONNECT_MILLIS, 0L));
        newest = Math.max(newest, prefs.getLong(OEPLStatusStore.LAST_RUN_MILLIS, 0L));
        newest = Math.max(newest, prefs.getLong(OEPLPrefs.LAST_SEEN_MILLIS, 0L));
        newest = Math.max(newest, prefs.getLong(OEPLPrefs.LAST_UPDATE_MILLIS, 0L));
        return newest;
    }

    /**
     * The moment the clock runs from: the last sign of life, or else when the display was
     * added. A display that has just been taken on and never answered since is quiet too, and
     * waiting for a first advertisement that may never come would leave the worst case of all
     * unmarked.
     */
    public static long since(final SharedPreferences prefs) {
        final long sign = lastSign(prefs);
        return sign > 0 ? sign : prefs.getLong(OEPLStatusStore.ADDED_MILLIS, 0L);
    }

    /** How long it has been quiet, or 0 when there is no moment to count from. */
    public static long quietFor(final SharedPreferences prefs) {
        return quietFor(prefs, System.currentTimeMillis());
    }

    static long quietFor(final SharedPreferences prefs, final long now) {
        final long since = since(prefs);
        return since <= 0 ? 0L : Math.max(0L, now - since);
    }

    public static Level of(final SharedPreferences prefs) {
        return at(prefs, System.currentTimeMillis());
    }

    /** The same, against a given moment, so it can be checked without waiting two days. */
    public static Level at(final SharedPreferences prefs, final long now) {
        if (since(prefs) <= 0) {
            return Level.UNKNOWN;
        }
        final long quiet = quietFor(prefs, now);
        if (quiet >= lostAfter(prefs)) {
            return Level.LOST;
        }
        if (quiet >= watchAfter(prefs)) {
            return Level.QUIET;
        }
        return Level.FINE;
    }

    /** When the amber mark comes on for this display. */
    public static long watchAfter(final SharedPreferences prefs) {
        return held(ROUNDS_TO_WATCH * rhythm(prefs) + nightAllowance(prefs),
                WATCH_AT_LEAST, WATCH_AT_MOST);
    }

    /** And when it turns red. */
    public static long lostAfter(final SharedPreferences prefs) {
        return held(ROUNDS_TO_LOSE * rhythm(prefs) + nightAllowance(prefs),
                LOST_AT_LEAST, LOST_AT_MOST);
    }

    /**
     * How often this display expects to hear from the phone. Not the catch-up gap: that one is
     * how hard the app tries while an update is owed, and a display that is being tried every
     * quarter of an hour and answering none of them is exactly the case these marks are for.
     */
    private static long rhythm(final SharedPreferences prefs) {
        return OEPLPrefs.updateIntervalMillis(prefs);
    }

    /**
     * The length of the window in which this display is left alone, which is added to both
     * thresholds. Nothing is attempted in it, so nothing is heard in it either, and counting
     * those hours against the display would put a red mark on a panel that is doing precisely
     * what it was told.
     */
    private static long nightAllowance(final SharedPreferences prefs) {
        if (!OEPLQuietHours.enabled(prefs)) {
            return 0L;
        }
        final int start = OEPLQuietHours.startMinute(prefs);
        final int end = OEPLQuietHours.endMinute(prefs);
        return (((end - start) % 1440 + 1440) % 1440) * MINUTE;
    }

    private static long held(final long value, final long least, final long most) {
        return Math.max(least, Math.min(most, value));
    }

    /** The colour this level is marked in; the four marks the device list already uses. */
    @ColorRes
    public static int colour(final Level level) {
        switch (level) {
            case LOST:
                return R.color.mark_failing;
            case QUIET:
                return R.color.mark_watch;
            default:
                return R.color.mark_fine;
        }
    }
}
