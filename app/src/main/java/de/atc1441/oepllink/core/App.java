package de.atc1441.oepllink.core;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.preference.PreferenceManager;

import java.util.HashMap;
import java.util.Map;

import de.atc1441.oepllink.core.log.Journal;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * The application itself, and the one place that hands out a context and a settings store.
 * <p>
 * Every display keeps its own settings file, named after its address, so that two panels in the
 * same flat can show entirely different things without sharing a single key. The files are
 * cached here because they are opened from the Bluetooth thread, from alarms and from the user
 * interface, often several times inside one second.
 */
public class App extends Application {
    private static final Logger LOG = LoggerFactory.getLogger(App.class);

    /** The ongoing notification that keeps the app alive in the background. */
    public static final String CHANNEL_SERVICE = "oepl_service";
    /** What a display is doing right now: sending a picture, a firmware, a command. */
    public static final String CHANNEL_PROGRESS = "oepl_progress";
    /** Something went wrong and is worth telling about. */
    public static final String CHANNEL_ALERT = "oepl_alert";

    private static App instance;
    private static final Map<String, SharedPreferences> DEVICE_PREFS = new HashMap<>();

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        // Before anything else, so that a crash on the way up is recorded too.
        // The journal first: from here on every line the app logs is also on its own disk,
        // which is the only place it can be read back from a phone without a cable.
        Journal.open(this, CrashLog.version(this));
        CrashLog.install(this);
        createChannels();
        Displays.load(this);
        // The designs the app brings with it, written out once each. Cheap enough to do here:
        // eighteen small files, and only on the start that first offers them - every later
        // start finds them all noted and does nothing at all.
        try {
            de.atc1441.oepllink.design.DesignSamples.install(this);
        } catch (final Exception e) {
            LOG.warn("could not put the app's own designs on the shelf", e);
        }
    }

    public static App app() {
        return instance;
    }

    public static Context getContext() {
        return instance;
    }

    /** The app's own settings: units, background behaviour, everything not per display. */
    public static SharedPreferences getPrefs() {
        return PreferenceManager.getDefaultSharedPreferences(instance);
    }

    /** One settings file per display, so nothing is shared between two panels. */
    public static synchronized SharedPreferences getDeviceSpecificSharedPrefs(
            final String address) {
        SharedPreferences prefs = DEVICE_PREFS.get(address);
        if (prefs == null) {
            prefs = instance.getSharedPreferences(fileFor(address), MODE_PRIVATE);
            DEVICE_PREFS.put(address, prefs);
        }
        return prefs;
    }

    /** The settings file's name, which is also what a backup of one display looks like. */
    public static String fileFor(final String address) {
        return "display_" + address.replace(":", "").toLowerCase(java.util.Locale.ROOT);
    }

    /** Drops a display's settings when it is removed, so a re-pair starts clean. */
    public static synchronized void forgetDeviceSpecificPrefs(final String address) {
        getDeviceSpecificSharedPrefs(address).edit().clear().apply();
        DEVICE_PREFS.remove(address);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            instance.deleteSharedPreferences(fileFor(address));
        }
    }

    private void createChannels() {
        final NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        final NotificationChannel service = new NotificationChannel(CHANNEL_SERVICE,
                getString(de.atc1441.oepllink.R.string.channel_service),
                NotificationManager.IMPORTANCE_MIN);
        service.setDescription(getString(de.atc1441.oepllink.R.string.channel_service_about));
        service.setShowBadge(false);
        manager.createNotificationChannel(service);

        final NotificationChannel progress = new NotificationChannel(CHANNEL_PROGRESS,
                getString(de.atc1441.oepllink.R.string.channel_progress),
                NotificationManager.IMPORTANCE_LOW);
        progress.setShowBadge(false);
        manager.createNotificationChannel(progress);

        final NotificationChannel alert = new NotificationChannel(CHANNEL_ALERT,
                getString(de.atc1441.oepllink.R.string.channel_alert),
                NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(alert);
    }
}
