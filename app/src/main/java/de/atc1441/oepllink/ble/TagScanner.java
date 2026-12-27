package de.atc1441.oepllink.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.Advertisement;
import de.atc1441.oepllink.oepl.OEPLProtocol;
import de.atc1441.oepllink.service.UpdateScheduler;

/**
 * Listens for displays, for the screen that adds one.
 * <p>
 * A tag is recognised by what it broadcasts rather than by its name: the manufacturer block it
 * carries says what hardware it is, what firmware it runs and how much is left in its cell, all
 * of which is worth showing before anybody decides to add it. A tag that is asleep says nothing
 * at all, which is why this is a scan somebody starts and watches rather than something the app
 * does by itself.
 */
@SuppressLint("MissingPermission")
public class TagScanner {
    private static final Logger LOG = LoggerFactory.getLogger(TagScanner.class);

    /** One display that was heard, and the last thing it said. */
    public static class Found {
        public final String address;
        public String name;
        public int rssi;
        public long heardAt;
        public Advertisement advertisement;

        Found(final String address) {
            this.address = address;
        }
    }

    public interface Listener {
        void onFound(List<Found> all);

        void onFailed(int errorCode);
    }

    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final java.util.LinkedHashMap<String, Found> found = new java.util.LinkedHashMap<>();
    private boolean scanning;

    public TagScanner(final Context context, final Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    public boolean isScanning() {
        return scanning;
    }

    public List<Found> results() {
        return new ArrayList<>(found.values());
    }

    public void start() {
        final BluetoothLeScanner scanner = scanner();
        if (scanner == null) {
            listener.onFailed(ScanCallback.SCAN_FAILED_INTERNAL_ERROR);
            return;
        }
        if (scanning) {
            return;
        }
        // Filtered on the manufacturer id the firmware advertises under, so a flat full of
        // headphones and watches does not turn into a list nobody can read. The filter is
        // applied by the controller, which also means the scan costs the phone very little.
        final ScanFilter filter = new ScanFilter.Builder()
                .setManufacturerData(OEPLProtocol.MANUFACTURER_ID, new byte[0], new byte[0])
                .build();
        final ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .build();
        try {
            scanner.startScan(Collections.singletonList(filter), settings, callback);
            scanning = true;
            LOG.info("listening for displays");
        } catch (final Exception e) {
            LOG.error("could not start listening", e);
            listener.onFailed(ScanCallback.SCAN_FAILED_INTERNAL_ERROR);
        }
    }

    public void stop() {
        if (!scanning) {
            return;
        }
        scanning = false;
        final BluetoothLeScanner scanner = scanner();
        if (scanner == null) {
            return;
        }
        try {
            scanner.stopScan(callback);
        } catch (final Exception e) {
            LOG.debug("could not stop listening", e);
        }
    }

    private final ScanCallback callback = new ScanCallback() {
        @Override
        public void onScanResult(final int type, final ScanResult result) {
            if (result == null || result.getDevice() == null) {
                return;
            }
            final String address = result.getDevice().getAddress();
            Found entry = found.get(address);
            if (entry == null) {
                entry = new Found(address);
                found.put(address, entry);
            }
            entry.rssi = result.getRssi();
            entry.heardAt = System.currentTimeMillis();
            try {
                final String name = result.getDevice().getName();
                if (name != null && !name.isEmpty()) {
                    entry.name = name;
                }
            } catch (final SecurityException ignored) {
                // no permission to read the name, which the address makes up for
            }
            if (result.getScanRecord() != null) {
                if (entry.name == null && result.getScanRecord().getDeviceName() != null) {
                    entry.name = result.getScanRecord().getDeviceName();
                }
                final SparseArray<byte[]> data =
                        result.getScanRecord().getManufacturerSpecificData();
                final byte[] raw = data != null ? data.get(OEPLProtocol.MANUFACTURER_ID) : null;
                final Advertisement parsed =
                        Advertisement.parse(raw);
                if (parsed != null) {
                    parsed.rssi = entry.rssi;
                    entry.advertisement = parsed;
                }
            }
            final List<Found> snapshot = results();
            main.post(() -> listener.onFound(snapshot));
        }

        @Override
        public void onScanFailed(final int errorCode) {
            LOG.warn("listening failed with {}", errorCode);
            scanning = false;
            main.post(() -> listener.onFailed(errorCode));
        }
    };

    @Nullable
    private BluetoothLeScanner scanner() {
        final BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        final BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        return adapter == null || !adapter.isEnabled() ? null : adapter.getBluetoothLeScanner();
    }

    public boolean bluetoothReady() {
        return scanner() != null;
    }
}
