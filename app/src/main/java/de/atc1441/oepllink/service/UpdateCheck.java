package de.atc1441.oepllink.service;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.AppPrefs;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.net.AppUpdates;

/**
 * Asks the release page every few hours whether there is a newer build, and says so once when
 * there is.
 * <p>
 * It is a job rather than an alarm on purpose: it does not matter at all when this runs, only
 * that it runs eventually and on a connection the phone was going to use anyway. The system is
 * free to fold it into whatever else it was already waking for, which is the whole point - an
 * app that cannot update itself still should not cost a person any battery asking about it.
 */
public class UpdateCheck extends Worker {
    private static final Logger LOG = LoggerFactory.getLogger(UpdateCheck.class);
    private static final String NAME = "oepl-update-check";

    /** The notification that says a newer build exists; its own id, so it replaces itself. */
    public static final int NOTIFICATION_ID = 4713;

    public UpdateCheck(final Context context, final WorkerParameters parameters) {
        super(context, parameters);
    }

    public static void schedule(final Context context) {
        try {
            final WorkManager work = WorkManager.getInstance(context);
            if (!AppPrefs.checkForUpdates()) {
                work.cancelUniqueWork(NAME);
                return;
            }
            work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP,
                    new PeriodicWorkRequest.Builder(UpdateCheck.class,
                            AppUpdates.GOOD_FOR_MILLIS, TimeUnit.MILLISECONDS)
                            .setConstraints(new Constraints.Builder()
                                    .setRequiredNetworkType(NetworkType.CONNECTED)
                                    .build())
                            .build());
        } catch (final Exception e) {
            LOG.warn("could not schedule the update check", e);
        }
    }

    @Override
    public Result doWork() {
        look(getApplicationContext(), true);
        return Result.success();
    }

    /**
     * Looks once, and tells the person when there is something new and this version has not
     * been mentioned before. Must not run on the main thread.
     *
     * @param notify whether to raise a notification, which a check started by the person
     *               themselves does not need - they are looking at the answer already
     * @return the newer release, or null
     */
    public static AppUpdates.Release look(final Context context, final boolean notify) {
        if (!AppPrefs.checkForUpdates()) {
            return null;
        }
        final AppUpdates.Release release = AppUpdates.check(context);
        if (release == null) {
            return null;
        }
        LOG.info("there is a newer build: {}", release.version);
        if (notify && !AppUpdates.alreadyMentioned(release.version)) {
            tell(context, release);
            AppUpdates.rememberMentioning(release.version);
        }
        return release;
    }

    private static void tell(final Context context, final AppUpdates.Release release) {
        try {
            final Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(release.page));
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            final PendingIntent pending = PendingIntent.getActivity(context, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notify.say(context, NOTIFICATION_ID,
                    context.getString(R.string.update_available_title),
                    context.getString(R.string.update_available_body, release.version,
                            AppUpdates.installedVersion(context)),
                    pending);
        } catch (final Exception e) {
            LOG.warn("could not raise the update notification", e);
        }
    }
}
