package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import java.util.ArrayList;
import java.util.List;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.ble.TagSession;
import de.atc1441.oepllink.ble.LinkManager;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.CalendarReader;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.Permissions;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.OEPLActions;
import de.atc1441.oepllink.oepl.OEPLPrefs;

/**
 * One screen of one display's settings.
 * <p>
 * The preferences are read from and written to that display's own file, so two panels in the
 * same flat share nothing. Anything that was changed here goes straight back to the display:
 * what is drawn is redrawn and offered, and the three settings that are the display's own are
 * written to it over the link. See {@link TagSession#settingChanged}.
 */
public class DisplaySettingsFragment extends PreferenceFragmentCompat
        implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final Logger LOG = LoggerFactory.getLogger(DisplaySettingsFragment.class);

    private static final String ARG_ADDRESS = "address";
    private static final String ARG_ROOT = "root";

    private final SettingsCustomizer customizer = new SettingsCustomizer();
    private final List<String> watched = new ArrayList<>();
    private String address;

    public static DisplaySettingsFragment of(final String address, @Nullable final String root) {
        final DisplaySettingsFragment fragment = new DisplaySettingsFragment();
        final Bundle args = new Bundle();
        args.putString(ARG_ADDRESS, address);
        args.putString(ARG_ROOT, root);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreatePreferences(@Nullable final Bundle state, @Nullable final String rootKey) {
        address = requireArguments().getString(ARG_ADDRESS);
        final String root = requireArguments().getString(ARG_ROOT);
        getPreferenceManager().setSharedPreferencesName(App.fileFor(address));
        setPreferencesFromResource(R.xml.display_settings, root != null ? root : rootKey);

        wireButtons();
        customizer.customizeSettings(this);
    }

    /** The settings file this screen is reading and writing. */
    public SharedPreferences prefs() {
        return App.getDeviceSpecificSharedPrefs(address);
    }

    public String address() {
        return address;
    }

    @Nullable
    public OeplDisplay display() {
        return Displays.byAddress(address);
    }

    /**
     * Chains a listener onto a preference, so the arrangement can be rearranged the moment a
     * choice is made rather than after the screen is left: the new value is not in the
     * preferences yet when this runs, which is why it is passed along explicitly.
     */
    public void onChangeOf(final String key, final OnChange listener) {
        final Preference preference = findPreference(key);
        if (preference == null) {
            return;
        }
        preference.setOnPreferenceChangeListener((p, newValue) -> listener.changed(newValue));
    }

    /** What a preference's new value should do, before it is written. */
    public interface OnChange {
        boolean changed(Object newValue);
    }

    /**
     * Says what the card or design just picked here is still waiting for.
     * <p>
     * The same notice the design shelf and the picker show, because this list is the third way
     * to set the same thing and a hole on the panel is just as puzzling whichever of the three
     * it came from.
     */
    void sayWhatIsMissing(final String content) {
        final androidx.fragment.app.FragmentActivity activity = getActivity();
        if (activity == null) {
            return;
        }
        DesignNeedsNotice.tell(activity, display(), content, nameOf(content));
    }

    /** What to call the thing that was picked: a design by its name, a card by its entry. */
    private String nameOf(final String content) {
        final de.atc1441.oepllink.design.DesignSpec design =
                de.atc1441.oepllink.design.DesignStore.forContent(requireContext(), content);
        if (design != null) {
            return design.name;
        }
        final Preference picked = findPreference(OEPLPrefs.PREF_CONTENT);
        if (picked instanceof androidx.preference.ListPreference) {
            final androidx.preference.ListPreference list =
                    (androidx.preference.ListPreference) picked;
            final int at = list.findIndexOfValue(content);
            if (at >= 0 && list.getEntries() != null && at < list.getEntries().length) {
                return String.valueOf(list.getEntries()[at]);
            }
        }
        return content;
    }

    /** The entries that are buttons rather than values. */
    private void wireButtons() {
        click(OEPLPrefs.PREF_READ_CONFIG, () -> {
            final TagSession session = LinkManager.sessionOf(address);
            if (session != null && session.isReady()) {
                session.requestConfigurationRead();
            } else {
                // the display is asleep, so the question goes out with the next connection
                Notify.toast(getString(R.string.oepl_info_not_connected), 2500, Notify.WARN);
            }
        });
        click(OEPLPrefs.PREF_TOOLS, () -> open(OEPLToolsActivity.class));
        click(OEPLPrefs.PREF_PLACE_PICK, () -> open(OEPLLocationActivity.class));
        click(OEPLPrefs.PREF_HA_PICK, () -> open(OEPLHomeAssistantActivity.class));
        click(OEPLPrefs.PREF_IMAGE_PICK, () -> open(OEPLImageActivity.class));
        click("pref_oepl_weather_pick_design", () -> open(OEPLDesignPickerActivity.class));
        click("pref_oepl_weather_info", () -> open(DisplayInfoActivity.class));
        click(CalendarReader.PREF_BLACKLIST, this::pickCalendars);

        // A feed picked from the list is written into the address field, which stays the one
        // place this display's feed is read from. The list under Content is what the designs
        // use; this is for a panel that wants a different paper from the rest of the flat.
        final Preference feed = findPreference(OEPLPrefs.PREF_NEWS_PICK);
        if (feed != null) {
            feed.setOnPreferenceChangeListener((p, value) -> {
                final String picked = value == null ? "" : String.valueOf(value);
                final Preference address = findPreference(OEPLPrefs.PREF_RSS_URL);
                if (!picked.isEmpty() && address instanceof androidx.preference.EditTextPreference) {
                    ((androidx.preference.EditTextPreference) address).setText(picked);
                }
                return true;
            });
        }

        // asking for the calendar permission is part of switching the calendar on
        final Preference sync = findPreference(CalendarReader.PREF_SYNC_CALENDAR);
        if (sync != null) {
            sync.setOnPreferenceChangeListener((p, value) -> {
                if (Boolean.TRUE.equals(value) && !Permissions.hasCalendar(requireContext())) {
                    Permissions.askForCalendar(requireActivity());
                }
                return true;
            });
        }
    }

    private void click(final String key, final Runnable action) {
        final Preference preference = findPreference(key);
        if (preference != null) {
            preference.setOnPreferenceClickListener(p -> {
                action.run();
                return true;
            });
        }
    }

    private void open(final Class<?> target) {
        startActivity(new Intent(requireContext(), target)
                .putExtra(BaseActivity.EXTRA_ADDRESS, address));
    }

    /** Which of the phone's calendars are read, chosen by name. */
    private void pickCalendars() {
        if (!Permissions.hasCalendar(requireContext())) {
            Permissions.askForCalendar(requireActivity());
            return;
        }
        final List<String> names = new CalendarReader(requireContext(), prefs()).calendarNames();
        if (names.isEmpty()) {
            Notify.toast(getString(R.string.oepl_weather_no_calendar), 2500, Notify.INFO);
            return;
        }
        final java.util.Set<String> excluded = new java.util.HashSet<>(
                prefs().getStringSet(CalendarReader.PREF_BLACKLIST, java.util.Collections.emptySet()));
        final boolean[] checked = new boolean[names.size()];
        for (int i = 0; i < names.size(); i++) {
            checked[i] = !excluded.contains(names.get(i));
        }
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.pref_title_calendar_sync_choose)
                .setMultiChoiceItems(names.toArray(new String[0]), checked,
                        (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    final java.util.Set<String> out = new java.util.HashSet<>();
                    for (int i = 0; i < names.size(); i++) {
                        if (!checked[i]) {
                            out.add(names.get(i));
                        }
                    }
                    prefs().edit().putStringSet(CalendarReader.PREF_BLACKLIST, out).apply();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** The time pickers need a dialog of their own; everything else uses the built-in ones. */
    @Override
    public void onDisplayPreferenceDialog(final Preference preference) {
        if (preference instanceof TimePreference) {
            final TimePreferenceDialog dialog = TimePreferenceDialog.of(preference.getKey());
            dialog.show(getChildFragmentManager(), "time");
            return;
        }
        super.onDisplayPreferenceDialog(preference);
    }

    @Override
    public void onResume() {
        super.onResume();
        prefs().registerOnSharedPreferenceChangeListener(this);
        customizer.customizeSettings(this);
    }

    @Override
    public void onPause() {
        prefs().unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    /**
     * A setting changed - but only a setting, and that distinction is the whole of this method.
     * <p>
     * A display's settings file is also where everything it reports is written down: when it was
     * last heard, when the next attempt is due, how many have failed. Those are written by the
     * scheduler, often several of them per run, and they arrive here exactly as a changed setting
     * would. Acting on one asks for an update, the update writes more of them, and the result is
     * a refresh that feeds itself for as long as the screen is open.
     * <p>
     * So what counts as a setting is named rather than guessed: the list the display is actually
     * configured by, plus the handful of buttons that are stored as settings because that is how
     * a preference screen offers them.
     */
    @Override
    public void onSharedPreferenceChanged(final SharedPreferences prefs, final String key) {
        if (key == null || !isSetting(key)) {
            return;
        }
        final OeplDisplay display = display();
        if (display == null) {
            return;
        }
        LOG.info("{} changed on {}", key, address);
        customizer.onPreferenceChange(findPreference(key), this);
        customizer.customizeSettings(this);
        if (OEPLActions.BLINK.equals(key)) {
            return;
        }
        TagSession.settingChanged(requireContext().getApplicationContext(), display, key);
    }

    /** Whether this key is something the user set, rather than something the display reported. */
    private static boolean isSetting(final String key) {
        return SETTINGS.contains(key);
    }

    private static final java.util.Set<String> SETTINGS = buildSettings();

    private static java.util.Set<String> buildSettings() {
        final java.util.Set<String> keys = new java.util.HashSet<>(OEPLPrefs.NOTIFYING_KEYS);
        // the ones that are not on the notifying list because they are read rather than drawn
        keys.add(CalendarReader.PREF_SYNC_CALENDAR);
        keys.add(CalendarReader.PREF_BLACKLIST);
        keys.add(CalendarReader.PREF_LOOKAHEAD_DAYS);
        keys.add(OEPLPrefs.PREF_IMAGE_URI);
        keys.add(OEPLPrefs.PREF_IMAGE_ZOOM);
        keys.add(OEPLPrefs.PREF_IMAGE_PAN_X);
        keys.add(OEPLPrefs.PREF_IMAGE_PAN_Y);
        // and the three that are a command written down as a setting
        keys.add(OEPLPrefs.PREF_READ_CONFIG);
        keys.add(OEPLPrefs.PREF_ACTION);
        keys.add(OEPLPrefs.PREF_FIRMWARE_START);
        return java.util.Collections.unmodifiableSet(keys);
    }
}
