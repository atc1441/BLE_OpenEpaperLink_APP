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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        retag();
        LOG.info("{} display(s) known", DISPLAYS.size());
    }

    /**
     * Works out, for every display that would be shown under a name another one already uses,
     * the shortest piece of its address that tells the two apart.
     * <p>
     * A tag names itself after the last three bytes of its own address, which is no name at
     * all when two of them end the same way: a list with two cards reading ATC_05E411 and
     * nothing to choose between them. The addresses do differ, somewhere, so the answer is to
     * show where.
     * <p>
     * Only the byte positions on which the group actually disagrees are kept. Two addresses of
     * FF:FC:49:05:E4:11 and FF:FC:4F:05:E4:11 part company in one byte, so that one byte is
     * the whole tie-breaker - 49 and 4F - and the fifteen characters they have in common are
     * left out of it. Keeping every position that disagrees is also what makes the result
     * unique: two different addresses differ somewhere, and wherever that is, it is kept.
     * <p>
     * Displays whose name is already their own get nothing, which is nearly all of them.
     */
    private static void retag() {
        retag(DISPLAYS);
    }

    /** The working out above, on any list, so a test can hand it one. */
    static void retag(final List<OeplDisplay> displays) {
        final Map<String, List<OeplDisplay>> byName = new HashMap<>();
        for (final OeplDisplay display : displays) {
            List<OeplDisplay> group = byName.get(display.getPlainName());
            if (group == null) {
                group = new ArrayList<>();
                byName.put(display.getPlainName(), group);
            }
            group.add(display);
        }
        for (final List<OeplDisplay> group : byName.values()) {
            if (group.size() < 2) {
                group.get(0).setTieBreaker(null);
                continue;
            }
            final List<List<String>> cut = new ArrayList<>();
            int longest = 0;
            for (final OeplDisplay display : group) {
                final List<String> mine = pieces(display.getAddress());
                longest = Math.max(longest, mine.size());
                cut.add(mine);
            }
            final List<Integer> differing = new ArrayList<>();
            for (int i = 0; i < longest; i++) {
                final String first = pieceAt(cut.get(0), i);
                for (int who = 1; who < cut.size(); who++) {
                    if (!first.equals(pieceAt(cut.get(who), i))) {
                        differing.add(i);
                        break;
                    }
                }
            }
            for (int who = 0; who < group.size(); who++) {
                final StringBuilder tag = new StringBuilder();
                for (final int i : differing) {
                    if (tag.length() > 0) {
                        tag.append(':');
                    }
                    tag.append(pieceAt(cut.get(who), i));
                }
                // Two displays cannot hold the same address - the list is kept by address - so
                // there is always something that differs. Should that ever stop being true,
                // the whole address says more than an empty bracket would.
                group.get(who).setTieBreaker(tag.length() > 0
                        ? tag.toString() : group.get(who).getAddress());
            }
        }
    }

    /**
     * An address cut into the pieces a person reads it in: the bytes of a BLE address, or, for
     * a display reached through an access point, the pairs of its long hex id.
     */
    private static List<String> pieces(final String address) {
        final List<String> out = new ArrayList<>();
        if (address.indexOf(':') >= 0) {
            Collections.addAll(out, address.split(":"));
            return out;
        }
        for (int i = 0; i < address.length(); i += 2) {
            out.add(address.substring(i, Math.min(i + 2, address.length())));
        }
        return out;
    }

    /** A piece of an address, or an empty one where the address is shorter than another. */
    private static String pieceAt(final List<String> pieces, final int index) {
        return index < pieces.size() ? pieces.get(index) : "";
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
        // When its clock starts. Until the first advertisement arrives this is the only moment
        // there is to answer "quiet since when" with, and the marks in the list need one.
        de.atc1441.oepllink.oepl.OEPLStatusStore.recordAdded(address);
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
        // Adding, removing and renaming all end up here, and each of them can make a name
        // ambiguous or give one back its own.
        retag();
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
