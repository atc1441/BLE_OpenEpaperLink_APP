package de.atc1441.oepllink.core;

import android.app.NotificationManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Short messages to the person using the app: a toast when a screen is open, a notification
 * when nothing is.
 * <p>
 * Nearly all of this is called from the Bluetooth thread or from an alarm, so every toast is
 * handed to the main thread first - a toast posted from anywhere else is silently dropped.
 */
public final class Notify {
    private static final Logger LOG = LoggerFactory.getLogger(Notify.class);

    public static final int INFO = 1;
    public static final int WARN = 2;
    public static final int ERROR = 3;

    /** The notification a running transfer updates, so there is never more than one. */
    public static final int NOTIFICATION_ID_TRANSFER = 4711;
    public static final String ACTION_SET_PROGRESS_BAR = "de.atc1441.oepllink.PROGRESS";
    public static final String PROGRESS_BAR_PROGRESS = "progress";
    public static final String PROGRESS_BAR_TEXT = "text";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Notify() {
    }

    public static void toast(final String message, final int duration, final int severity) {
        toast(message, duration, severity, null);
    }

    public static void toast(final String message, final int duration, final int severity,
                             @Nullable final Throwable cause) {
        if (message == null || message.trim().isEmpty()) {
            return;
        }
        if (severity >= WARN) {
            LOG.warn("{}", message, cause);
        } else {
            LOG.info("{}", message);
        }
        final int length = duration > 3000 ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT;
        MAIN.post(() -> {
            try {
                Toast.makeText(App.getContext(), message, length).show();
            } catch (final Exception e) {
                LOG.debug("could not show a toast", e);
            }
        });
    }

    /** The same message where a screen may not be open: it goes into the status bar. */
    public static void alert(final Context context, final String title, final String message) {
        final NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        manager.notify(message.hashCode(), new NotificationCompat.Builder(context,
                App.CHANNEL_ALERT)
                .setSmallIcon(R.drawable.ic_stat_oepl)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .build());
    }

    /**
     * The same, with a fixed id so it replaces itself rather than stacking up, and with
     * somewhere to go when it is tapped.
     */
    public static void say(final Context context, final int id, final String title,
            final String message, final android.app.PendingIntent tap) {
        final NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        manager.notify(id, new NotificationCompat.Builder(context, App.CHANNEL_ALERT)
                .setSmallIcon(R.drawable.ic_stat_oepl)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build());
    }

    public static void removeNotification(final int id, final Context context) {
        final NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.cancel(id);
        }
    }
}
