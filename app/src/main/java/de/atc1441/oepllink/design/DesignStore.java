package de.atc1441.oepllink.design;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.atc1441.oepllink.core.Files;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Where written designs live: one file per design in the app's own folder.
 * <p>
 * Files rather than one blob in the settings, because these are meant to leave the phone and
 * come back - written somewhere else, sent in a message, handed to something that composes
 * them. A design is a file on its own the whole way through, and importing one is copying it
 * in rather than merging it into anything.
 */
public final class DesignStore {
    private static final Logger LOG = LoggerFactory.getLogger(DesignStore.class);

    /** What a display's content setting says when it is showing a written design. */
    public static final String PREFIX = "design_";
    private static final String FOLDER = "designs";
    private static final int MOST_BYTES = 512 * 1024;

    private DesignStore() {
    }

    public static File folder(final Context context) {
        final File dir = new File(context.getFilesDir(), FOLDER);
        if (!dir.exists() && !dir.mkdirs()) {
            LOG.warn("could not make the designs folder");
        }
        return dir;
    }

    /** Every design on this phone, by name. */
    public static List<DesignSpec> all(final Context context) {
        final List<DesignSpec> designs = new ArrayList<>();
        final File[] files = folder(context).listFiles();
        if (files == null) {
            return designs;
        }
        for (final File file : files) {
            if (!file.getName().endsWith(".json")) {
                if (file.getName().endsWith(".writing") && !file.delete()) {
                    LOG.debug("could not clear away a half written design");
                }
                continue;
            }
            if (file.length() == 0) {
                // left behind by an older version that wrote in place; there is nothing in it
                LOG.info("dropping the empty design file {}", file.getName());
                if (!file.delete()) {
                    LOG.debug("could not remove {}", file.getName());
                }
                continue;
            }
            final DesignSpec design = read(file);
            if (design != null) {
                designs.add(design);
            }
        }
        Collections.sort(designs, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return designs;
    }

    @Nullable
    public static DesignSpec byId(final Context context, final String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        return read(new File(folder(context), safe(id) + ".json"));
    }

    /** The design a content setting names, or null when it names something else. */
    @Nullable
    public static DesignSpec forContent(final Context context, final String content) {
        if (content == null || !content.startsWith(PREFIX)) {
            return null;
        }
        return byId(context, content.substring(PREFIX.length()));
    }

    public static String contentIdOf(final DesignSpec design) {
        return PREFIX + design.id;
    }

    public static boolean isDesign(final String content) {
        return content != null && content.startsWith(PREFIX);
    }

    /**
     * Writes a design out, beside itself first and into place afterwards.
     * <p>
     * Opening the file for writing empties it, and between that and the last byte the app can
     * be stopped - by an update, by the system reclaiming it, by the person leaving the editor
     * at the wrong moment. That left a design of nought bytes, which is to say no design at
     * all. Writing a neighbour and renaming it over the top cannot: either the old file is
     * still there or the new one is, and never a half of either.
     */
    public static void save(final Context context, final DesignSpec design) {
        if (design.id.isEmpty()) {
            design.id = DesignSpec.slug(design.name);
        }
        final String json = design.toPrettyJson();
        if (json.length() < 2) {
            LOG.warn("refusing to write an empty design for {}", design.id);
            return;
        }
        final File file = new File(folder(context), safe(design.id) + ".json");
        final File beside = new File(file.getPath() + ".writing");
        try {
            try (FileOutputStream out = new FileOutputStream(beside)) {
                out.write(json.getBytes(StandardCharsets.UTF_8));
                out.flush();
                out.getFD().sync();
            }
            if (!beside.renameTo(file)) {
                throw new java.io.IOException("could not put " + beside + " into place");
            }
            LOG.info("wrote design {}, {} bytes", design.id, json.length());
        } catch (final Exception e) {
            LOG.error("could not write the design {}", design.id, e);
            if (beside.exists() && !beside.delete()) {
                LOG.debug("could not clear away {}", beside);
            }
        }
    }

    public static void delete(final Context context, final String id) {
        final File file = new File(folder(context), safe(id) + ".json");
        if (file.exists() && !file.delete()) {
            LOG.warn("could not remove the design {}", id);
        }
    }

    /**
     * Reads a design, or a file holding several, out of whatever was handed over.
     *
     * @return the designs that were taken in, which is empty when the file was not one
     */
    public static List<DesignSpec> importFrom(final Context context, final Uri uri) {
        final List<DesignSpec> taken = new ArrayList<>();
        String raw = null;
        try (InputStream in = new BufferedInputStream(
                context.getContentResolver().openInputStream(uri))) {
            raw = new String(Files.readAll(in, MOST_BYTES), StandardCharsets.UTF_8);
        } catch (final Exception e) {
            LOG.warn("could not read {}", uri, e);
        }
        if (raw == null) {
            return taken;
        }
        taken.addAll(fromText(raw));
        for (final DesignSpec design : taken) {
            save(context, design);
        }
        return taken;
    }

    /**
     * Reads one design or a list of them out of text.
     * <p>
     * Text rather than a file, because the likeliest way one arrives is pasted: somebody asks
     * something to compose a design and gets JSON back in a chat window. What comes back is
     * often wrapped in a code fence or has a sentence in front of it, so the braces are found
     * rather than assumed.
     */
    public static List<DesignSpec> fromText(final String raw) {
        final List<DesignSpec> taken = new ArrayList<>();
        if (raw == null) {
            return taken;
        }
        final String text = trimToJson(raw);
        try {
            if (text.startsWith("[")) {
                final JSONArray array = new JSONArray(text);
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject o = array.optJSONObject(i);
                    if (o != null) {
                        taken.add(withName(DesignSpec.fromJson(o)));
                    }
                }
            } else {
                final JSONObject o = new JSONObject(text);
                final JSONArray many = o.optJSONArray("designs");
                if (many != null) {
                    for (int i = 0; i < many.length(); i++) {
                        final JSONObject one = many.optJSONObject(i);
                        if (one != null) {
                            taken.add(withName(DesignSpec.fromJson(one)));
                        }
                    }
                } else {
                    taken.add(withName(DesignSpec.fromJson(o)));
                }
            }
        } catch (final Exception e) {
            LOG.warn("that is not a design", e);
        }
        return taken;
    }

    /** From the first brace or bracket to the last, so a code fence or a sentence is dropped. */
    private static String trimToJson(final String raw) {
        final int object = raw.indexOf('{');
        final int array = raw.indexOf('[');
        int from = object < 0 ? array : (array < 0 ? object : Math.min(object, array));
        if (from < 0) {
            return raw.trim();
        }
        final int to = Math.max(raw.lastIndexOf('}'), raw.lastIndexOf(']'));
        return to > from ? raw.substring(from, to + 1) : raw.substring(from);
    }

    private static DesignSpec withName(final DesignSpec design) {
        if (design.name.isEmpty()) {
            design.name = "Design";
        }
        if (design.id.isEmpty()) {
            design.id = DesignSpec.slug(design.name);
        }
        return design;
    }

    @Nullable
    private static DesignSpec read(final File file) {
        if (!file.exists()) {
            return null;
        }
        try (InputStream in = new java.io.FileInputStream(file)) {
            final String raw = new String(Files.readAll(in, MOST_BYTES),
                    StandardCharsets.UTF_8);
            return DesignSpec.fromJson(raw);
        } catch (final Exception e) {
            LOG.warn("could not read the design {}", file.getName(), e);
            return null;
        }
    }

    private static String safe(final String id) {
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < id.length() && out.length() < 48; i++) {
            final char c = id.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9'
                    || c == '_' || c == '-') {
                out.append(c);
            }
        }
        return out.length() == 0 ? "design" : out.toString();
    }
}
