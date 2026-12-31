package de.atc1441.oepllink.ui;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;

import java.util.Collections;
import java.util.Set;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.R;
import de.atc1441.oepllink.oepl.CardContentFactory;
import de.atc1441.oepllink.oepl.OEPLContentOptions;
import de.atc1441.oepllink.oepl.OEPLContentOptions.Option;
import de.atc1441.oepllink.design.DesignSpec;
import de.atc1441.oepllink.design.DesignStore;
import de.atc1441.oepllink.net.ApTransport;
import de.atc1441.oepllink.oepl.OEPLPrefs;

/**
 * Keeps the display's settings down to what the selected card actually reads.
 * <p>
 * The options are grouped into sub-menus in the XML; this hides a whole menu while the current
 * content would not read a single setting in it, hides the individual options inside a menu the
 * same way, and writes what is configured into each menu's summary so the list reads like a
 * description of the display rather than a pile of switches.
 * <p>
 * Everything in here is driven by {@link OEPLContentOptions}, which is the only place that knows
 * which card reads what.
 */
public final class SettingsCustomizer {

    public static final String SCREEN_WEATHER = "pref_oepl_weather_screen_weather";
    public static final String SCREEN_CALENDAR = "pref_oepl_weather_screen_calendar";
    public static final String SCREEN_FEED = "pref_oepl_weather_screen_feed";
    public static final String SCREEN_QR = "pref_oepl_weather_screen_qr";
    public static final String SCREEN_COUNTER = "pref_oepl_weather_screen_counter";
    public static final String SCREEN_NOTIFICATIONS = "pref_oepl_weather_screen_notifications";
    public static final String SCREEN_TEXT = "pref_oepl_weather_screen_text";
    public static final String SCREEN_IMAGE = "pref_oepl_weather_screen_image";
    public static final String SCREEN_DASHBOARD = "pref_oepl_weather_screen_dashboard";
    public static final String SCREEN_HOME_ASSISTANT = "pref_oepl_weather_screen_ha";
    public static final String SCREEN_QUAD = "pref_oepl_weather_screen_quad";
    public static final String SCREEN_LOOK = "pref_oepl_weather_screen_look";
    public static final String SCREEN_UPDATES = "pref_oepl_weather_screen_updates";
    public static final String SCREEN_POWER = "pref_oepl_weather_screen_power";
    public static final String SCREEN_HARDWARE = "pref_oepl_weather_screen_hardware";

    /** The current weather card, same as the preference's own default. */
    private static final String DEFAULT_CONTENT = "oepl_4";

    public void onPreferenceChange(final Preference preference,
                                   final DisplaySettingsFragment handler) {
        if (preference == null || preference.getSharedPreferences() == null) {
            return;
        }
        if (OEPLPrefs.PREF_CONTENT.equals(preference.getKey())) {
            apply(handler, preference.getSharedPreferences()
                    .getString(OEPLPrefs.PREF_CONTENT, DEFAULT_CONTENT));
        }
        if (OEPLPrefs.PREF_HA_URL.equals(preference.getKey())
                || OEPLPrefs.PREF_HA_TOKEN.equals(preference.getKey())) {
            OEPLPrefs.rememberHomeAssistant(preference.getSharedPreferences());
        }
    }

    /**
     * Fills in the Home Assistant address and token of a display that has never been told
     * either, from the last display that was.
     * <p>
     * The values are written into this display's own settings rather than only being shown,
     * because that is what they are: its settings, which happen to have been guessed well.
     * Changing one of them afterwards changes this display and nothing else, and clearing one
     * stays cleared. The fields are set on the screen as well, since the preferences read
     * their stored value while the screen is being built, which is before this runs.
     */
    private void fillInHomeAssistant(final DisplaySettingsFragment handler) {
        final EditTextPreference url = handler.findPreference(OEPLPrefs.PREF_HA_URL);
        final EditTextPreference token = handler.findPreference(OEPLPrefs.PREF_HA_TOKEN);
        final SharedPreferences prefs = url != null ? url.getSharedPreferences()
                : handler.prefs();
        if (!OEPLPrefs.seedHomeAssistant(prefs)) {
            return;
        }
        if (url != null) {
            url.setText(OEPLPrefs.homeAssistantUrl(prefs));
        }
        if (token != null) {
            token.setText(OEPLPrefs.homeAssistantToken(prefs));
        }
    }

    public void customizeSettings(final DisplaySettingsFragment handler) {
        // Picking a different card has to rearrange the menu right away, so this listener is
        // chained onto the one the fragment installed rather than replacing it - the new value is
        // not in the preferences yet when it runs, which is why it is passed along explicitly.
        handler.onChangeOf(OEPLPrefs.PREF_CONTENT, newValue -> {
            apply(handler, String.valueOf(newValue));
            handler.sayWhatIsMissing(String.valueOf(newValue));
            return true;
        });
        // The minimum gap is only ever consulted while live updates are on.
        handler.onChangeOf(OEPLPrefs.PREF_LIVE_UPDATES, newValue -> {
            show(handler, OEPLPrefs.PREF_MIN_GAP, Boolean.TRUE.equals(newValue));
            return true;
        });

        // Read from the preferences rather than from the picker: inside a sub-menu the picker is
        // not part of the tree at all, and the sub-menu still has to know which card it serves.
        apply(handler, handler.prefs().getString(OEPLPrefs.PREF_CONTENT, DEFAULT_CONTENT));
    }

    /**
     * Applies the whole arrangement for a content id. Every lookup is allowed to come up empty:
     * the same method runs on the root screen, where the entire file is inflated, and on each
     * sub-screen, where only that one subtree exists.
     */
    private void apply(final DisplaySettingsFragment handler, final String content) {
        show(handler, SCREEN_WEATHER, OEPLContentOptions.usesAny(content, Option.WEATHER,
                Option.WIND_UNIT, Option.SUN_TIMES, Option.FORECAST_DAYS, Option.FORECAST_HOURS));
        show(handler, SCREEN_CALENDAR, OEPLContentOptions.usesAny(content, Option.CALENDAR_EVENTS,
                Option.CALENDAR_DAYS, Option.CALENDAR_TITLE));
        show(handler, SCREEN_FEED, OEPLContentOptions.uses(content, Option.FEED));
        show(handler, SCREEN_QR, OEPLContentOptions.uses(content, Option.QR));
        show(handler, SCREEN_COUNTER, OEPLContentOptions.uses(content, Option.COUNTER));
        show(handler, SCREEN_NOTIFICATIONS,
                OEPLContentOptions.uses(content, Option.NOTIFICATIONS));
        show(handler, SCREEN_TEXT, OEPLContentOptions.uses(content, Option.TEXT));
        show(handler, SCREEN_IMAGE, OEPLContentOptions.uses(content, Option.IMAGE));
        show(handler, SCREEN_DASHBOARD, OEPLContentOptions.uses(content, Option.READINGS));
        show(handler, SCREEN_HOME_ASSISTANT,
                OEPLContentOptions.uses(content, Option.HOME_ASSISTANT));
        show(handler, SCREEN_QUAD, OEPLContentOptions.uses(content, Option.QUAD));

        // the two picture cards differ in one thing only: where the picture comes from
        show(handler, OEPLPrefs.PREF_IMAGE_PICK,
                CardContentFactory.IMAGE.equals(content));
        show(handler, OEPLPrefs.PREF_IMAGE_URL,
                CardContentFactory.IMAGE_URL.equals(content));

        show(handler, OEPLPrefs.PREF_WEATHER_LOCATION,
                OEPLContentOptions.uses(content, Option.WEATHER));
        show(handler, OEPLPrefs.PREF_PLACE_PICK,
                OEPLContentOptions.uses(content, Option.WEATHER));
        // the place as it was picked, because what is stored for it is a pair of coordinates
        // and nobody recognises their own town by those
        summary(handler, OEPLPrefs.PREF_PLACE_PICK, pickedPlace(handler));
        show(handler, OEPLPrefs.PREF_FORECAST_DAYS,
                OEPLContentOptions.uses(content, Option.FORECAST_DAYS));
        show(handler, OEPLPrefs.PREF_FORECAST_HOURS,
                OEPLContentOptions.uses(content, Option.FORECAST_HOURS));
        show(handler, OEPLPrefs.PREF_WIND_UNIT,
                OEPLContentOptions.uses(content, Option.WIND_UNIT));
        show(handler, OEPLPrefs.PREF_SHOW_SUN,
                OEPLContentOptions.uses(content, Option.SUN_TIMES));
        show(handler, OEPLPrefs.PREF_CALENDAR_EVENTS,
                OEPLContentOptions.uses(content, Option.CALENDAR_EVENTS));
        show(handler, OEPLPrefs.PREF_CALENDAR_DAYS,
                OEPLContentOptions.uses(content, Option.CALENDAR_DAYS));
        show(handler, OEPLPrefs.PREF_CALENDAR_TITLE,
                OEPLContentOptions.uses(content, Option.CALENDAR_TITLE));
        // The OpenEPaperLink layouts draw the whole panel themselves, title bar and status strip
        // included, so neither the frame nor the footer switch would change anything.
        show(handler, OEPLPrefs.PREF_FRAME, OEPLContentOptions.uses(content, Option.FRAME));
        show(handler, OEPLPrefs.PREF_SHOW_FOOTER,
                OEPLContentOptions.uses(content, Option.FRAME));

        final Preference live = handler.findPreference(OEPLPrefs.PREF_LIVE_UPDATES);
        if (live != null && live.getSharedPreferences() != null) {
            show(handler, OEPLPrefs.PREF_MIN_GAP,
                    OEPLPrefs.liveUpdates(live.getSharedPreferences()));
        }

        fillInHomeAssistant(handler);
        summaries(handler, content);
    }

    /** What each menu currently holds, so the list says something without being opened. */
    private void summaries(final DisplaySettingsFragment handler, final String content) {
        final Context context = handler.getContext();
        if (context == null) {
            return;
        }
        final String unset = context.getString(R.string.oepl_screen_unset);

        // The picked place already carries its coordinates, so adding the stored location
        // after it printed the same numbers twice: "Nordstadt - 52.0,10.0 - 52.0,10.0".
        final String place = pickedPlace(handler);
        summary(handler, SCREEN_WEATHER, place != null ? place
                : text(handler, OEPLPrefs.PREF_WEATHER_LOCATION, unset));
        // the entries in those lists already read "4 appointments" and "3 days", so the unit
        // used to be printed twice: "4 appointments appointments"
        summary(handler, SCREEN_CALENDAR, OEPLContentOptions.uses(content, Option.CALENDAR_DAYS)
                ? entry(handler, OEPLPrefs.PREF_CALENDAR_DAYS)
                : entry(handler, OEPLPrefs.PREF_CALENDAR_EVENTS));
        summary(handler, SCREEN_FEED, text(handler, OEPLPrefs.PREF_RSS_URL, unset));
        summary(handler, SCREEN_QR, text(handler, OEPLPrefs.PREF_QR_CONTENT, unset));
        summary(handler, SCREEN_COUNTER, text(handler, OEPLPrefs.PREF_COUNTER_TARGET, unset));
        summary(handler, SCREEN_NOTIFICATIONS, entry(handler,
                OEPLPrefs.PREF_NOTIFICATION_COUNT));
        summary(handler, SCREEN_TEXT, firstLine(text(handler, OEPLPrefs.PREF_CUSTOM_TEXT, unset)));
        summary(handler, SCREEN_DASHBOARD, groups(context, handler));
        summary(handler, SCREEN_HOME_ASSISTANT, text(handler, OEPLPrefs.PREF_HA_URL, unset));
        summary(handler, SCREEN_QUAD, join(entry(handler, OEPLPrefs.PREF_QUAD[0]),
                entry(handler, OEPLPrefs.PREF_QUAD[1]), entry(handler, OEPLPrefs.PREF_QUAD[2]),
                entry(handler, OEPLPrefs.PREF_QUAD[3])));

        // Two settings whose default is the same word, so the line said "Automatic · Automatic"
        // and described nothing. Each half now carries the name of what it is about.
        summary(handler, SCREEN_LOOK, OEPLContentOptions.uses(content, Option.FRAME)
                ? join(labelled(handler, R.string.pref_oepl_weather_frame_title,
                                OEPLPrefs.PREF_FRAME),
                        labelled(handler, R.string.pref_oepl_weather_rotation_title,
                                OEPLPrefs.PREF_ROTATION))
                : join(labelled(handler, R.string.pref_oepl_weather_accent_title,
                                OEPLPrefs.PREF_ACCENT_COLOR),
                        labelled(handler, R.string.pref_oepl_weather_rotation_title,
                                OEPLPrefs.PREF_ROTATION)));

        final Preference interval = handler.findPreference(OEPLPrefs.PREF_UPDATE_INTERVAL);
        if (interval != null && interval.getSharedPreferences() != null) {
            final String every = context.getString(R.string.oepl_screen_every,
                    OEPLPrefs.updateIntervalMinutes(interval.getSharedPreferences()));
            final String tries = context.getString(R.string.oepl_screen_attempts,
                    OEPLPrefs.connectAttempts(interval.getSharedPreferences()),
                    OEPLPrefs.connectWindowMillis(interval.getSharedPreferences()) / 1000);
            summary(handler, SCREEN_UPDATES, join(every, context.getString(
                    OEPLPrefs.liveUpdates(interval.getSharedPreferences())
                            ? R.string.oepl_screen_live_on : R.string.oepl_screen_live_off),
                    tries));
        }
        // A design written by hand is not one of the entries in that list, so the list had
        // nothing to show for it and said "not set" over a display that was quite plainly set.
        final Preference picked = handler.findPreference(OEPLPrefs.PREF_CONTENT);
        final DesignSpec design = DesignStore.isDesign(content)
                ? DesignStore.forContent(context, content) : null;
        if (picked != null) {
            if (design != null) {
                ownSummary(picked, design.name);
            } else {
                // Back to one of the entries in the list, so the list says what it is set to
                // again. The same preference object lives as long as the screen does, so a
                // design name left on it would otherwise sit over a quite different setting.
                listSummary(picked);
            }
        }
        summary(handler, SCREEN_POWER, entry(handler, OEPLPrefs.PREF_ADV_INTERVAL));
        summary(handler, SCREEN_HARDWARE, entry(handler, OEPLPrefs.PREF_MODEL));

        // Both of those are settings written into the display over a Bluetooth link: how often
        // it advertises, and which panel it should believe it has. A display behind an access
        // point is never on such a link, so these are two screens that could only ever be
        // filled in and never take effect.
        if (ApTransport.isAccessPoint(handler.address())) {
            show(handler, SCREEN_POWER, false);
            show(handler, SCREEN_HARDWARE, false);
        }
    }

    private void show(final DisplaySettingsFragment handler, final String key,
                      final boolean visible) {
        final Preference preference = handler.findPreference(key);
        if (preference != null) {
            preference.setVisible(visible);
        }
    }

    private void summary(final DisplaySettingsFragment handler, final String key,
                         final String value) {
        final Preference preference = handler.findPreference(key);
        if (preference != null && value != null && !value.isEmpty()) {
            ownSummary(preference, value);
        }
    }

    /**
     * Puts our own text on a preference, whatever the preference had in mind.
     * <p>
     * A list that was given {@code useSimpleSummaryProvider} in the layout answers
     * {@code setSummary} with {@code IllegalStateException: Preference already has a
     * SummaryProvider set} - it refuses to be told, because it means to say which entry it is
     * on. That threw the app out of the display settings every single time, on any display
     * whose content was a design, since a design is not one of the entries and the app has to
     * fill the line in itself. Dropping the provider first is what makes the line ours.
     */
    static void ownSummary(final Preference preference, final CharSequence text) {
        if (preference.getSummaryProvider() != null) {
            preference.setSummaryProvider(null);
        }
        preference.setSummary(text);
    }

    /** Hands a list back the job of saying which of its entries it is set to. */
    static void listSummary(final Preference preference) {
        if (preference instanceof ListPreference && preference.getSummaryProvider() == null) {
            ((ListPreference) preference).setSummaryProvider(
                    ListPreference.SimpleSummaryProvider.getInstance());
        }
    }

    /**
     * Which groups of values are switched on, by their labels rather than by their count: "3
     * of 4" says nothing, while "Weather - House" is the one line that describes the display.
     */
    private String groups(final Context context, final DisplaySettingsFragment handler) {
        final Preference preference = handler.findPreference(OEPLPrefs.PREF_READING_GROUPS);
        if (preference == null || preference.getSharedPreferences() == null) {
            return null;
        }
        final Set<String> chosen = OEPLPrefs.readingGroups(preference.getSharedPreferences());
        final String[] labels = context.getResources()
                .getStringArray(R.array.oepl_weather_reading_groups);
        final String[] values = context.getResources()
                .getStringArray(R.array.oepl_weather_reading_groups_values);
        final StringBuilder line = new StringBuilder();
        for (int i = 0; i < values.length && i < labels.length; i++) {
            if (!chosen.contains(values[i])) {
                continue;
            }
            if (line.length() > 0) {
                line.append(" · ");
            }
            line.append(labels[i]);
        }
        return line.length() == 0 ? context.getString(R.string.oepl_screen_unset)
                : line.toString();
    }

    /** "Rotation: automatic" - a choice with the name of the thing it is a choice about. */
    private String labelled(final DisplaySettingsFragment handler, final int titleRes,
                            final String key) {
        final String value = entry(handler, key);
        final Context context = handler.getContext();
        if (value == null || context == null) {
            return value;
        }
        return context.getString(titleRes) + ": " + value;
    }

    /** The label of a list preference's current choice, not its stored value. */
    /** "Berlin · 52.5200,13.4050", or null while nothing was picked from the list. */
    private String pickedPlace(final DisplaySettingsFragment handler) {
        final Preference preference = handler.findPreference(OEPLPrefs.PREF_PLACE_PICK);
        if (preference == null || preference.getSharedPreferences() == null) {
            return null;
        }
        final SharedPreferences prefs = preference.getSharedPreferences();
        final String name = OEPLPrefs.weatherPlaceName(prefs);
        return name.isEmpty() ? null : name + " · " + OEPLPrefs.weatherLocation(prefs);
    }

    private String entry(final DisplaySettingsFragment handler, final String key) {
        final ListPreference preference = handler.findPreference(key);
        if (preference == null || preference.getEntry() == null) {
            return null;
        }
        return preference.getEntry().toString();
    }

    private String text(final DisplaySettingsFragment handler, final String key,
                        final String fallback) {
        final Preference preference = handler.findPreference(key);
        if (preference == null || preference.getSharedPreferences() == null) {
            return null;
        }
        final String value = preference.getSharedPreferences().getString(key, "");
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private String firstLine(final String value) {
        if (value == null) {
            return null;
        }
        final int newline = value.indexOf('\n');
        return newline < 0 ? value : value.substring(0, newline).trim();
    }

    private String join(final String... parts) {
        final StringBuilder line = new StringBuilder();
        for (final String part : parts) {
            if (part == null || part.isEmpty()) {
                continue;
            }
            if (line.length() > 0) {
                line.append(" · ");
            }
            line.append(part);
        }
        return line.toString();
    }

    /** Nothing here is kept between two screens; the arrangement is worked out each time. */
    public Set<String> unchangedSummaries() {
        return Collections.emptySet();
    }
}
