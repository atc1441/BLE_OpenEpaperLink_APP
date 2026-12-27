package de.atc1441.oepllink.core;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * The displays the app has been given, in the order they were added.
 * <p>
 * Kept as one short JSON list in the app's own settings rather than in a database: a household
 * has a handful of panels, the list is read on every alarm, and a plain string survives the
 * process being recycled without anything having to be opened first.
 */
public final class Displays {
    private static final Logger LOG = LoggerFactory.getLogger(Displays.class);
    private static final String KEY = "oepl_displays";
    /** Broadcast when a display is added or removed, so the list screen can follow. */
    public static final String ACTION_LIST_CHANGED = "de.atc1441.oepllink.DISPLAYS_CHANGED";

    private static final List<OeplDisplay> DISPLAYS = new ArrayList<>();

    private Displays() {
    }

    public static synchronized void load(final Context context) {
        DISPLAYS.clear();
        final String raw = App.getPrefs().getString(KEY, "[]");
        try {
            final JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                final JSONObject json = array.optJSONObject(i);
                if (json != null && !json.optString("address").isEmpty()) {
                    DISPLAYS.add(OeplDisplay.fromJson(json));
                }
            }
        } catch (final Exception e) {
            LOG.error("could not read the list of displays", e);
        }
        LOG.info("{} display(s) known", DISPLAYS.size());
    }

    public static synchronized List<OeplDisplay> all() {
        return Collections.unmodifiableList(new ArrayList<>(DISPLAYS));
    }

    /**
     * Moves one display to another place in the stored order, which is what dragging a card
     * does. Only the manual order uses this; the other orders are worked out as the list is
     * drawn and leave what is stored here alone.
     */
    public static synchronized void move(final Context context, final String address,
            final int to) {
        int from = -1;
        for (int i = 0; i < DISPLAYS.size(); i++) {
            if (DISPLAYS.get(i).getAddress().equals(address)) {
                from = i;
                break;
            }
        }
        if (from < 0 || to < 0 || to >= DISPLAYS.size() || from == to) {
            return;
        }
        DISPLAYS.add(to, DISPLAYS.remove(from));
        save(context);
    }

    public static synchronized int count() {
        return DISPLAYS.size();
    }

    @Nullable
    public static synchronized OeplDisplay byAddress(@Nullable final String address) {
        if (address == null) {
            return null;
        }
        for (final OeplDisplay display : DISPLAYS) {
            if (display.getAddress().equalsIgnoreCase(address)) {
                return display;
            }
        }
        return null;
    }

    /** Adds a display, or returns the one that is already there under that address. */
    public static synchronized OeplDisplay add(final Context context, final String address,
                                               final String name) {
        final OeplDisplay existing = byAddress(address);
        if (existing != null) {
            existing.setName(name);
            save(context);
            return existing;
        }
        final OeplDisplay display = new OeplDisplay(address, name);
        DISPLAYS.add(display);
        save(context);
        LOG.info("added {}", display);
        return display;
    }

    public static synchronized void remove(final Context context, final String address) {
        final OeplDisplay display = byAddress(address);
        if (display == null) {
            return;
        }
        DISPLAYS.remove(display);
        save(context);
        App.forgetDeviceSpecificPrefs(address);
        forgetFiles(context, address);
        LOG.info("removed {}", address);
    }

    /**
     * The two files a display leaves outside its settings: its log and the last picture it
     * was given.
     * <p>
     * The dialog that asks about removing promises that the settings, the log and the last
     * sent state are forgotten. The settings were; the other two were not, and a display the
     * person had asked the app to forget still had its whole history on disk, down to a
     * picture of what it last showed. A promise in a dialog is a promise.
     */
    private static void forgetFiles(final Context context, final String address) {
        final java.io.File[] leftovers = {
                de.atc1441.oepllink.oepl.OEPLEventLog.file(context, address),
                de.atc1441.oepllink.oepl.OEPLStatusStore.previewFile(context, address),
        };
        for (final java.io.File file : leftovers) {
            if (file.exists() && !file.delete()) {
                LOG.debug("could not remove {}", file.getName());
            }
        }
    }

    public static synchronized void save(final Context context) {
        final JSONArray array = new JSONArray();
        for (final OeplDisplay display : DISPLAYS) {
            try {
                array.put(display.toJson());
            } catch (final Exception e) {
                LOG.error("could not write down {}", display.getAddress(), e);
            }
        }
        final SharedPreferences.Editor edit = App.getPrefs().edit();
        edit.putString(KEY, array.toString());
        edit.apply();
        if (context != null) {
            LocalBroadcastManager.getInstance(context)
                    .sendBroadcast(new Intent(ACTION_LIST_CHANGED));
        }
    }
}
