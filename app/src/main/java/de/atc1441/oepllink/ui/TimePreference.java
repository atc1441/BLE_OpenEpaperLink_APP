package de.atc1441.oepllink.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.text.format.DateFormat;
import android.util.AttributeSet;

import androidx.preference.DialogPreference;

import java.util.Locale;

/**
 * A time of day, stored as {@code HH:mm} and shown in whichever form the phone is set to.
 * <p>
 * Kept as a plain string rather than as minutes because that is what the quiet-hours code reads
 * and what somebody looking at the settings file can make sense of.
 */
public class TimePreference extends DialogPreference {
    private int hour;
    private int minute;

    public TimePreference(final Context context, final AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected Object onGetDefaultValue(final TypedArray a, final int index) {
        return a.getString(index);
    }

    @Override
    protected void onSetInitialValue(final Object defaultValue) {
        set(getPersistedString(defaultValue instanceof String ? (String) defaultValue : "22:00"));
    }

    private void set(final String value) {
        final String[] pieces = value == null ? new String[0] : value.split(":");
        try {
            hour = Integer.parseInt(pieces[0].trim());
            minute = Integer.parseInt(pieces[1].trim());
        } catch (final Exception e) {
            hour = 22;
            minute = 0;
        }
        updateSummary();
    }

    public int getHour() {
        return hour;
    }

    public int getMinute() {
        return minute;
    }

    public void setTime(final int hour, final int minute) {
        this.hour = hour;
        this.minute = minute;
        persistString(String.format(Locale.ROOT, "%02d:%02d", hour, minute));
        updateSummary();
        notifyChanged();
    }

    private void updateSummary() {
        final java.util.Calendar when = java.util.Calendar.getInstance();
        when.set(java.util.Calendar.HOUR_OF_DAY, hour);
        when.set(java.util.Calendar.MINUTE, minute);
        setSummary(DateFormat.getTimeFormat(getContext()).format(when.getTime()));
    }
}
