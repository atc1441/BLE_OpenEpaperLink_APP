package de.atc1441.oepllink.service;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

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
import de.atc1441.oepllink.ui.MainActivity;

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

    /**
     * The request code for the tap, which has to be this app's own and nobody else's.
     * <p>
     * Two pending intents count as the same one when their intents match on action, data and
     * component - extras are not looked at - and the same request code then means the same
     * object, whose extras the later of the two overwrites. The ongoing notification points at
     * the same screen from the same app, so sharing a request code with it meant the service's
     * next rebuild quietly stripped the mark off this one and the tap opened an ordinary list.
     */
    static final int TAP_REQUEST = NOTIFICATION_ID;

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

    /**
     * Where a tap on the update notification goes: the app's own screen, with the mark that
     * tells it to put the offer up at once. Clearing the top matters because the app may well
     * be open on some other screen, and the offer belongs in front of the list, not behind it.
     */
    static Intent tapIntent(final Context context) {
        return new Intent(context, MainActivity.class)
                .putExtra(MainActivity.EXTRA_SHOW_UPDATE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }

    /**
     * Says there is a newer build, and sends the tap into the app rather than to a browser.
     * <p>
     * The release page was the wrong place to land: the app can fetch the file and hand it to
     * the installer itself, so a tap that ends in GitHub's file list asks somebody to do by
     * hand what they had just asked the app to do. The page is still one button away in the
     * dialog that comes up, for reading what actually changed.
     */
    private static void tell(final Context context, final AppUpdates.Release release) {
        try {
            final PendingIntent pending = PendingIntent.getActivity(context, TAP_REQUEST,
                    tapIntent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            // A release without a file attached cannot be fetched, so the notification does
            // not promise it: there the tap leads to the page and nothing else.
            final boolean hasFile = release.file != null && !release.file.isEmpty();
            Notify.say(context, NOTIFICATION_ID,
                    context.getString(R.string.update_available_title),
                    context.getString(hasFile
                                    ? R.string.update_available_notice
                                    : R.string.update_available_body,
                            release.version, AppUpdates.installedVersion(context)),
                    pending);
        } catch (final Exception e) {
            LOG.warn("could not raise the update notification", e);
        }
    }
}
