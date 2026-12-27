package de.atc1441.oepllink.ble;

import android.content.Context;

import androidx.annotation.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Who is on the line, and the only way a link is opened or dropped.
 * <p>
 * One session per display and never two: a second connection to a tag that is already being
 * talked to does not open, it disconnects the first one underneath a running transfer. The
 * scheduler, the user interface and the service all come through here for exactly that reason.
 */
public final class LinkManager {
    private static final Logger LOG = LoggerFactory.getLogger(LinkManager.class);

    private static final Map<String, TagSession> SESSIONS = new ConcurrentHashMap<>();

    private LinkManager() {
    }

    /**
     * Opens a link, unless one is already up or coming up.
     *
     * @return the session that is now responsible for this display
     */
    @Nullable
    public static TagSession connect(final Context context, final String address) {
        final OeplDisplay display = Displays.byAddress(address);
        if (display == null) {
            LOG.info("{} is not in the list any more", address);
            return null;
        }
        final TagSession running = SESSIONS.get(address);
        if (running != null && running.isAlive()) {
            LOG.debug("{} is already being talked to", address);
            return running;
        }
        final TagSession session = new TagSession(context, display);
        SESSIONS.put(address, session);
        session.start();
        return session;
    }

    /** The session for a display, while there is one. */
    @Nullable
    public static TagSession sessionOf(final String address) {
        final TagSession session = SESSIONS.get(address);
        return session != null && session.isAlive() ? session : null;
    }

    public static boolean isConnected(final String address) {
        final TagSession session = sessionOf(address);
        return session != null && session.isReady();
    }

    public static void disconnect(final String address) {
        final TagSession session = SESSIONS.get(address);
        if (session != null) {
            session.stop();
        }
    }

    public static void disconnectAll() {
        for (final TagSession session : SESSIONS.values()) {
            session.stop();
        }
    }

    /** How many displays are being talked to right now; the service notification says so. */
    public static int busyCount() {
        int count = 0;
        for (final TagSession session : SESSIONS.values()) {
            if (session.isAlive()) {
                count++;
            }
        }
        return count;
    }

    public static Collection<TagSession> sessions() {
        return SESSIONS.values();
    }

    static void forget(final String address, final TagSession session) {
        SESSIONS.remove(address, session);
    }
}
