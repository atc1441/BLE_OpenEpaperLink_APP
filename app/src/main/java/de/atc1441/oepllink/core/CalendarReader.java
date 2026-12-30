package de.atc1441.oepllink.core;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.card.OeplDays;

/**
 * The phone's own calendar, read straight from the provider.
 * <p>
 * Instances are asked for rather than events, because that is the only query that expands a
 * weekly appointment into the Tuesdays it actually falls on - an event row says "every Tuesday"
 * and nothing about which Tuesday is next.
 * <p>
 * Reading is off until it is switched on, and the permission is asked for in the settings rather
 * than at startup: a display showing the weather has no business holding the calendar permission.
 */
public final class CalendarReader {
    private static final Logger LOG = LoggerFactory.getLogger(CalendarReader.class);

    /** Switches the whole thing on; without it no query is made at all. */
    public static final String PREF_SYNC_CALENDAR = "sync_calendar";
    /** How far ahead to look, in days. */
    public static final String PREF_LOOKAHEAD_DAYS = "calendar_lookahead_days";
    /** Calendars the user has excluded, by their own name. */
    public static final String PREF_BLACKLIST = "calendar_blacklist";

    private static final String[] COLUMNS = {
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.STATUS,
    };

    private final Context context;
    private final SharedPreferences prefs;

    public CalendarReader(final Context context, final SharedPreferences prefs) {
        this.context = context;
        this.prefs = prefs;
    }

    public static boolean hasPermission(final Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Whether the calendar is switched on for this display and may be read at all. */
    public boolean enabled() {
        return prefs.getBoolean(PREF_SYNC_CALENDAR, false) && hasPermission(context);
    }

    /** The names of the calendars on this phone, for the screen that lets some be left out. */
    public List<String> calendarNames() {
        final List<String> names = new ArrayList<>();
        if (!hasPermission(context)) {
            return names;
        }
        try (Cursor cursor = context.getContentResolver().query(
                CalendarContract.Calendars.CONTENT_URI,
                new String[]{CalendarContract.Calendars.CALENDAR_DISPLAY_NAME},
                null, null, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME + " ASC")) {
            while (cursor != null && cursor.moveToNext()) {
                final String name = cursor.getString(0);
                if (name != null && !name.isEmpty() && !names.contains(name)) {
                    names.add(name);
                }
            }
        } catch (final Exception e) {
            LOG.warn("could not list the calendars", e);
        }
        return names;
    }

    /**
     * The appointments from now to the end of the look-ahead window, soonest first.
     * <p>
     * An all-day entry is taken from the start of today rather than from this minute, because
     * its timestamps are UTC midnights: one that is on today would otherwise be dropped for
     * being in the past as soon as the local day has begun.
     */
    public List<CalendarEvent> upcoming() {
        return upcoming(lookaheadDays());
    }

    /**
     * The same, over a window the caller decides.
     * <p>
     * The month sheet asks a different question from the other calendar cards: they show what is
     * coming up over the next few days, it marks the days of a whole month, and the look-ahead
     * setting has nothing to say about that.
     */
    public List<CalendarEvent> upcoming(final int lookahead) {
        if (!enabled()) {
            return Collections.emptyList();
        }
        final int days = Math.max(1, Math.min(365, lookahead));
        final Calendar from = Calendar.getInstance();
        from.set(Calendar.HOUR_OF_DAY, 0);
        from.set(Calendar.MINUTE, 0);
        from.set(Calendar.SECOND, 0);
        from.set(Calendar.MILLISECOND, 0);
        final long begin = from.getTimeInMillis();
        final long end = begin + days * 86400000L;
        final long now = System.currentTimeMillis();

        final Uri.Builder uri = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(uri, begin);
        ContentUris.appendId(uri, end);

        final Set<String> excluded = blacklist();
        final List<CalendarEvent> events = new ArrayList<>();
        try (Cursor cursor = context.getContentResolver().query(uri.build(), COLUMNS,
                null, null, CalendarContract.Instances.BEGIN + " ASC")) {
            while (cursor != null && cursor.moveToNext()) {
                final int status = cursor.isNull(9) ? 0 : cursor.getInt(9);
                if (status == CalendarContract.Instances.STATUS_CANCELED) {
                    continue;
                }
                final String calendar = cursor.getString(6);
                if (calendar != null && excluded.contains(calendar)) {
                    continue;
                }
                final boolean allDay = cursor.getInt(8) != 0;
                final String title = cursor.getString(3);
                if (title == null || title.trim().isEmpty()) {
                    continue;
                }
                final CalendarEvent event = new CalendarEvent(cursor.getLong(0),
                        cursor.getLong(1), cursor.getLong(2),
                        title.trim(), cursor.getString(4), cursor.getString(5),
                        calendar, cursor.isNull(7) ? 0 : cursor.getInt(7), allDay);
                if (isOver(event, begin, now)) {
                    continue;
                }
                events.add(event);
            }
        } catch (final Exception e) {
            LOG.warn("could not read the calendar", e);
            return events;
        }
        Collections.sort(events);
        return events;
    }

    /**
     * Whether an appointment is behind us and has no business on a panel.
     * <p>
     * An all-day entry counts as over only once the whole of its last day is, and that
     * question goes through {@link OeplDays} because the end of an all-day entry is a UTC
     * midnight. Read as a plain moment, yesterday's entry ends at one in the morning today in
     * Berlin and therefore still looked current for the whole of today - which is exactly what
     * this did until it was given a day to compare rather than an instant.
     *
     * @param midnight the local midnight today began with
     * @param now      this moment
     */
    static boolean isOver(final CalendarEvent event, final long midnight, final long now) {
        return OeplDays.ends(event) <= (event.isAllDay() ? midnight : now);
    }

    public int lookaheadDays() {
        try {
            return Integer.parseInt(prefs.getString(PREF_LOOKAHEAD_DAYS, "7"));
        } catch (final Exception e) {
            return 7;
        }
    }

    private Set<String> blacklist() {
        final Set<String> stored = prefs.getStringSet(PREF_BLACKLIST, null);
        return stored == null ? Collections.emptySet() : new HashSet<>(stored);
    }
}
