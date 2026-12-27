package de.atc1441.oepllink.service;

import android.content.Context;

import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * The net under everything else.
 * <p>
 * The schedule is a set of alarms, and an alarm survives the process being recycled - but it does
 * not survive every way an app can be stopped. A phone that force-stopped the app, a system
 * update, or one of the vendor "optimisations" that clear an app's alarms outright all leave a
 * display that is never asked for anything again, and nothing in the app would notice.
 * <p>
 * So there is one more thing, as rarely as Android allows and costing nothing when everything is
 * in order: a periodic job that puts the service back and arms whatever alarm is missing. Work
 * scheduled this way is restored after a reboot and after an update by the system itself, which
 * is exactly the property wanted here.
 */
public class Watchdog extends Worker {
    private static final Logger LOG = LoggerFactory.getLogger(Watchdog.class);
    private static final String NAME = "oepl-watchdog";

    public Watchdog(final Context context, final WorkerParameters parameters) {
        super(context, parameters);
    }

    public static void schedule(final Context context) {
        try {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    new PeriodicWorkRequest.Builder(Watchdog.class, 30, TimeUnit.MINUTES)
                            .build());
        } catch (final Exception e) {
            LOG.warn("could not schedule the watchdog", e);
        }
    }

    @Override
    public Result doWork() {
        LOG.debug("watchdog: checking that the schedule is still armed");
        OeplService.start(getApplicationContext());
        UpdateScheduler.rescheduleAll(getApplicationContext(), "watchdog");
        return Result.success();
    }
}
