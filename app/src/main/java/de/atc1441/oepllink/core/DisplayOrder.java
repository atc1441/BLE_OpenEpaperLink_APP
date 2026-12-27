package de.atc1441.oepllink.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLStatusStore;

/**
 * Puts the list of displays in the order the person asked for.
 * <p>
 * The order a panel was added in is a fine default for two or three of them and useless for a
 * dozen: the one that is flat, or the one that has not been updated since yesterday, is buried
 * somewhere in the middle. So the list can be sorted by the things that make a display worth
 * looking at, and any of them can be pinned to the top regardless.
 * <p>
 * Every mode breaks ties by name, so a list never shuffles about between two draws, and a
 * display that has no reading yet sorts last rather than first - "no signal at all" should not
 * outrank a weak one.
 */
public final class DisplayOrder {

    /** Added first stays first, and can be rearranged by dragging. */
    public static final String MANUAL = "manual";
    /** By the name on the card, the way a phone book runs. */
    public static final String NAME = "name";
    /** The one updated most recently first. */
    public static final String UPDATED = "updated";
    /** The one heard most recently first. */
    public static final String HEARD = "heard";
    /** The strongest signal first. */
    public static final String SIGNAL = "signal";
    /** The emptiest cell first, because that is the one that needs a hand. */
    public static final String BATTERY = "battery";

    private DisplayOrder() {
    }

    /** The displays, in the order that is set. */
    public static List<OeplDisplay> sorted(final Context context) {
        return sorted(Displays.all(), AppPrefs.displayOrder(), AppPrefs.favouritesFirst());
    }

    /**
     * The sorting itself, with nothing read from the app's own state, so a test can hand it a
     * list and an order and check what comes back.
     */
    public static List<OeplDisplay> sorted(final List<OeplDisplay> displays, final String order,
            final boolean favouritesFirst) {
        final List<OeplDisplay> list = new ArrayList<>(displays);
        if (!MANUAL.equals(order)) {
            Collections.sort(list, (left, right) -> compare(left, right, order));
        }
        if (favouritesFirst) {
            // A stable sort, so inside each of the two groups the order just chosen survives.
            Collections.sort(list, (left, right) ->
                    Boolean.compare(right.isFavourite(), left.isFavourite()));
        }
        return list;
    }

    private static int compare(final OeplDisplay left, final OeplDisplay right,
            final String order) {
        final int result;
        switch (order) {
            case UPDATED:
                result = Long.compare(stamp(right, OEPLPrefs.LAST_UPDATE_MILLIS),
                        stamp(left, OEPLPrefs.LAST_UPDATE_MILLIS));
                break;
            case HEARD:
                result = Long.compare(stamp(right, OEPLStatusStore.LAST_ADVERT_MILLIS),
                        stamp(left, OEPLStatusStore.LAST_ADVERT_MILLIS));
                break;
            case SIGNAL:
                // dBm is negative and closer to zero is better, and a display with no reading
                // has 0, which would make it the strongest of all. Hence the floor.
                result = Integer.compare(signal(right), signal(left));
                break;
            case BATTERY:
                result = Integer.compare(battery(left), battery(right));
                break;
            case NAME:
            default:
                result = 0;
                break;
        }
        return result != 0 ? result : byName(left, right);
    }

    private static int byName(final OeplDisplay left, final OeplDisplay right) {
        final Collator collator = Collator.getInstance(Locale.getDefault());
        collator.setStrength(Collator.SECONDARY); // "Ofen" and "Öfen" belong next to each other
        return collator.compare(left.getAliasOrName(), right.getAliasOrName());
    }

    private static long stamp(final OeplDisplay display, final String key) {
        return prefs(display).getLong(key, 0L);
    }

    private static int signal(final OeplDisplay display) {
        final int rssi = prefs(display).getInt(OEPLStatusStore.LAST_RSSI, 0);
        return rssi == 0 ? Integer.MIN_VALUE : rssi;
    }

    private static int battery(final OeplDisplay display) {
        final int millivolts = prefs(display).getInt(OEPLPrefs.LAST_BATTERY_MV, 0);
        return millivolts <= 0 ? Integer.MAX_VALUE : millivolts;
    }

    private static SharedPreferences prefs(final OeplDisplay display) {
        return App.getDeviceSpecificSharedPrefs(display.getAddress());
    }
}
