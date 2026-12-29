package de.atc1441.oepllink.core;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.design.DesignSpec;
import de.atc1441.oepllink.design.DesignStore;

/**
 * The whole setup in one file: every display, every per display setting, every design.
 * <p>
 * The app does not let Android's own backup touch it. That backup bound the running app as its
 * agent and then killed the process it had bound - with the open screens, the service and a
 * transfer in progress going with it - which looked exactly like a crash. Opting out of it ends
 * that, and this takes over what it was for: moving a setup to another phone, and having
 * something to put back after a reinstall.
 * <p>
 * What travels is the settings, which is all Android's backup carried either, plus the designs,
 * which it did not. Nothing else needs to: the preview pictures, the logs and the firmware the
 * app downloaded are all rebuilt from the displays themselves.
 */
public final class Backup {
    private static final Logger LOG = LoggerFactory.getLogger(Backup.class);

    /** What this file is, so a design or a card is not mistaken for a backup. */
    public static final String FORMAT = "oepl-backup/1";
    /** A setup is a few tens of kilobytes; this is room for a hundred displays. */
    public static final int MOST_BYTES = 4 * 1024 * 1024;

    private Backup() {
    }

    /** What a restore did, for the message that follows it. */
    public static final class Result {
        public boolean ok;
        public int displays;
        public int designs;
        public int settings;
        public String problem = "";
    }

    // ------------------------------------------------------------------ writing one

    /** The whole setup as text, ready to be written to a file the person keeps. */
    public static String write(final Context context) {
        final JSONObject out = new JSONObject();
        try {
            out.put("format", FORMAT);
            out.put("app", versionName(context));
            out.put("written", System.currentTimeMillis());
            out.put("displays", Displays.count());

            final JSONObject settings = new JSONObject();
            for (final String name : files(context)) {
                final JSONObject one = of(prefsNamed(context, name));
                if (one.length() > 0) {
                    settings.put(name, one);
                }
            }
            out.put("settings", settings);

            final JSONArray designs = new JSONArray();
            // All of them, the ones the app brings with it included: those are editable here,
            // and somebody who changed one wants their version back, not the original.
            for (final DesignSpec design : DesignStore.all(context)) {
                designs.put(design.toJson());
            }
            out.put("designs", designs);
        } catch (final Exception e) {
            LOG.error("could not write the backup", e);
        }
        try {
            return out.toString(2);
        } catch (final Exception e) {
            return out.toString();
        }
    }

    /** One settings file as a typed object, because a number put back as text is not the same. */
    private static JSONObject of(final SharedPreferences prefs) throws Exception {
        final JSONObject out = new JSONObject();
        for (final Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            final Object value = entry.getValue();
            final JSONObject held = new JSONObject();
            if (value instanceof Boolean) {
                held.put("type", "bool").put("value", value);
            } else if (value instanceof Integer) {
                held.put("type", "int").put("value", value);
            } else if (value instanceof Long) {
                held.put("type", "long").put("value", value);
            } else if (value instanceof Float) {
                held.put("type", "float").put("value", ((Float) value).doubleValue());
            } else if (value instanceof String) {
                held.put("type", "string").put("value", value);
            } else if (value instanceof Set) {
                final JSONArray list = new JSONArray();
                for (final Object item : (Set<?>) value) {
                    list.put(String.valueOf(item));
                }
                held.put("type", "set").put("value", list);
            } else {
                continue;
            }
            out.put(entry.getKey(), held);
        }
        return out;
    }

    // ------------------------------------------------------------------ putting one back

    /**
     * Puts a backup back. The displays and their settings replace what is there; the designs
     * are added to what is there, because a design is a thing of its own and overwriting
     * somebody's newer version of one would be the wrong way round.
     */
    public static Result restore(final Context context, final String raw) {
        final Result result = new Result();
        final JSONObject json;
        try {
            json = new JSONObject(raw);
        } catch (final Exception e) {
            result.problem = "not readable";
            return result;
        }
        if (!FORMAT.equals(json.optString("format"))) {
            result.problem = "not a backup of this app";
            return result;
        }
        final JSONObject settings = json.optJSONObject("settings");
        if (settings != null) {
            final java.util.Iterator<String> names = settings.keys();
            while (names.hasNext()) {
                final String name = names.next();
                // Only the app's own files, never a name the file asks for: a backup is
                // something that arrives from outside, and it does not get to say which of the
                // app's files it writes.
                if (!isOurs(context, name)) {
                    LOG.warn("the backup names a settings file that is not ours: {}", name);
                    continue;
                }
                final JSONObject one = settings.optJSONObject(name);
                if (one != null && put(prefsNamed(context, name), one)) {
                    result.settings++;
                }
            }
        }
        final JSONArray designs = json.optJSONArray("designs");
        if (designs != null) {
            for (int i = 0; i < designs.length(); i++) {
                final JSONObject one = designs.optJSONObject(i);
                if (one == null) {
                    continue;
                }
                try {
                    final DesignSpec design = DesignSpec.fromJson(one);
                    if (design != null && !design.id.isEmpty()) {
                        DesignStore.save(context, design);
                        result.designs++;
                    }
                } catch (final Exception e) {
                    LOG.warn("a design in the backup could not be read", e);
                }
            }
        }
        // The list lives in the settings that were just written, so it is read again from there.
        Displays.load(context);
        result.displays = Displays.count();
        result.ok = true;
        LOG.info("restored {} display(s), {} settings file(s), {} design(s)",
                result.displays, result.settings, result.designs);
        return result;
    }

    private static boolean put(final SharedPreferences prefs, final JSONObject values) {
        final SharedPreferences.Editor editor = prefs.edit();
        editor.clear();
        final java.util.Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            final String key = keys.next();
            final JSONObject held = values.optJSONObject(key);
            if (held == null) {
                continue;
            }
            final String type = held.optString("type");
            switch (type) {
                case "bool":
                    editor.putBoolean(key, held.optBoolean("value"));
                    break;
                case "int":
                    editor.putInt(key, held.optInt("value"));
                    break;
                case "long":
                    editor.putLong(key, held.optLong("value"));
                    break;
                case "float":
                    editor.putFloat(key, (float) held.optDouble("value", 0d));
                    break;
                case "string":
                    editor.putString(key, held.optString("value"));
                    break;
                case "set":
                    final JSONArray list = held.optJSONArray("value");
                    final Set<String> set = new HashSet<>();
                    for (int i = 0; list != null && i < list.length(); i++) {
                        set.add(list.optString(i));
                    }
                    editor.putStringSet(key, set);
                    break;
                default:
                    break;
            }
        }
        return editor.commit();
    }

    // ------------------------------------------------------------------ the files themselves

    /** Every settings file the app keeps: its own, and one per display. */
    private static List<String> files(final Context context) {
        final List<String> names = new ArrayList<>();
        names.add(defaultName(context));
        final File folder = new File(context.getApplicationInfo().dataDir, "shared_prefs");
        final File[] found = folder.listFiles();
        if (found != null) {
            for (final File file : found) {
                final String name = file.getName().replace(".xml", "");
                if (name.startsWith("display_")) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    /** Whether a name out of a backup file is one of the app's own. */
    private static boolean isOurs(final Context context, final String name) {
        if (name.equals(defaultName(context))) {
            return true;
        }
        if (!name.startsWith("display_")) {
            return false;
        }
        final String rest = name.substring("display_".length());
        if (rest.isEmpty() || rest.length() > 64) {
            return false;
        }
        for (int i = 0; i < rest.length(); i++) {
            final char c = rest.charAt(i);
            final boolean allowed = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z')
                    || c == '_' || c == '-' || c == '.';
            if (!allowed) {
                return false;
            }
        }
        return true;
    }

    private static String defaultName(final Context context) {
        return context.getPackageName() + "_preferences";
    }

    private static SharedPreferences prefsNamed(final Context context, final String name) {
        return name.equals(defaultName(context))
                ? PreferenceManager.getDefaultSharedPreferences(context)
                : context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    /** What a saved file is called, with the day in it so two of them do not collide. */
    public static String fileName() {
        return "ble-openepaperlink-"
                + new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                        .format(new java.util.Date())
                + ".oeplbackup.json";
    }

    private static String versionName(final Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (final Exception e) {
            return "?";
        }
    }
}
