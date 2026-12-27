package de.atc1441.oepllink.service;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanResult;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.oepl.OEPLStatusStore;
import de.atc1441.oepllink.core.log.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything that can wake the app on a weather display's behalf arrives here: the update alarm,
 * a batch of advertisements the Bluetooth controller collected while the phone slept, a reboot,
 * and Bluetooth being switched back on.
 * <p>
 * The work is done on a thread while the broadcast is held open with {@code goAsync}, which keeps
 * both the process and the CPU alive for it. That matters because the whole point of this device
 * is that the app is not running: by the time the alarm goes off there is usually no activity, no
 * connection and no service, and a plain {@code onReceive} would be cut off long before the
 * weather had been fetched.
 */
public class UpdateReceiver extends BroadcastReceiver {
    private static final Logger LOG = LoggerFactory.getLogger(UpdateReceiver.class);

    @Override
    public void onReceive(final Context context, final Intent intent) {
        final String action = intent.getAction();
        if (action == null) {
            return;
        }
        final Context application = context.getApplicationContext();

        switch (action) {
            case UpdateScheduler.ACTION_UPDATE: {
                final String address = intent.getStringExtra(UpdateScheduler.EXTRA_ADDRESS);
                final String reason = intent.getStringExtra(UpdateScheduler.EXTRA_REASON);
                if (address == null) {
                    return;
                }
                inBackground(() -> UpdateScheduler.run(application, address,
                        reason != null ? reason : UpdateScheduler.REASON_TIMER));
                return;
            }
            case UpdateScheduler.ACTION_ADVERTISEMENT: {
                final String address = intent.getStringExtra(UpdateScheduler.EXTRA_ADDRESS);
                if (address == null) {
                    return;
                }
                final int error = intent.getIntExtra(
                        BluetoothLeScanner.EXTRA_ERROR_CODE, 0);
                if (error != 0) {
                    LOG.warn("background listening for {} stopped with error {}", address, error);
                    // the registration is gone, so put it back on the next occasion
                    OEPLStatusStore.recordOpportunistic(address, false);
                    inBackground(() ->
                            UpdateScheduler.registerAdvertisementScan(application, address));
                    return;
                }
                final List<ScanResult> results = results(intent);
                if (results.isEmpty()) {
                    return;
                }
                inBackground(() ->
                        UpdateScheduler.onAdvertisements(application, address, results));
                return;
            }
            case Intent.ACTION_BOOT_COMPLETED:
            case Intent.ACTION_MY_PACKAGE_REPLACED:
                // the service comes back first: it is what holds the schedule together, and a
                // reboot is the one moment where nothing of ours is running at all
                OeplService.start(application);
                inBackground(() -> UpdateScheduler.rescheduleAll(application,
                        UpdateScheduler.REASON_BOOT));
                return;
            case BluetoothAdapter.ACTION_STATE_CHANGED:
                if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                        == BluetoothAdapter.STATE_ON) {
                    // a scan registration does not survive the adapter going down
                    inBackground(() -> UpdateScheduler.rescheduleAll(application,
                            UpdateScheduler.REASON_BLUETOOTH));
                }
                return;
            default:
                LOG.debug("ignoring {}", action);
        }
    }

    private static List<ScanResult> results(final Intent intent) {
        final List<ScanResult> list = intent.getParcelableArrayListExtra(
                BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT);
        return list != null ? list : new ArrayList<>();
    }

    /** Runs the work off the main thread while holding the broadcast open for it. */
    private void inBackground(final Runnable work) {
        final PendingResult pending = goAsync();
        final Thread thread = new Thread(() -> {
            try {
                work.run();
            } catch (final Exception e) {
                LOG.error("a display update failed", e);
            } finally {
                pending.finish();
            }
        }, "oepl-update-receiver");
        thread.setDaemon(true);
        thread.start();
    }
}
