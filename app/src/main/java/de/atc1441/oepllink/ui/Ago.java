package de.atc1441.oepllink.ui;

import android.content.Context;

import de.atc1441.oepllink.R;

/**
 * How long ago something happened, in the words somebody reading a screen thinks in.
 * <p>
 * Used everywhere a timestamp is shown, because for this kind of device the exact minute is
 * almost never the point: what matters is whether the display was heard a moment ago or two days
 * ago, and "2 d" says that at a glance where a date does not.
 */
public final class Ago {
    private Ago() {
    }

    public static String of(final Context context, final long millis) {
        if (millis <= 0) {
            return "-";
        }
        final long seconds = Math.max(0, System.currentTimeMillis() - millis) / 1000L;
        if (seconds < 60) {
            return context.getString(R.string.ago_now);
        }
        if (seconds < 3600) {
            return context.getString(R.string.ago_minutes, seconds / 60);
        }
        if (seconds < 86400) {
            return context.getString(R.string.ago_hours, seconds / 3600);
        }
        return context.getString(R.string.ago_days, seconds / 86400);
    }

    /**
     * How long something has lasted rather than how long ago it was: "20 min", "5 h", "3 d".
     * <p>
     * A silence is a span, and "heard 3 d ago" and "not heard for 3 d" are not the same
     * sentence - the first is a fact about a display, the second is a complaint about one. The
     * hours run to two days before turning into days, because "36 h" is the more useful
     * figure of the two for something that is being watched.
     */
    public static String span(final Context context, final long millis) {
        final long seconds = Math.max(0, millis) / 1000L;
        if (seconds < 3600) {
            return context.getString(R.string.span_minutes, Math.max(1, seconds / 60));
        }
        if (seconds < 172800) {
            return context.getString(R.string.span_hours, seconds / 3600);
        }
        return context.getString(R.string.span_days, seconds / 86400);
    }
}
