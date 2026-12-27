package de.atc1441.oepllink.core;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * What Android currently lets this app do, and the shortest way to ask for the rest.
 * <p>
 * All of it is in one place because the questions are related in a way that is easy to miss: a
 * display that is never updated is almost never a Bluetooth problem, it is an alarm the system
 * was allowed to postpone or an app a vendor tool decided to put to sleep. The health screen
 * reads every one of these and says which it is.
 */
public final class Permissions {
    private static final Logger LOG = LoggerFactory.getLogger(Permissions.class);

    public static final int REQUEST_BLUETOOTH = 101;
    public static final int REQUEST_NOTIFICATIONS = 102;
    public static final int REQUEST_CALENDAR = 103;

    private Permissions() {
    }

    /** What has to be granted before a single display can be heard or reached. */
    public static String[] bluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[]{
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT};
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    public static boolean hasBluetooth(final Context context) {
        for (final String permission : bluetoothPermissions()) {
            if (ContextCompat.checkSelfPermission(context, permission)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    public static void askForBluetooth(final Activity activity) {
        final List<String> missing = new ArrayList<>();
        for (final String permission : bluetoothPermissions()) {
            if (ContextCompat.checkSelfPermission(activity, permission)
                    != PackageManager.PERMISSION_GRANTED) {
                missing.add(permission);
            }
        }
        if (!missing.isEmpty()) {
            ActivityCompat.requestPermissions(activity, missing.toArray(new String[0]),
                    REQUEST_BLUETOOTH);
        }
    }

    public static boolean hasNotifications(final Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        return ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public static void askForNotifications(final Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(activity,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQUEST_NOTIFICATIONS);
        }
    }

    public static boolean hasCalendar(final Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static void askForCalendar(final Activity activity) {
        ActivityCompat.requestPermissions(activity,
                new String[]{Manifest.permission.READ_CALENDAR}, REQUEST_CALENDAR);
    }

    /**
     * Whether the app is out of Android's battery optimisation.
     * <p>
     * This is the single setting that decides whether a display is updated on time. While the
     * app is optimised the system is free to hold an alarm back for as long as it likes, and on
     * a phone that has been asleep all night that is hours - which is exactly what a panel with
     * yesterday's weather on it looks like.
     */
    public static boolean ignoresBatteryOptimisation(final Context context) {
        try {
            final PowerManager power = context.getSystemService(PowerManager.class);
            return power != null && power.isIgnoringBatteryOptimizations(context.getPackageName());
        } catch (final Exception e) {
            return false;
        }
    }

    /** Asks for it directly, which Android allows for an app that says why in its manifest. */
    @SuppressWarnings("BatteryLife")
    public static void askToIgnoreBatteryOptimisation(final Activity activity) {
        try {
            activity.startActivity(new Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + activity.getPackageName())));
        } catch (final Exception e) {
            LOG.warn("could not ask about battery optimisation directly", e);
            openBatterySettings(activity);
        }
    }

    public static void openBatterySettings(final Context context) {
        try {
            context.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (final Exception e) {
            openAppSettings(context);
        }
    }

    /** Whether the app may set an alarm that goes off at the minute it was asked for. */
    public static boolean canScheduleExactAlarms(final Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        final AlarmManager alarms = context.getSystemService(AlarmManager.class);
        return alarms != null && alarms.canScheduleExactAlarms();
    }

    public static void askForExactAlarms(final Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        try {
            context.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + context.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (final Exception e) {
            openAppSettings(context);
        }
    }

    public static void openAppSettings(final Context context) {
        try {
            context.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (final Exception e) {
            LOG.warn("could not open the app's settings", e);
        }
    }

    public static void openNotificationSettings(final Context context) {
        try {
            context.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (final Exception e) {
            openAppSettings(context);
        }
    }

    public static void openNotificationAccess(final Context context) {
        try {
            context.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (final Exception e) {
            openAppSettings(context);
        }
    }

    /** Whether this is a phone whose maker adds a second layer of app hibernation. */
    public static boolean isSamsung() {
        return Build.MANUFACTURER != null
                && Build.MANUFACTURER.toLowerCase(java.util.Locale.ROOT).contains("samsung");
    }

    /**
     * Samsung's own screen, which decides separately from Android whether an app may run.
     * <p>
     * There is no permission to ask for and no way to read the state: the only thing an app can
     * do is take the user to the list and say what to do there. Device care calls it "sleeping
     * apps", and an app that lands in it stops being woken at all.
     */
    public static boolean openSleepingApps(final Context context) {
        final String[][] candidates = {
                {"com.samsung.android.lool",
                        "com.samsung.android.sm.ui.battery.BatteryActivity"},
                {"com.samsung.android.lool",
                        "com.samsung.android.sm.battery.ui.BatteryActivity"},
                {"com.samsung.android.sm",
                        "com.samsung.android.sm.ui.battery.BatteryActivity"},
        };
        for (final String[] candidate : candidates) {
            try {
                context.startActivity(new Intent()
                        .setClassName(candidate[0], candidate[1])
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (final Exception ignored) {
                // this phone spells it differently; try the next one
            }
        }
        openBatterySettings(context);
        return false;
    }
}
