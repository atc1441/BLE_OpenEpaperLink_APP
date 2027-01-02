package de.atc1441.oepllink.service;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.AppPrefs;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.ui.MainActivity;

/**
 * The service that keeps the app alive between two updates.
 * <p>
 * It does almost nothing by itself: the schedule is a set of alarms and the listening is done by
 * the Bluetooth controller, both of which outlive any process. What it is for is the one thing
 * neither of those can do - telling Android that this app has a reason to exist. A process that
 * is only ever woken by an alarm is a process the system is free to put in a bucket it rarely
 * leaves, and on a phone that also decides by itself to "put unused apps to sleep" the schedule
 * quietly stops after a day or two. A foreground service is the documented way to say otherwise,
 * and the notification it costs is kept as quiet as the platform allows.
 * <p>
 * It is also where the user sees what the app is up to, which is worth as much: the next time a
 * display is due, and a button to go and do it now.
 */
public class OeplService extends Service {
    private static final Logger LOG = LoggerFactory.getLogger(OeplService.class);

    private static final int NOTIFICATION_ID = 1337;

    public static final String ACTION_START = "de.atc1441.oepllink.service.START";
    public static final String ACTION_STOP = "de.atc1441.oepllink.service.STOP";
    public static final String ACTION_UPDATE_ALL = "de.atc1441.oepllink.service.UPDATE_ALL";

    /**
     * Request codes for this notification's two taps. They are named rather than written as
     * bare numbers because every pending intent of this app shares one space: two that point at
     * the same screen with the same request code are one object, and the one built later
     * overwrites the other's extras. {@link UpdateCheck#TAP_REQUEST} has to stay out of the way
     * of the first of these for exactly that reason.
     */
    static final int OPEN_REQUEST = 0;
    static final int UPDATE_ALL_REQUEST = 1;

    private static volatile boolean running;
    private static volatile boolean inForeground;

    /** Whether the service is up, which the health screen reports. */
    public static boolean isRunning() {
        return running;
    }

    /**
     * Whether Android actually let the service into the foreground. On a first run the service
     * starts before the person has allowed notifications, and that attempt fails; nothing used
     * to try again, so the service stayed an ordinary one until the app was killed. Every screen
     * checks this when it comes forward and asks again if the answer is no.
     */
    public static boolean isInForeground() {
        return inForeground;
    }

    /** Starts it, unless the user has switched it off. */
    public static void start(final Context context) {
        if (!AppPrefs.backgroundService()) {
            LOG.info("the background service is switched off");
            return;
        }
        try {
            final Intent intent = new Intent(context, OeplService.class).setAction(ACTION_START);
            context.startForegroundService(intent);
        } catch (final Exception e) {
            // Android refuses a foreground service started from the background in some states.
            // The alarms do the actual work and keep running, so this is a note rather than a
            // failure: the service comes back the next time a screen is opened.
            LOG.warn("could not start the background service", e);
        }
    }

    public static void stop(final Context context) {
        try {
            context.stopService(new Intent(context, OeplService.class));
        } catch (final Exception e) {
            LOG.debug("could not stop the service", e);
        }
    }

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            refresh();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        final LocalBroadcastManager local = LocalBroadcastManager.getInstance(this);
        local.registerReceiver(changes, new IntentFilter(OeplDisplay.ACTION_CHANGED));
        local.registerReceiver(changes, new IntentFilter(Displays.ACTION_LIST_CHANGED));
        LOG.info("the background service is up");
    }

    @Override
    public int onStartCommand(@Nullable final Intent intent, final int flags, final int startId) {
        final String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            LOG.info("stopping on request");
            stopSelf();
            return START_NOT_STICKY;
        }
        goToForeground();
        if (ACTION_UPDATE_ALL.equals(action)) {
            updateEverything();
        }
        // the schedule is restored on every start, because a start is also what a reboot, an
        // update and a process that was recycled look like
        UpdateScheduler.rescheduleAll(this, UpdateScheduler.REASON_BOOT);
        Watchdog.schedule(this);
        return START_STICKY;
    }

    private void goToForeground() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, build(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            } else {
                startForeground(NOTIFICATION_ID, build());
            }
            inForeground = true;
        } catch (final Exception e) {
            inForeground = false;
            LOG.error("Android would not let the service into the foreground", e);
            // And then it must not stay standing. A service that was started with
            // startForegroundService and does not reach the foreground within a few seconds is
            // killed by the system with a crash of its own - the app disappears, with whatever
            // was on screen. Stopping here instead leaves the alarms, which do the actual work,
            // and every screen asks again when it comes forward.
            try {
                stopSelf();
            } catch (final Exception ignored) {
                // already on the way down
            }
        }
    }

    private void refresh() {
        if (!running) {
            return;
        }
        try {
            final android.app.NotificationManager manager =
                    getSystemService(android.app.NotificationManager.class);
            if (manager != null) {
                manager.notify(NOTIFICATION_ID, build());
            }
        } catch (final Exception e) {
            LOG.debug("could not refresh the service notification", e);
        }
    }

    /**
     * The notification itself: how the panels stand, and either what is happening right now or
     * when the next thing is due.
     * <p>
     * Folded up it is one line, and that line leads with the panels that have stopped being
     * heard from - see {@link ServiceNotice}, which is also where the longer version opened out
     * in the shade comes from.
     */
    private Notification build() {
        final ServiceNotice notice = ServiceNotice.take();
        final int count = Displays.count();
        final String displays = getResources().getQuantityString(
                R.plurals.service_displays, count, count);

        final PendingIntent open = PendingIntent.getActivity(this, OPEN_REQUEST,
                new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        final PendingIntent updateAll = PendingIntent.getService(this, UPDATE_ALL_REQUEST,
                new Intent(this, OeplService.class).setAction(ACTION_UPDATE_ALL),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, App.CHANNEL_SERVICE)
                .setSmallIcon(R.drawable.ic_stat_oepl)
                .setContentTitle(getString(R.string.service_title, displays))
                .setContentText(notice.line(this))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(notice.detail(this)))
                .setColor(androidx.core.content.ContextCompat.getColor(this, notice.colour()))
                .setContentIntent(open)
                .addAction(R.drawable.ic_refresh, getString(R.string.service_update_all),
                        updateAll)
                .setOngoing(true)
                .setSilent(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build();
    }

    /** Goes round every display at once, which is what the notification's button asks for. */
    private void updateEverything() {
        for (final OeplDisplay display : Displays.all()) {
            UpdateScheduler.requestUpdateNow(this, display);
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        inForeground = false;
        try {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(changes);
        } catch (final Exception e) {
            LOG.debug("could not unregister the change receiver", e);
        }
        LOG.info("the background service is down");
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(final Intent intent) {
        return null;
    }
}
