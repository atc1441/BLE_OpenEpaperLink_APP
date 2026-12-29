package de.atc1441.oepllink.design;

import android.content.Context;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Reads a design out of whatever somebody pasted, and says what is wrong when it cannot.
 * <p>
 * The whole point of the handoff is that a design can be written somewhere else and brought
 * back by copying it. What actually arrives on the clipboard is rarely a bare JSON file: it
 * comes wrapped in a code fence, with a sentence in front of it and another one after, with
 * the quotation marks a chat window turned into typographic ones, with a comment explaining a
 * line, with a comma left after the last entry. Every one of those is a file that a strict
 * parser throws out and a person cannot see anything wrong with.
 * <p>
 * So this reads in two passes: first as it stands, and if that fails, once more after tidying
 * up the things that are not really part of the design. And when it still cannot be read, it
 * says which line is the problem instead of "that is not a design".
 */
public final class DesignJson {
    private static final Logger LOG = LoggerFactory.getLogger(DesignJson.class);

    /** Where in a message org.json says it gave up. */
    private static final Pattern AT_CHARACTER = Pattern.compile("character (\\d+)");
    /** A fenced block, with or without a language after the fence. */
    private static final Pattern FENCE =
            Pattern.compile("```[a-zA-Z]*\\s*\\n(.*?)```", Pattern.DOTALL);

    private DesignJson() {
    }

    /** What came of a reading: the designs, or the reason there are none. */
    public static final class Reading {
        /** What was found, in the order it was written. Empty when nothing could be read. */
        public final List<DesignSpec> designs;
        /** Why there is nothing, in the phone's language. Null when all is well. */
        @Nullable
        public final String problem;
        /** Which line of the pasted text it went wrong on, counted from 1. 0 when unknown. */
        public final int line;
        /** Whether something had to be cleaned up to get here, worth saying out loud. */
        public final boolean tidied;
        /** Things that are not errors but are worth knowing: an unknown kind, a box off-panel. */
        public final List<String> notes;

        Reading(final List<DesignSpec> designs, @Nullable final String problem, final int line,
                final boolean tidied, final List<String> notes) {
            this.designs = designs;
            this.problem = problem;
            this.line = line;
            this.tidied = tidied;
            this.notes = notes;
        }

        public boolean ok() {
            return problem == null && !designs.isEmpty();
        }
    }

    /**
     * Reads whatever is in the text. Never throws: a reading that failed is an answer too.
     */
    public static Reading read(final Context context, @Nullable final String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return problem(context.getString(R.string.json_empty), 0, false);
        }
        final String whole = raw.trim();
        final String block = block(whole);
        boolean tidied = !block.equals(whole);

        List<JSONObject> objects = parse(block);
        if (objects == null) {
            final String mended = mend(block);
            objects = parse(mended);
            if (objects != null) {
                tidied = true;
            } else {
                // Reported against what the person is looking at, not against our cleaned
                // copy, so the line number is the line their cursor can go to.
                final String[] said = new String[1];
                final int where = failure(block, said);
                final int from = whole.indexOf(block);
                final int line = where >= 0 && from >= 0 ? lineAt(whole, from + where) : 0;
                return problem(because(context, said[0]), line, tidied);
            }
        }
        if (objects.isEmpty()) {
            return problem(context.getString(R.string.json_no_design), 0, tidied);
        }

        final List<DesignSpec> designs = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        for (final JSONObject one : objects) {
            final DesignSpec design = DesignSpec.fromJson(one);
            if (design.elements.isEmpty() && design.portrait.isEmpty()) {
                // It is JSON, and it is not a design. Saying so is the difference between
                // "try again" and an empty card on the wall.
                return problem(context.getString(R.string.json_no_elements), 0, tidied);
            }
            if (design.name == null || design.name.trim().isEmpty()) {
                design.name = context.getString(R.string.json_unnamed);
                notes.add(context.getString(R.string.json_note_unnamed));
            }
            look(context, design, notes);
            designs.add(design);
        }
        return new Reading(designs, null, 0, tidied, notes);
    }

    /**
     * The same forgiving reading, for the places that have nobody to tell: a file being
     * imported, a design arriving from another app. Returns what it could read and nothing
     * else - a thing with no elements in it is not a design and is left out.
     */
    public static List<DesignSpec> readQuietly(@Nullable final String raw) {
        final List<DesignSpec> designs = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return designs;
        }
        final String block = block(raw.trim());
        List<JSONObject> objects = parse(block);
        if (objects == null) {
            objects = parse(mend(block));
        }
        if (objects == null) {
            return designs;
        }
        for (final JSONObject one : objects) {
            final DesignSpec design = DesignSpec.fromJson(one);
            if (design.elements.isEmpty() && design.portrait.isEmpty()) {
                continue;
            }
            designs.add(design);
        }
        return designs;
    }

    /**
     * The text as the app would write it: cleaned up, read, and written out again.
     * <p>
     * Going through the app's own writer rather than through a formatter is deliberate - what
     * comes back is exactly what would be stored, so anything the app does not keep disappears
     * here, where it can still be seen, rather than quietly on saving.
     */
    public static String tidy(final Context context, final String raw) {
        final Reading reading = read(context, raw);
        if (!reading.ok()) {
            return raw;
        }
        if (reading.designs.size() == 1) {
            return reading.designs.get(0).toPrettyJson();
        }
        final StringBuilder out = new StringBuilder("[\n");
        for (int i = 0; i < reading.designs.size(); i++) {
            out.append(indent(reading.designs.get(i).toPrettyJson()));
            out.append(i + 1 < reading.designs.size() ? ",\n" : "\n");
        }
        return out.append("]").toString();
    }

    // ------------------------------------------------------------------ finding the JSON

    /**
     * The JSON inside the paste: the first fenced block that holds any, or else from the first
     * brace to the one that closes it.
     * <p>
     * Counting braces rather than taking the last one in the text matters: an answer that ends
     * in "...and the {{weather.temp}} variable fills itself in" has braces after the design,
     * and cutting to the last of them takes the sentence with it.
     */
    static String block(final String raw) {
        final Matcher fence = FENCE.matcher(raw);
        while (fence.find()) {
            final String inside = fence.group(1).trim();
            if (inside.startsWith("{") || inside.startsWith("[")) {
                return balanced(inside);
            }
        }
        return balanced(raw);
    }

    /** From the first brace or bracket to the one that closes it, strings left alone. */
    private static String balanced(final String raw) {
        final int object = raw.indexOf('{');
        final int array = raw.indexOf('[');
        final int from = object < 0 ? array : (array < 0 ? object : Math.min(object, array));
        if (from < 0) {
            return raw.trim();
        }
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = from; i < raw.length(); i++) {
            final char c = raw.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (inString) {
                if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
                if (depth == 0) {
                    return raw.substring(from, i + 1);
                }
            }
        }
        // Never closed: hand back what there is, so the reader can say where it stops.
        return raw.substring(from);
    }

    /**
     * The things a design picks up on its way through a chat window and back.
     * <p>
     * Only ever used after a strict reading has already failed, so a quotation mark that is
     * genuinely part of a text survives in every file that was well formed to begin with.
     */
    static String mend(final String raw) {
        String text = raw
                .replace('\u201c', '"').replace('\u201d', '"')   // “ ”
                .replace('\u201e', '"').replace('\u201f', '"')   // „ ‟
                .replace('\u2018', '\'').replace('\u2019', '\'') // ‘ ’
                .replace('\u00a0', ' ')                          // no-break space
                .replace("\ufeff", "")                           // byte order mark
                .replace("\u200b", "");                          // zero width space
        text = withoutComments(text);
        text = text.replaceAll(",(\\s*[}\\]])", "$1");           // a comma before the end
        return text.trim();
    }

    /** Drops // and /* *&#47; comments, which are not JSON but are in half of what arrives. */
    private static String withoutComments(final String raw) {
        final StringBuilder out = new StringBuilder(raw.length());
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < raw.length(); i++) {
            final char c = raw.charAt(i);
            if (inString) {
                out.append(c);
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
                out.append(c);
            } else if (c == '/' && i + 1 < raw.length() && raw.charAt(i + 1) == '/') {
                while (i < raw.length() && raw.charAt(i) != '\n') {
                    i++;
                }
                out.append('\n');
            } else if (c == '/' && i + 1 < raw.length() && raw.charAt(i + 1) == '*') {
                final int end = raw.indexOf("*/", i + 2);
                i = end < 0 ? raw.length() : end + 1;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ reading and checking

    /** Every design object in the text, or null when it is not JSON at all. */
    @Nullable
    private static List<JSONObject> parse(final String text) {
        try {
            final List<JSONObject> found = new ArrayList<>();
            if (text.startsWith("[")) {
                final JSONArray array = new JSONArray(text);
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject o = array.optJSONObject(i);
                    if (o != null) {
                        found.add(o);
                    }
                }
                return found;
            }
            final JSONObject o = new JSONObject(text);
            final JSONArray many = o.optJSONArray("designs");
            if (many != null) {
                for (int i = 0; i < many.length(); i++) {
                    final JSONObject one = many.optJSONObject(i);
                    if (one != null) {
                        found.add(one);
                    }
                }
                return found;
            }
            found.add(o);
            return found;
        } catch (final Exception e) {
            return null;
        }
    }

    /**
     * Tries the text once more only to catch what org.json says about it, and where.
     *
     * @param said takes the parser's own words
     * @return how many characters in it gave up, or -1 when it did not say
     */
    private static int failure(final String text, final String[] said) {
        String message = "";
        try {
            if (text.startsWith("[")) {
                new JSONArray(text);
            } else {
                new JSONObject(text);
            }
        } catch (final Exception e) {
            message = e.getMessage() == null ? "" : e.getMessage();
        }
        // The message quotes the whole document after "of", which is no use on a phone.
        final int of = message.indexOf(" of ");
        final String shortened = of > 0 ? message.substring(0, of) : message;
        said[0] = shortened;
        final Matcher at = AT_CHARACTER.matcher(shortened);
        if (at.find()) {
            try {
                return Integer.parseInt(at.group(1));
            } catch (final NumberFormatException ignored) {
                return -1;
            }
        }
        return -1;
    }

    private static String because(final Context context, @Nullable final String message) {
        if (message == null || message.isEmpty()) {
            return context.getString(R.string.json_not_json);
        }
        return context.getString(R.string.json_not_json_because, message);
    }

    /** Which line of a text an offset falls on, counted from 1. */
    private static int lineAt(final String text, final int offset) {
        if (offset <= 0) {
            return 0;
        }
        int line = 1;
        for (int i = 0; i < Math.min(offset, text.length()); i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    /** Things worth saying about a design that reads perfectly well. */
    private static void look(final Context context, final DesignSpec design,
                             final List<String> notes) {
        final List<String> kinds = Arrays.asList(DesignSpec.Element.Type.ALL);
        final List<DesignSpec.Element> all = new ArrayList<>(design.elements);
        all.addAll(design.portrait);
        final List<String> unknown = new ArrayList<>();
        int offPanel = 0;
        for (final DesignSpec.Element element : all) {
            if (element.type != null && !kinds.contains(element.type)
                    && !unknown.contains(element.type)) {
                unknown.add(element.type);
            }
            if (element.x < -1 || element.y < -1
                    || element.x + element.w > 101 || element.y + element.h > 101) {
                offPanel++;
            }
        }
        for (final String kind : unknown) {
            notes.add(context.getString(R.string.json_note_unknown_kind, kind));
        }
        if (offPanel > 0) {
            notes.add(context.getString(R.string.json_note_off_panel, offPanel));
        }
        if (design.elements.isEmpty() || design.portrait.isEmpty()) {
            notes.add(context.getString(R.string.json_note_one_side));
        }
    }

    private static Reading problem(final String why, final int line, final boolean tidied) {
        LOG.debug("pasted text could not be read: {}", why);
        return new Reading(Collections.emptyList(), why, line, tidied,
                Collections.emptyList());
    }

    /** A short line for the screen: what was found, in the phone's language. */
    public static String summary(final Context context, final Reading reading) {
        if (!reading.ok()) {
            return reading.line > 0
                    ? context.getString(R.string.json_bad_at_line, reading.line, reading.problem)
                    : String.valueOf(reading.problem);
        }
        final int elements = count(reading.designs);
        final String many = context.getResources()
                .getQuantityString(R.plurals.json_elements, elements, elements);
        final String what = reading.designs.size() == 1
                ? context.getString(R.string.json_good, reading.designs.get(0).name, many)
                : context.getString(R.string.json_good_many, reading.designs.size(), many);
        return reading.tidied
                ? what + " " + context.getString(R.string.json_tidied)
                : what;
    }

    private static int count(final List<DesignSpec> designs) {
        int all = 0;
        for (final DesignSpec design : designs) {
            all += design.elements.size() + design.portrait.size();
        }
        return all;
    }

    private static String indent(final String text) {
        final StringBuilder out = new StringBuilder();
        for (final String line : text.split("\n", -1)) {
            out.append("  ").append(line).append('\n');
        }
        out.setLength(Math.max(0, out.length() - 1));
        return out.toString();
    }
}
