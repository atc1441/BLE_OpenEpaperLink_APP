package de.atc1441.oepllink.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Which appointments the reader hands on, and which are behind us.
 * <p>
 * The fault was reported from a panel: on a Wednesday it still carried Tuesday's entry. The
 * cards themselves had been taught to place an all-day entry by its date long before - Android
 * keeps the date as midnight in UTC, which read as a moment puts the end of Tuesday at one in
 * the morning on Wednesday in Berlin - but the reader that decides what is over at all was
 * still comparing those two stamps as instants. So an all-day entry of yesterday survived the
 * whole of today, in every zone east of UTC, and was drawn wherever the design put it.
 * <p>
 * Checked in several zones on both sides of UTC, because that is where the arithmetic goes
 * wrong, and with no regard for the hour the test happens to run at.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class CalendarWindowTest {

    private static final String[] ZONES = {"Europe/Berlin", "UTC", "America/Chicago",
            "Pacific/Auckland", "Asia/Kolkata"};

    private TimeZone zoneBefore;

    @Before
    public void rememberTheZone() {
        zoneBefore = TimeZone.getDefault();
    }

    @After
    public void putTheZoneBack() {
        TimeZone.setDefault(zoneBefore);
    }

    @Test
    public void yesterdaysAllDayEntryIsOverAndTodaysIsNot() {
        for (final String zone : ZONES) {
            TimeZone.setDefault(TimeZone.getTimeZone(zone));
            final long midnight = midnight(0);
            final long now = System.currentTimeMillis();

            assertTrue(zone + ": yesterday's is over - this is the fault that was reported",
                    CalendarReader.isOver(allDay(-1, 1), midnight, now));
            assertTrue(zone + ": and so is one from last week",
                    CalendarReader.isOver(allDay(-7, 1), midnight, now));
            assertFalse(zone + ": today's is not",
                    CalendarReader.isOver(allDay(0, 1), midnight, now));
            assertFalse(zone + ": one that began yesterday and runs over today is not",
                    CalendarReader.isOver(allDay(-1, 3), midnight, now));
            assertFalse(zone + ": tomorrow's is not",
                    CalendarReader.isOver(allDay(1, 1), midnight, now));
        }
    }

    @Test
    public void anAppointmentWithHoursOfItsOwnIsOverWhenItHasEnded() {
        for (final String zone : ZONES) {
            TimeZone.setDefault(TimeZone.getTimeZone(zone));
            final long midnight = midnight(0);
            final long now = System.currentTimeMillis();

            assertTrue(zone + ": one that ended an hour ago",
                    CalendarReader.isOver(timed(now - 7200_000L, now - 3600_000L), midnight, now));
            assertFalse(zone + ": one that is running",
                    CalendarReader.isOver(timed(now - 3600_000L, now + 3600_000L), midnight, now));
            assertFalse(zone + ": one later today",
                    CalendarReader.isOver(timed(now + 3600_000L, now + 7200_000L), midnight, now));
            // the evening entry that was the first report of all: it ends at midnight and so
            // belongs to the evening, not to the next morning
            assertTrue(zone + ": yesterday's, which ran until midnight",
                    CalendarReader.isOver(timed(midnight - 14400_000L, midnight), midnight, now));
        }
    }

    private static long midnight(final int daysFromToday) {
        final Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_MONTH, daysFromToday);
        return c.getTimeInMillis();
    }

    /** An all-day entry as the provider hands one over: UTC midnights, a date each. */
    private static CalendarEvent allDay(final int daysFromToday, final int length) {
        final Calendar local = Calendar.getInstance();
        local.setTimeInMillis(midnight(daysFromToday));
        final Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
        final long begin = utc.getTimeInMillis();
        utc.add(Calendar.DAY_OF_MONTH, length);
        return new CalendarEvent(begin, utc.getTimeInMillis(), 1, "Urlaub", "", "", "cal", 0,
                true);
    }

    private static CalendarEvent timed(final long begin, final long end) {
        return new CalendarEvent(begin, end, 1, "Termin", "", "", "cal", 0, false);
    }
}
