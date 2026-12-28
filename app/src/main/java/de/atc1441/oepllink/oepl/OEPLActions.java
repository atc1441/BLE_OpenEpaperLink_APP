package de.atc1441.oepllink.oepl;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.OeplDisplay;

/**
 * The one-off things a display can be asked to do: blink its LED, restart, go to sleep.
 * <p>
 * None of them is a setting, and none of them can simply be sent: the display is unreachable
 * almost all of the time and answers for a few seconds when it feels like it. So an action is
 * written down here and carried out the next time the display is on the air, which is either
 * right now - it happens to be connected - or in the next few seconds, because asking for one
 * also asks the scheduler to go and fetch the display.
 * <p>
 * Written down rather than held in memory on purpose: the service is started and stopped around
 * every connection, and an action that only existed in a field would be lost between pressing
 * the button and the display answering.
 */
public final class OEPLActions {

    /** Flash the LED, so that one display out of a shelf full of them can be pointed at. */
    public static final String BLINK = "blink";
    /** Restart, which is also how a display that was sent to sleep is brought back. */
    public static final String REBOOT = "reboot";
    /** Stop the radio and the screen until the display is woken by hand. */
    public static final String SLEEP = "sleep";

    /** Written into the display's own settings, so it survives the service being restarted. */
    static final String PENDING = "oepl_weather_pending_actions";

    /**
     * The order they are carried out in, whatever order they were asked for in: the two that
     * end the connection go last, or everything behind them would be lost.
     */
    private static final List<String> ORDER =
            Collections.unmodifiableList(Arrays.asList(BLINK, REBOOT, SLEEP));

    private OEPLActions() {
    }

    /**
     * Asks a display to do something, now or as soon as it answers.
     *
     * @return true when the display is connected and it is being done straight away.
     */
    public static boolean request(final Context context, final OeplDisplay device,
                                  final String action) {
        arm(App.getDeviceSpecificSharedPrefs(device.getAddress()), action);
        if (de.atc1441.oepllink.ble.LinkManager.isConnected(device.getAddress())) {
            de.atc1441.oepllink.ble.TagSession.settingChanged(context, device,
                    OEPLPrefs.PREF_ACTION);
            return true;
        }
        de.atc1441.oepllink.service.UpdateScheduler.requestUpdateNow(context, device);
        return false;
    }

    /**
     * Asks a display to blink one particular pattern, rather than its own.
     *
     * @return true when the display is connected and it is being done straight away.
     */
    public static boolean requestBlink(final Context context, final OeplDisplay device,
                                       final byte[] pattern) {
        OEPLPrefs.blinkOnceWith(device.getAddress(), pattern);
        return request(context, device, BLINK);
    }

    /** Writes the action down, without deciding when it is carried out. */
    public static void arm(final SharedPreferences prefs, final String action) {
        if (!ORDER.contains(action)) {
            return;
        }
        final List<String> pending = read(prefs);
        if (pending.contains(action)) {
            return; // asked for twice before the display answered once
        }
        pending.add(action);
        prefs.edit().putString(PENDING, join(pending)).apply();
    }

    /** Whether this display is waiting to be fetched for something other than a picture. */
    public static boolean pending(final SharedPreferences prefs) {
        return !read(prefs).isEmpty();
    }

    /**
     * What this display still owes, in the order it will be done, so a screen can say so.
     * <p>
     * Pressing one of these buttons is normally followed by nothing visible - the display is
     * asleep and answers when it feels like it - and a screen that cannot name what is
     * outstanding looks exactly as it did before the button was pressed.
     */
    public static List<String> waiting(final SharedPreferences prefs) {
        final List<String> pending = read(prefs);
        final List<String> sorted = new ArrayList<>();
        for (final String action : ORDER) {
            if (pending.contains(action)) {
                sorted.add(action);
            }
        }
        return sorted;
    }

    /** Takes the list and clears it, in the order the commands have to be sent in. */
    public static List<String> drain(final String address) {
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        final List<String> pending = read(prefs);
        if (pending.isEmpty()) {
            return pending;
        }
        prefs.edit().remove(PENDING).apply();
        final List<String> sorted = new ArrayList<>();
        for (final String action : ORDER) {
            if (pending.contains(action)) {
                sorted.add(action);
            }
        }
        return sorted;
    }

    /** Forgets what a display was asked to do, after it has answered or been given up on. */
    public static void forget(final String address) {
        App.getDeviceSpecificSharedPrefs(address).edit().remove(PENDING).apply();
    }

    private static List<String> read(final SharedPreferences prefs) {
        final String stored = prefs.getString(PENDING, "");
        final List<String> actions = new ArrayList<>();
        for (final String action : stored.split(",")) {
            if (ORDER.contains(action)) {
                actions.add(action);
            }
        }
        return actions;
    }

    private static String join(final List<String> actions) {
        final StringBuilder out = new StringBuilder();
        for (final String action : actions) {
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(action);
        }
        return out.toString();
    }
}
