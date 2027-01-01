package de.atc1441.oepllink.oepl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * When a display counts as having gone quiet.
 * <p>
 * The whole point of the two marks is that they are not noise, so what is checked here is
 * mostly where they stay off: a display that answered a minute ago, one that updates once a
 * day and has been silent for six hours, one that is inside the hours it was told to keep
 * quiet. And then that they do come on for the case they were written for - a panel nobody has
 * heard from in a week.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SilenceTest {

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;

    private SharedPreferences prefs;
    private long now;

    @Before
    public void freshDisplay() {
        final Context context = ApplicationProvider.getApplicationContext();
        prefs = context.getSharedPreferences("silence-test", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        now = System.currentTimeMillis();
    }

    private void heard(final long millisAgo) {
        prefs.edit().putLong(OEPLStatusStore.LAST_ADVERT_MILLIS, now - millisAgo).commit();
    }

    private void interval(final int minutes) {
        prefs.edit().putString(OEPLPrefs.PREF_UPDATE_INTERVAL, String.valueOf(minutes)).commit();
    }

    private Silence.Level level() {
        return Silence.at(prefs, now);
    }

    @Test
    public void nothingKnownAtAllIsNotAComplaint() {
        assertEquals(Silence.Level.UNKNOWN, level());
    }

    @Test
    public void aDisplayJustAddedIsFine() {
        prefs.edit().putLong(OEPLStatusStore.ADDED_MILLIS, now - MINUTE).commit();
        assertEquals(Silence.Level.FINE, level());
    }

    /**
     * And one added a week ago that never said a word is the worst case there is. Without the
     * moment it was added there would be nothing to count from and it would go unmarked.
     */
    @Test
    public void aDisplayAddedLongAgoAndNeverHeardIsLost() {
        prefs.edit().putLong(OEPLStatusStore.ADDED_MILLIS, now - 9 * DAY).commit();
        assertEquals(Silence.Level.LOST, level());
    }

    @Test
    public void heardAMinuteAgoIsFine() {
        heard(MINUTE);
        assertEquals(Silence.Level.FINE, level());
    }

    @Test
    public void threeRoundsOfSilenceIsAmber() {
        interval(60);
        heard(3 * HOUR + MINUTE);
        assertEquals(Silence.Level.QUIET, level());
    }

    @Test
    public void eightRoundsOfSilenceIsRed() {
        interval(60);
        heard(8 * HOUR + MINUTE);
        assertEquals(Silence.Level.LOST, level());
    }

    /** A quarter-hour display must not turn amber while somebody walks back from the kitchen. */
    @Test
    public void aShortIntervalStillGetsAnHourOrTwo() {
        interval(15);
        heard(70 * MINUTE);
        assertEquals(Silence.Level.FINE, level());
        assertTrue(Silence.watchAfter(prefs) >= 2 * HOUR);
    }

    /** And a daily display is not in trouble for being half a day old. */
    @Test
    public void aLongIntervalIsGivenItsTime() {
        interval(1440);
        heard(12 * HOUR);
        assertEquals(Silence.Level.FINE, level());
    }

    /** But no interval switches the marks off altogether. */
    @Test
    public void evenADailyDisplayGoesRedEventually() {
        interval(1440);
        heard(8 * DAY);
        assertEquals(Silence.Level.LOST, level());
    }

    /** The hours a display was told to keep to itself are not counted against it. */
    @Test
    public void theQuietWindowIsAddedOnTop() {
        interval(60);
        heard(10 * HOUR);
        assertEquals(Silence.Level.LOST, level());
        prefs.edit().putBoolean(OEPLPrefs.PREF_QUIET, true)
                .putString(OEPLPrefs.PREF_QUIET_START, "22:00")
                .putString(OEPLPrefs.PREF_QUIET_END, "07:00")
                .commit();
        assertEquals(Silence.Level.FINE, level());
    }

    /** A run that got through counts as a sign of life, whether or not a picture was sent. */
    @Test
    public void anyContactCounts() {
        interval(60);
        heard(3 * DAY);
        assertEquals(Silence.Level.LOST, level());
        prefs.edit().putLong(OEPLStatusStore.LAST_RUN_MILLIS, now - 10 * MINUTE).commit();
        assertEquals(Silence.Level.FINE, level());
    }

    @Test
    public void theSpanIsCountedFromTheNewestSign() {
        prefs.edit().putLong(OEPLStatusStore.LAST_ADVERT_MILLIS, now - 5 * DAY)
                .putLong(OEPLPrefs.LAST_UPDATE_MILLIS, now - 2 * HOUR)
                .commit();
        assertEquals(2 * HOUR, Silence.quietFor(prefs, now));
    }

    @Test
    public void amberAlwaysComesBeforeRed() {
        for (final int minutes : new int[]{1, 15, 60, 240, 1440, 10080}) {
            interval(minutes);
            assertTrue("interval " + minutes,
                    Silence.watchAfter(prefs) <= Silence.lostAfter(prefs));
        }
    }

    /** The marks the list paints with, so a level never arrives without one. */
    @Test
    public void everyLevelHasAColour() {
        for (final Silence.Level level : Silence.Level.values()) {
            assertTrue(level.name(), Silence.colour(level) != 0);
        }
        assertTrue(Silence.Level.QUIET.worthMarking());
        assertTrue(Silence.Level.LOST.worthMarking());
        assertTrue(!Silence.Level.FINE.worthMarking());
        assertTrue(!Silence.Level.UNKNOWN.worthMarking());
    }
}
