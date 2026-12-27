package de.atc1441.oepllink.core;

import android.content.SharedPreferences;

/**
 * The settings that belong to the app rather than to one display: units, whether the panels are
 * labelled with their own name, and how hard the app works to stay alive in the background.
 */
public final class AppPrefs {
    /** Fahrenheit instead of celsius, for everything drawn on a panel. */
    public static final String PREF_FAHRENHEIT = "pref_app_fahrenheit";
    /** Writes each display's Bluetooth name into the corner of its card, to tell them apart. */
    public static final String PREF_NAME_TAGS = "pref_app_name_tags";
    /** Keeps the background service running, which is what makes the schedule reliable. */
    public static final String PREF_BACKGROUND_SERVICE = "pref_app_background_service";
    /** Reads the phone's notifications, for the cards that show them. */
    public static final String PREF_READ_NOTIFICATIONS = "pref_app_read_notifications";
    /** Whether the service notification is kept as quiet as the system allows. */
    public static final String PREF_QUIET_NOTIFICATION = "pref_app_quiet_notification";
    /** The theme: follow the system, or force light or dark. */
    public static final String PREF_ACCESS_POINT = "pref_access_point";
    public static final String PREF_THEME = "pref_app_theme";
    /** How the display list is ordered: see {@link DisplayOrder}. */
    public static final String PREF_DISPLAY_ORDER = "pref_app_display_order";
    /** Whether the ones marked as favourites are lifted above the rest. */
    public static final String PREF_FAVOURITES_FIRST = "pref_app_favourites_first";
    /** Whether the app asks the release page now and then whether a newer build exists. */
    public static final String PREF_CHECK_FOR_UPDATES = "pref_app_check_for_updates";

    private AppPrefs() {
    }

    public static SharedPreferences prefs() {
        return App.getPrefs();
    }

    public static boolean fahrenheit() {
        return prefs().getBoolean(PREF_FAHRENHEIT, false);
    }

    public static boolean showNameTags() {
        return prefs().getBoolean(PREF_NAME_TAGS, false);
    }

    public static boolean backgroundService() {
        return prefs().getBoolean(PREF_BACKGROUND_SERVICE, true);
    }

    public static boolean readNotifications() {
        return prefs().getBoolean(PREF_READ_NOTIFICATIONS, false);
    }

    public static String displayOrder() {
        return prefs().getString(PREF_DISPLAY_ORDER, DisplayOrder.MANUAL);
    }

    public static void setDisplayOrder(final String order) {
        prefs().edit().putString(PREF_DISPLAY_ORDER, order).apply();
    }

    public static boolean favouritesFirst() {
        return prefs().getBoolean(PREF_FAVOURITES_FIRST, true);
    }

    public static void setFavouritesFirst(final boolean first) {
        prefs().edit().putBoolean(PREF_FAVOURITES_FIRST, first).apply();
    }

    public static boolean checkForUpdates() {
        return prefs().getBoolean(PREF_CHECK_FOR_UPDATES, true);
    }

    public static String theme() {
        return prefs().getString(PREF_THEME, "system");
    }

    /**
     * Where the OpenEPaperLink access point lives, as it was typed in - a host, an address,
     * with or without a scheme. Empty when there is none, which is the usual case: most people
     * will only ever talk to their displays over Bluetooth.
     */
    public static String accessPointUrl() {
        return prefs().getString(PREF_ACCESS_POINT, "");
    }
}
