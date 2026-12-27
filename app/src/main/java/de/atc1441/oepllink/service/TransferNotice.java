package de.atc1441.oepllink.service;

import android.app.NotificationManager;
import android.content.Context;

import androidx.core.app.NotificationCompat;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Notify;

/**
 * The one notification a running transfer updates.
 * <p>
 * A picture takes a second or two and a firmware takes minutes, and both hold the phone's radio
 * while they run - so there is something to show for it. It is deliberately a single
 * notification: two panels updated at once would otherwise leave two bars behind, and the one
 * that finished second would clear only its own.
 */
public final class TransferNotice {
    private TransferNotice() {
    }

    public static void show(final Context context, final String display, final String what,
                            final int percent) {
        final NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        final NotificationCompat.Builder notice = new NotificationCompat.Builder(context,
                App.CHANNEL_PROGRESS)
                .setSmallIcon(R.drawable.ic_stat_oepl)
                .setContentTitle(display)
                .setContentText(what)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setSilent(true);
        if (percent > 0) {
            notice.setProgress(100, Math.min(100, percent), false);
        } else {
            notice.setProgress(0, 0, true);
        }
        try {
            manager.notify(Notify.NOTIFICATION_ID_TRANSFER, notice.build());
        } catch (final SecurityException ignored) {
            // notifications are not allowed, which costs nothing but this line
        }
    }

    public static void clear(final Context context) {
        Notify.removeNotification(Notify.NOTIFICATION_ID_TRANSFER, context);
    }
}
