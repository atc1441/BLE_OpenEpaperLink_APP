package de.atc1441.oepllink.service;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.ColorRes;
import androidx.annotation.Nullable;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLStatusStore;
import de.atc1441.oepllink.oepl.Silence;
import de.atc1441.oepllink.ui.Ago;

/**
 * What the ongoing notification has to say about the panels.
 * <p>
 * The notification used to say how many displays were being watched and when the next one was
 * due, which is the right thing to read when everything is in order and says nothing at all on
 * the day it matters. The marks in the list only help somebody who opens the list; a panel
 * that has gone quiet is exactly the thing nobody is looking for, because the card still shows
 * a picture and there is no reason to go and check. The one place the app is on screen anyway
 * is the shade, so that is where the count belongs: how many have gone quiet, and which ones.
 * <p>
 * The figures are gathered here rather than in the service so they can be counted without a
 * phone, and so the two lengths of the same text - the single line the shade shows folded up
 * and the handful of lines it shows opened - are written next to each other instead of at
 * opposite ends of a builder.
 */
public final class ServiceNotice {

    /** How many displays are named in the opened notification before it turns into "+3". */
    private static final int NAMES_SHOWN = 4;

    /** The cell reading the display list already calls low, in per cent. */
    private static final int BATTERY_LOW = 15;

    /** One display that has stopped being heard from, as the notification lists it. */
    public static final class Silent {
        public final String name;
        public final long quietFor;
        public final boolean lost;

        Silent(final String name, final long quietFor, final boolean lost) {
            this.name = name;
            this.quietFor = quietFor;
            this.lost = lost;
        }
    }

    public final int total;
    /** Heard from recently enough, or too new to say anything about yet. */
    public final int fine;
    /** Amber: quiet for several rounds of its own rhythm. */
    public final int quiet;
    /** Red: quiet far beyond anything its rhythm explains. */
    public final int lost;
    public final int lowBattery;
    /** When the next display is due, or 0 when nothing is scheduled. */
    public final long nextDue;
    /** The newest picture any display was given, or 0 when none ever was. */
    public final long lastPicture;
    @Nullable
    public final String busyName;
    @Nullable
    public final String busyTask;
    /** The quiet ones, longest silence first. */
    public final List<Silent> silent;

    private ServiceNotice(final int total, final int fine, final int quiet, final int lost,
                          final int lowBattery, final long nextDue, final long lastPicture,
                          @Nullable final String busyName, @Nullable final String busyTask,
                          final List<Silent> silent) {
        this.total = total;
        this.fine = fine;
        this.quiet = quiet;
        this.lost = lost;
        this.lowBattery = lowBattery;
        this.nextDue = nextDue;
        this.lastPicture = lastPicture;
        this.busyName = busyName;
        this.busyTask = busyTask;
        this.silent = Collections.unmodifiableList(silent);
    }

    /** Goes round every display the app knows and counts. */
    public static ServiceNotice take() {
        return of(Displays.all());
    }

    static ServiceNotice of(final List<OeplDisplay> displays) {
        int fine = 0;
        int quiet = 0;
        int lost = 0;
        int low = 0;
        long soonest = 0L;
        long picture = 0L;
        String busyName = null;
        String busyTask = null;
        final List<Silent> silent = new ArrayList<>();

        for (final OeplDisplay display : displays) {
            final SharedPreferences prefs =
                    App.getDeviceSpecificSharedPrefs(display.getAddress());
            // A display being worked on this second is not a quiet one, whatever its last
            // timestamp says: the phone is talking to it while the notification is drawn.
            final Silence.Level level = display.isBusy()
                    ? Silence.Level.FINE : Silence.of(prefs);
            switch (level) {
                case LOST:
                    lost++;
                    silent.add(new Silent(display.getAliasOrName(),
                            Silence.quietFor(prefs), true));
                    break;
                case QUIET:
                    quiet++;
                    silent.add(new Silent(display.getAliasOrName(),
                            Silence.quietFor(prefs), false));
                    break;
                default:
                    fine++;
                    break;
            }

            final int millivolts = prefs.getInt(OEPLPrefs.LAST_BATTERY_MV, -1);
            if (millivolts > 0 && OEPLPrefs.batteryPercent(millivolts) <= BATTERY_LOW) {
                low++;
            }

            final long due = prefs.getLong(OEPLStatusStore.NEXT_DUE_MILLIS, 0L);
            if (due > 0 && (soonest == 0L || due < soonest)) {
                soonest = due;
            }
            picture = Math.max(picture, prefs.getLong(OEPLPrefs.LAST_UPDATE_MILLIS, 0L));

            if (busyName == null && display.isBusy()) {
                busyName = display.getAliasOrName();
                busyTask = display.getBusyTask();
            }
        }

        // Worst first: with four names shown out of nine, the four worth reading are the ones
        // that have been silent longest.
        Collections.sort(silent, (left, right) -> Long.compare(right.quietFor, left.quietFor));
        return new ServiceNotice(displays.size(), fine, quiet, lost, low, soonest, picture,
                busyName, busyTask, silent);
    }

    public boolean anyLost() {
        return lost > 0;
    }

    public boolean anySilent() {
        return lost + quiet > 0;
    }

    /**
     * The colour the notification is tinted in: Android puts it on the icon and the app's name,
     * which is as much of a mark as the shade allows.
     */
    @ColorRes
    public int colour() {
        if (anyLost()) {
            return R.color.mark_failing;
        }
        return anySilent() ? R.color.mark_watch : R.color.mark_working;
    }

    /**
     * The single line the shade shows folded up. The complaint comes first, because that line
     * is all somebody walking past the phone reads, and "next at half past two" is not what
     * they need to know on the morning a panel stopped answering.
     */
    public String line(final Context context) {
        final StringBuilder line = new StringBuilder();
        if (anySilent()) {
            line.append(counts(context));
        }
        return append(line, state(context)).toString();
    }

    /**
     * And the lines it shows opened: what is happening now, how the panels stand, which of
     * them have gone quiet and for how long, the last picture that got through, and a word
     * about cells that are nearly empty.
     */
    public String detail(final Context context) {
        final StringBuilder text = new StringBuilder();
        text.append(state(context));
        // Only when there is something to count. "quiet 0 · offline 0" under a title that
        // already says three displays are being watched is a line that says nothing twice.
        if (anySilent()) {
            text.append('\n').append(context.getString(R.string.service_counts,
                    fine, quiet, lost));
        }
        if (!silent.isEmpty()) {
            final StringBuilder names = new StringBuilder();
            for (int i = 0; i < silent.size() && i < NAMES_SHOWN; i++) {
                final Silent one = silent.get(i);
                append(names, one.name + " " + Ago.span(context, one.quietFor));
            }
            if (silent.size() > NAMES_SHOWN) {
                append(names, context.getString(R.string.service_more,
                        silent.size() - NAMES_SHOWN));
            }
            text.append('\n').append(context.getString(R.string.service_silent_names, names));
        }
        if (lastPicture > 0) {
            text.append('\n').append(context.getString(R.string.service_last_picture,
                    Ago.of(context, lastPicture)));
        }
        if (lowBattery > 0) {
            text.append('\n').append(context.getResources().getQuantityString(
                    R.plurals.service_battery_low, lowBattery, lowBattery));
        }
        return text.toString();
    }

    /** "1 offline · 2 quiet", in that order: the worse number is the one read first. */
    private String counts(final Context context) {
        final StringBuilder counts = new StringBuilder();
        if (lost > 0) {
            append(counts, context.getString(R.string.service_offline, lost));
        }
        if (quiet > 0) {
            append(counts, context.getString(R.string.service_quiet, quiet));
        }
        return counts.toString();
    }

    /** What the app is doing: this display right now, or the next one due, or nothing. */
    private String state(final Context context) {
        if (busyName != null) {
            return context.getString(R.string.service_working, busyName,
                    busyTask == null ? "" : busyTask);
        }
        if (nextDue > 0) {
            final DateFormat clock = android.text.format.DateFormat.getTimeFormat(context);
            return context.getString(R.string.service_next, clock.format(new Date(nextDue)));
        }
        return context.getString(R.string.service_idle);
    }

    private static StringBuilder append(final StringBuilder to, final CharSequence part) {
        if (part == null || part.length() == 0) {
            return to;
        }
        if (to.length() > 0) {
            to.append(" \u00b7 ");
        }
        return to.append(part);
    }
}
