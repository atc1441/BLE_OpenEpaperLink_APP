package de.atc1441.oepllink.ui;

import android.app.Dialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.format.DateFormat;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.preference.PreferenceFragmentCompat;

/** The picker behind a {@link TimePreference}; the platform's own, which everybody knows. */
public class TimePreferenceDialog extends DialogFragment {
    private static final String ARG_KEY = "key";

    public static TimePreferenceDialog of(final String key) {
        final TimePreferenceDialog dialog = new TimePreferenceDialog();
        final Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        dialog.setArguments(args);
        return dialog;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(final Bundle state) {
        final TimePreference preference = preference();
        final int hour = preference == null ? 22 : preference.getHour();
        final int minute = preference == null ? 0 : preference.getMinute();
        return new TimePickerDialog(requireContext(), (view, pickedHour, pickedMinute) -> {
            final TimePreference target = preference();
            if (target != null) {
                target.setTime(pickedHour, pickedMinute);
            }
        }, hour, minute, DateFormat.is24HourFormat(requireContext()));
    }

    private TimePreference preference() {
        final androidx.fragment.app.Fragment target = getParentFragment();
        if (!(target instanceof PreferenceFragmentCompat)) {
            return null;
        }
        return ((PreferenceFragmentCompat) target)
                .findPreference(requireArguments().getString(ARG_KEY));
    }
}
