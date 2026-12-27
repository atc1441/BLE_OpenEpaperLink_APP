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
final class Ago {
    private Ago() {
    }

    static String of(final Context context, final long millis) {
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
}
