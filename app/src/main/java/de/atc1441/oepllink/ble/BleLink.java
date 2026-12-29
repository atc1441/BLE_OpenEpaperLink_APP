package de.atc1441.oepllink.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

import androidx.annotation.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.OEPLStatusStore;

/**
 * One connection to one display, with everything that touches the Bluetooth stack serialised.
 * <p>
 * Android's GATT interface takes exactly one outstanding operation at a time: a second write
 * issued before the first has been acknowledged is not queued, it is refused and silently lost.
 * So every connect, every MTU request, every descriptor and every write goes through the queue
 * below and waits for its own callback before the next one starts - which is also what makes a
 * transfer of a hundred and fifty blocks survive a weak link instead of wedging halfway.
 * <p>
 * Everything here runs on one handler thread of its own. The callbacks arrive on a binder thread,
 * post onto it, and the listener is called from it as well - so the session above never has to
 * think about which thread it is on.
 */
@SuppressLint("MissingPermission")
public class BleLink {
    private static final Logger LOG = LoggerFactory.getLogger(BleLink.class);

    /** The descriptor that switches notifications on; the same one on every device ever made. */
    private static final UUID CCCD =
            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    /** How long one queued operation may take before the link is given up on. */
    private static final long OPERATION_TIMEOUT_MILLIS = 12_000L;

    /** What the session above wants to hear about. */
    public interface Listener {
        /** The link is up and the characteristic is listening; commands may go out. */
        void onReady(BleLink link);

        /** One frame the display sent, exactly as it wrote it. */
        void onFrame(byte[] value);

        /** The link is gone, for whatever reason, and this object will not be used again. */
        void onGone(int status);
    }

    private final Context context;
    private final String address;
    private final UUID service;
    private final UUID characteristic;
    private final Listener listener;

    private final HandlerThread thread;
    private final Handler handler;
    private final Deque<Runnable> queue = new ArrayDeque<>();

    @Nullable
    private BluetoothGatt gatt;
    @Nullable
    private BluetoothGattCharacteristic target;
    private volatile boolean busy;
    private volatile boolean closed;
    private volatile boolean ready;
    @Nullable
    private Runnable timeout;

    public BleLink(final Context context, final String address, final UUID service,
                   final UUID characteristic, final Listener listener) {
        this.context = context.getApplicationContext();
        this.address = address;
        this.service = service;
        this.characteristic = characteristic;
        this.listener = listener;
        this.thread = new HandlerThread("ble-" + address);
        this.thread.start();
        this.handler = new Handler(thread.getLooper());
    }

    public String getAddress() {
        return address;
    }

    public boolean isReady() {
        return ready && !closed;
    }

    /**
     * Opens the link. A display is asleep between two advertisements, so this does not fail
     * quickly - it simply does not answer until the tag is awake, which is why the caller gives
     * it a window rather than waiting for an error.
     */
    public void connect() {
        onThread(() -> {
            if (closed) {
                return;
            }
            final BluetoothManager manager = context.getSystemService(BluetoothManager.class);
            final BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                LOG.warn("Bluetooth is off, cannot reach {}", address);
                finish(BluetoothGatt.GATT_FAILURE);
                return;
            }
            final BluetoothDevice device;
            try {
                device = adapter.getRemoteDevice(address);
            } catch (final Exception e) {
                LOG.error("{} is not an address we can use", address, e);
                finish(BluetoothGatt.GATT_FAILURE);
                return;
            }
            LOG.info("opening a link to {}", address);
            try {
                gatt = device.connectGatt(context, false, callback,
                        BluetoothDevice.TRANSPORT_LE);
            } catch (final Exception e) {
                // Thrown when the Bluetooth permission is taken away while the app runs, and
                // by the stack itself while Bluetooth is being switched off. It arrives on
                // this thread, where an uncaught throw ends the whole process.
                LOG.error("the phone would not open a link to {}", address, e);
                finish(BluetoothGatt.GATT_FAILURE);
                return;
            }
            if (gatt == null) {
                finish(BluetoothGatt.GATT_FAILURE);
            }
        });
    }

    /** Drops the link and lets go of everything; calling it twice is harmless. */
    public void close() {
        onThread(() -> finish(BluetoothGatt.GATT_SUCCESS));
    }

    // ------------------------------------------------------------------ the queue

    /** Writes one frame to the display's characteristic. */
    public void write(final byte[] value) {
        enqueue("write " + value.length + " bytes", () -> {
            if (gatt == null || target == null) {
                return false;
            }
            final int type = (target.getProperties()
                    & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                    ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return gatt.writeCharacteristic(target, value, type)
                        == BluetoothStatusCodes_SUCCESS;
            }
            target.setWriteType(type);
            target.setValue(value);
            return gatt.writeCharacteristic(target);
        });
    }

    /** Waits, in the queue, so a display that needs a moment between two commands gets one. */
    public void pause(final long millis) {
        enqueue("pause " + millis + " ms", () -> {
            handler.postDelayed(guarded(this::operationDone), millis);
            return true;
        });
    }

    /** Runs something of the caller's in queue order, between two writes. */
    public void run(final Runnable action) {
        enqueue("action", () -> {
            try {
                action.run();
            } catch (final Exception e) {
                LOG.error("an action in the queue failed", e);
            }
            onThread(this::operationDone);
            return true;
        });
    }

    /**
     * Everything this class does happens on its own thread, and an exception thrown there is
     * not caught by anything: the thread's loop lets it through and Android ends the process.
     * The Bluetooth stack throws more readily than most - a withdrawn permission, Bluetooth
     * switched off mid-transfer, a link the stack has already forgotten - and none of that is
     * worth the app disappearing for. So nothing is posted onto the thread unguarded: whatever
     * arrives here is logged and the link given up, which every caller already copes with.
     */
    private void onThread(final Runnable what) {
        handler.post(guarded(what));
    }

    /** The same net around a runnable that is kept, so that it can be cancelled again. */
    private Runnable guarded(final Runnable what) {
        return () -> {
            try {
                what.run();
            } catch (final Exception e) {
                LOG.error("{} threw on its own thread", address, e);
                try {
                    finish(BluetoothGatt.GATT_FAILURE);
                } catch (final Exception ignored) {
                    // nothing left to do: the link is being given up anyway
                }
            }
        };
    }

    /** What the queue holds: something that starts an operation and says whether it got going. */
    private interface Operation {
        boolean start();
    }

    private void enqueue(final String what, final Operation operation) {
        onThread(() -> {
            if (closed) {
                return;
            }
            queue.addLast(() -> {
                LOG.trace("{} <- {}", address, what);
                final boolean started;
                try {
                    started = operation.start();
                } catch (final Exception e) {
                    // Every operation ends up in a call into the Bluetooth stack, and each of
                    // those can throw: the permission was withdrawn, Bluetooth went off, the
                    // characteristic belongs to a link the stack has already forgotten. The
                    // link is given up, which is what the caller already handles.
                    LOG.error("{} threw on {}", address, what, e);
                    finish(BluetoothGatt.GATT_FAILURE);
                    return;
                }
                if (!started) {
                    LOG.warn("{} refused {}", address, what);
                    operationDone();
                }
            });
            pump();
        });
    }

    private void pump() {
        if (closed || busy || queue.isEmpty()) {
            return;
        }
        final Runnable next = queue.pollFirst();
        busy = true;
        armTimeout();
        next.run();
    }

    private void operationDone() {
        onThread(() -> {
            cancelTimeout();
            busy = false;
            pump();
        });
    }

    private void armTimeout() {
        cancelTimeout();
        timeout = guarded(() -> {
            LOG.warn("{} did not answer an operation in {} s, giving the link up",
                    address, OPERATION_TIMEOUT_MILLIS / 1000);
            finish(BluetoothGatt.GATT_FAILURE);
        });
        handler.postDelayed(timeout, OPERATION_TIMEOUT_MILLIS);
    }

    private void cancelTimeout() {
        if (timeout != null) {
            handler.removeCallbacks(timeout);
            timeout = null;
        }
    }

    private void finish(final int status) {
        if (closed) {
            return;
        }
        closed = true;
        ready = false;
        cancelTimeout();
        queue.clear();
        final BluetoothGatt open = gatt;
        gatt = null;
        target = null;
        if (open != null) {
            try {
                open.disconnect();
            } catch (final Exception e) {
                LOG.debug("could not disconnect {}", address, e);
            }
            try {
                open.close();
            } catch (final Exception e) {
                LOG.debug("could not close the link to {}", address, e);
            }
        }
        try {
            listener.onGone(status);
        } catch (final Exception e) {
            LOG.error("the listener failed on the way out", e);
        }
        thread.quitSafely();
    }

    // ------------------------------------------------------------------ the stack's callbacks

    /**
     * Android 13 answers a write with a status code rather than a boolean, and the only one that
     * means the write got going is zero. Named here rather than imported so the file still
     * compiles against an older platform.
     */
    private static final int BluetoothStatusCodes_SUCCESS = 0;

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(final BluetoothGatt g, final int status,
                                            final int state) {
            onThread(() -> {
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    LOG.info("{} picked up, asking for a bigger packet", address);
                    cancelTimeout();
                    busy = false;
                    // A link only comes up because the tag was advertising and the phone
                    // heard it, so this is a sighting - and a better one than the scanner's,
                    // because the scanner only listens in bursts. Without this a display the
                    // app had just written to still said "heard 3 hours ago" on the list,
                    // which is the opposite of what had happened.
                    OEPLStatusStore.recordHeard(address);
                    // the MTU first: a chunk is 235 bytes and would otherwise be split into
                    // five packets, which on a slow connection interval is five times as long
                    enqueue("mtu 512", () -> g.requestMtu(512));
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    LOG.info("{} is gone (status {})", address, status);
                    finish(status);
                }
            });
        }

        @Override
        public void onMtuChanged(final BluetoothGatt g, final int mtu, final int status) {
            onThread(() -> {
                LOG.info("{} agreed on {} bytes", address, mtu);
                enqueue("discover services", g::discoverServices);
                operationDone();
            });
        }

        @Override
        public void onServicesDiscovered(final BluetoothGatt g, final int status) {
            onThread(() -> {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    LOG.warn("{} would not say what it offers (status {})", address, status);
                    finish(status);
                    return;
                }
                final BluetoothGattService found = g.getService(service);
                target = found == null ? null : found.getCharacteristic(characteristic);
                if (target == null) {
                    LOG.warn("{} does not offer the display service", address);
                    finish(BluetoothGatt.GATT_FAILURE);
                    return;
                }
                enqueue("notifications on", () -> {
                    if (!g.setCharacteristicNotification(target, true)) {
                        return false;
                    }
                    final BluetoothGattDescriptor cccd = target.getDescriptor(CCCD);
                    if (cccd == null) {
                        // nothing to write, so the link is ready as soon as this returns
                        onThread(() -> {
                            operationDone();
                            becomeReady();
                        });
                        return true;
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        return g.writeDescriptor(cccd,
                                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                                == BluetoothStatusCodes_SUCCESS;
                    }
                    cccd.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    return g.writeDescriptor(cccd);
                });
                operationDone();
            });
        }

        @Override
        public void onDescriptorWrite(final BluetoothGatt g, final BluetoothGattDescriptor d,
                                      final int status) {
            onThread(() -> {
                operationDone();
                if (CCCD.equals(d.getUuid())) {
                    becomeReady();
                }
            });
        }

        @Override
        public void onCharacteristicWrite(final BluetoothGatt g,
                                          final BluetoothGattCharacteristic c,
                                          final int status) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                LOG.warn("{} refused a write with status {}", address, status);
            }
            operationDone();
        }

        @Override
        public void onCharacteristicChanged(final BluetoothGatt g,
                                            final BluetoothGattCharacteristic c,
                                            final byte[] value) {
            deliver(c, value);
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onCharacteristicChanged(final BluetoothGatt g,
                                            final BluetoothGattCharacteristic c) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                deliver(c, c.getValue());
            }
        }
    };

    private void deliver(final BluetoothGattCharacteristic c, final byte[] value) {
        if (value == null || !characteristic.equals(c.getUuid())) {
            return;
        }
        final byte[] copy = value.clone();
        onThread(() -> {
            if (closed) {
                return;
            }
            try {
                listener.onFrame(copy);
            } catch (final Exception e) {
                LOG.error("the listener failed on a frame from {}", address, e);
            }
        });
    }

    private void becomeReady() {
        if (ready || closed) {
            return;
        }
        ready = true;
        LOG.info("{} is listening", address);
        try {
            listener.onReady(this);
        } catch (final Exception e) {
            LOG.error("the listener failed when the link came up", e);
        }
    }

    /** True while the handler thread is alive, which is as long as this object is usable. */
    public boolean isAlive() {
        return !closed && thread.isAlive();
    }

    /** The looper everything here runs on, for a session that wants to post onto it. */
    public Looper looper() {
        return thread.getLooper();
    }
}
