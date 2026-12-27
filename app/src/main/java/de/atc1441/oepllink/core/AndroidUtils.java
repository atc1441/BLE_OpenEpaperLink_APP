package de.atc1441.oepllink.core;

import android.content.Context;
import android.os.PowerManager;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Keeping the processor awake while a display is being talked to.
 * <p>
 * This is not optional for this kind of device. A tag hangs up by itself a few seconds after it
 * stops hearing anything, so a phone that falls asleep in the middle of a transfer does not
 * resume it later - the picture is simply lost and the panel keeps what it had.
 */
public final class AndroidUtils {
    private static final Logger LOG = LoggerFactory.getLogger(AndroidUtils.class);

    private AndroidUtils() {
    }

    @Nullable
    public static PowerManager.WakeLock acquirePartialWakeLock(final Context context,
                                                               final String tag,
                                                               final long millis) {
        try {
            final PowerManager power = context.getSystemService(PowerManager.class);
            if (power == null) {
                return null;
            }
            final PowerManager.WakeLock lock = power.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK, "oepllink:" + tag);
            lock.setReferenceCounted(false);
            lock.acquire(millis);
            return lock;
        } catch (final Exception e) {
            LOG.warn("could not take a wake lock for {}", tag, e);
            return null;
        }
    }

    public static void release(@Nullable final PowerManager.WakeLock lock) {
        try {
            if (lock != null && lock.isHeld()) {
                lock.release();
            }
        } catch (final Exception e) {
            LOG.debug("could not release a wake lock", e);
        }
    }
}
