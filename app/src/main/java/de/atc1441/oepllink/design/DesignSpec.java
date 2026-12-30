package de.atc1441.oepllink.design;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A design somebody wrote rather than one that was programmed: a name and a list of things to
 * draw, each placed as a percentage of whatever panel it lands on.
 * <p>
 * Percentages rather than pixels, and that is the whole reason the format looks the way it does.
 * These displays run from 152x152 to 960x768 with two, three or four colours; a design pinned to
 * pixels is a design for one shelf. A box given as "from 4% to 64% across" lands correctly on
 * every panel, and the text inside it is set to the size the box allows rather than to a size
 * somebody typed.
 * <p>
 * The format is deliberately small. Every field has a sane default, unknown fields are ignored
 * rather than refused, and an element of a kind this version does not know is skipped instead of
 * taking the card down with it - a design written against a later version still draws what it
 * can. See {@code DesignBrief} for the whole of it written out for somebody - or something -
 * composing one from the outside.
 */
public final class DesignSpec {
    /** What the file says it is. Read, not trusted: an unknown version is still attempted. */
    public static final String FORMAT = "oepl-design/1";

    public String id = "";
    public String name = "";
    public String author = "";
    public String note = "";
    /** Drawn over the whole panel, title bar and all; false leaves the app's frame around it. */
    public boolean fullBleed = true;
    /** The wide side: what a panel broader than it is tall gets, and the default for anything. */
    public final List<Element> elements = new ArrayList<>();
    /**
     * The tall side: what a panel taller than it is wide gets, or empty to use the wide one.
     * <p>
     * Percentages carry a layout from a price tag to a wall panel, but they do not carry it
     * around the corner. A weather design with the temperature beside the sky is right on
     * 296x128 and cramped on 128x296, where the same two things belong one above the other.
     * One design, two arrangements, and the panel decides which it gets - rather than a design
     * that is good one way round and tolerated the other.
     */
    public final List<Element> portrait = new ArrayList<>();

    /** One thing to draw. What a field means depends on {@link Element#type}. */
    public static final class Element {
        public String type = Type.TEXT;
        /** The box, in percent of the panel: 0,0 is the top left corner, 100,100 the bottom right. */
        public float x;
        public float y;
        public float w = 100f;
        public float h = 100f;

        /** For text: what to write, with {{variables}} in it. For a QR: what to encode. */
        public String text = "";
        /** How large the text may be, in percent of the box's height; 0 means fill the box. */
        public float size;
        public boolean bold;
        /**
         * For text: break it over several lines inside its box instead of setting one line to
         * whatever the box allows. A sentence wants this; a temperature does not.
         */
        public boolean wrap;
        /** left, center, right. */
        public String align = "left";
        /** top, middle, bottom. */
        public String valign = "top";
        /** ink, accent or paper - the panel's own colours, whatever they happen to be. */
        public String color = "ink";
        /** For a box or a line: filled, or an outline of this thickness in percent of the panel. */
        public boolean fill = true;
        public float stroke = 0.5f;
        /** For an icon: which one; see DesignBrief for the list. */
        public String icon = "";
        /** For a list: which source, and how many rows of it. */
        public String source = "";
        public int rows = 3;
        /** For a picture: how it is fitted into its box. */
        public String fit = "contain";

        /** A copy of this one, for putting the same thing on the other side. */
        public Element copy() {
            final Element other = new Element();
            other.take(this);
            return other;
        }

        /**
         * Becomes the other one, field for field.
         * <p>
         * The editor works on the element itself while the sheet is open, so every slider
         * shows on the panel as it moves. That needs a way back for somebody who dialled
         * about and would rather have what they started with, and this is it: the element
         * kept its place in the design all along, so only its contents are put back.
         */
        public void take(final Element other) {
            type = other.type;
            x = other.x;
            y = other.y;
            w = other.w;
            h = other.h;
            text = other.text;
            size = other.size;
            bold = other.bold;
            wrap = other.wrap;
            align = other.align;
            valign = other.valign;
            color = other.color;
            fill = other.fill;
            stroke = other.stroke;
            icon = other.icon;
            source = other.source;
            rows = other.rows;
            fit = other.fit;
        }

        /** The kinds this version draws. */
        public static final class Type {
            public static final String TEXT = "text";
            public static final String BOX = "box";
            public static final String LINE = "line";
            public static final String ICON = "icon";
            public static final String WEATHER_ICON = "weather_icon";
            public static final String IMAGE = "image";
            public static final String QR = "qr";
            public static final String LIST = "list";
            public static final String BARS = "bars";
            /** A circle, filled or drawn as a ring. */
            public static final String CIRCLE = "circle";
            /** A bar that fills up to a percentage read out of its text. */
            public static final String PROGRESS = "progress";
            /** A series drawn as a line or as columns: the forecast, hour by hour or day by day. */
            public static final String CHART = "chart";
            /** A clock face with hands, which reads at a glance from across a room. */
            public static final String CLOCK = "clock";
            /** The moon as it stands tonight. */
            public static final String MOON = "moon";
            /**
             * The allergy calendar: the pollen somebody reacts to, over the next days.
             * <p>
             * A kind of its own rather than something built out of boxes, because it is a
             * grid whose shape depends on how many allergies are ticked under Content - and
             * because that is what makes it droppable into any design, beside the weather or
             * under a clock, without the design having to know any of it.
             */
            public static final String POLLEN = "pollen";

            /** Every kind this version draws, in the order the editor offers them. */
            public static final String[] ALL = {
                    TEXT, BOX, LINE, CIRCLE, ICON, WEATHER_ICON, IMAGE, QR, LIST, BARS,
                    PROGRESS, CHART, POLLEN, CLOCK, MOON};

            private Type() {
            }
        }
    }

    /**
     * Whether either arrangement draws on one family of things: {@code news}, {@code market},
     * {@code poll}, {@code pollen}.
     * <p>
     * Asked before the picture is drawn, so that a design that shows the headlines has its
     * headlines fetched and a design that shows the weather does not pay for a request it has
     * no use for. Names are matched whole: {@code poll} does not answer for {@code pollen},
     * which would otherwise cost every allergy panel a download of the poll archive.
     */
    public boolean draws(final String family) {
        return draws(elements, family) || draws(portrait, family);
    }

    private static boolean draws(final List<Element> side, final String family) {
        for (final Element e : side) {
            if (family.equals(e.type) || names(e.source, family)) {
                return true;
            }
            int i = 0;
            while (i < e.text.length()) {
                final int open = e.text.indexOf("{{", i);
                final int close = open < 0 ? -1 : e.text.indexOf("}}", open + 2);
                if (close < 0) {
                    break;
                }
                for (final String one : e.text.substring(open + 2, close).split("\\|")) {
                    if (names(one.trim(), family)) {
                        return true;
                    }
                }
                i = close + 2;
            }
        }
        return false;
    }

    /** Whether one name belongs to a family: the family itself, or something under it. */
    private static boolean names(@Nullable final String name, final String family) {
        return name != null && (family.equals(name) || name.startsWith(family + "."));
    }

    // ------------------------------------------------------------------ reading and writing

    public static DesignSpec fromJson(final String raw) throws JSONException {
        return fromJson(new JSONObject(raw));
    }

    public static DesignSpec fromJson(final JSONObject json) {
        final DesignSpec design = new DesignSpec();
        design.id = json.optString("id", "");
        design.name = json.optString("name", "");
        design.author = json.optString("author", "");
        design.note = json.optString("note", "");
        design.fullBleed = json.optBoolean("fullBleed", true);
        read(json.optJSONArray("elements"), design.elements);
        read(json.optJSONArray("portrait"), design.portrait);
        if (design.id.isEmpty()) {
            design.id = slug(design.name);
        }
        return design;
    }

    private static void read(@Nullable final JSONArray elements, final List<Element> into) {
        for (int i = 0; elements != null && i < elements.length(); i++) {
            final JSONObject e = elements.optJSONObject(i);
            if (e == null) {
                continue;
            }
            final Element element = new Element();
            element.type = e.optString("type", Element.Type.TEXT);
            element.x = (float) e.optDouble("x", 0);
            element.y = (float) e.optDouble("y", 0);
            element.w = (float) e.optDouble("w", 100);
            element.h = (float) e.optDouble("h", 100);
            element.text = e.optString("text", "");
            element.size = (float) e.optDouble("size", 0);
            element.bold = e.optBoolean("bold", false);
            element.wrap = e.optBoolean("wrap", false);
            element.align = e.optString("align", "left");
            element.valign = e.optString("valign", "top");
            element.color = e.optString("color", "ink");
            element.fill = e.optBoolean("fill", true);
            element.stroke = (float) e.optDouble("stroke", 0.5);
            element.icon = e.optString("icon", "");
            element.source = e.optString("source", "");
            element.rows = e.optInt("rows", 3);
            element.fit = e.optString("fit", "contain");
            into.add(element);
        }
    }

    public JSONObject toJson() throws JSONException {
        final JSONObject json = new JSONObject();
        json.put("format", FORMAT);
        json.put("id", id);
        json.put("name", name);
        if (!author.isEmpty()) {
            json.put("author", author);
        }
        if (!note.isEmpty()) {
            json.put("note", note);
        }
        json.put("fullBleed", fullBleed);
        json.put("elements", written(elements));
        if (!portrait.isEmpty()) {
            json.put("portrait", written(portrait));
        }
        return json;
    }

    /** The kinds that draw a number of something: rows of a list, points, days. */
    private static boolean countsRows(final String type) {
        return Element.Type.LIST.equals(type) || Element.Type.CHART.equals(type)
                || Element.Type.POLLEN.equals(type);
    }

    /** The kinds whose look is decided by fill and thickness, and so have to keep both. */
    private static boolean drawsAShape(final String type) {
        return Element.Type.BOX.equals(type) || Element.Type.LINE.equals(type)
                || Element.Type.CIRCLE.equals(type) || Element.Type.CHART.equals(type);
    }

    private static JSONArray written(final List<Element> elements) throws JSONException {
        final JSONArray array = new JSONArray();
        for (final Element e : elements) {
            final JSONObject o = new JSONObject();
            o.put("type", e.type);
            o.put("x", round(e.x));
            o.put("y", round(e.y));
            o.put("w", round(e.w));
            o.put("h", round(e.h));
            if (!e.text.isEmpty()) {
                o.put("text", e.text);
            }
            if (e.size > 0f) {
                o.put("size", round(e.size));
            }
            if (e.bold) {
                o.put("bold", true);
            }
            if (e.wrap) {
                o.put("wrap", true);
            }
            if (!"left".equals(e.align)) {
                o.put("align", e.align);
            }
            if (!"top".equals(e.valign)) {
                o.put("valign", e.valign);
            }
            if (!"ink".equals(e.color)) {
                o.put("color", e.color);
            }
            // Every kind that draws a shape keeps its fill and its thickness. Writing these
            // only for a box and a line was a quiet loss: a ring saved from the editor came
            // back a disc, and a chart drawn as a line came back as columns, because both
            // fields fall back to "filled, half a percent thick" when the file is silent.
            if (drawsAShape(e.type)) {
                o.put("fill", e.fill);
                o.put("stroke", round(e.stroke));
            } else if (Element.Type.PROGRESS.equals(e.type)
                    || Element.Type.CLOCK.equals(e.type)) {
                o.put("stroke", round(e.stroke));
            }
            if (!e.icon.isEmpty()) {
                o.put("icon", e.icon);
            }
            // A chart always carries its series, because an empty source is a chart of the
            // hours ahead rather than a chart of nothing.
            if (!e.source.isEmpty() || Element.Type.CHART.equals(e.type)) {
                o.put("source", e.source);
            }
            // And every kind that counts something keeps the count. The allergy calendar has
            // no source of its own - it draws what was ticked under Content - so hanging the
            // count off the source quietly turned its four columns back into three every time
            // a design was saved.
            if (countsRows(e.type)) {
                o.put("rows", e.rows);
            }
            if (Element.Type.IMAGE.equals(e.type)) {
                o.put("fit", e.fit);
            }
            array.put(o);
        }
        return array;
    }

    // ------------------------------------------------------------------ the two sides

    /** Which arrangement a panel of this shape gets. A square panel counts as a wide one. */
    public List<Element> forPanel(final float width, final float height) {
        return height > width && !portrait.isEmpty() ? portrait : elements;
    }

    /** The arrangement being worked on, whether or not anything has been put in it yet. */
    public List<Element> side(final boolean tall) {
        return tall ? portrait : elements;
    }

    /** Whether this design has an arrangement of its own for that shape. */
    public boolean has(final boolean tall) {
        return !side(tall).isEmpty();
    }

    /** Copies one side over the other, as the starting point for arranging it differently. */
    public void copyAcross(final boolean fromTall) {
        final List<Element> from = side(fromTall);
        final List<Element> to = side(!fromTall);
        to.clear();
        for (final Element e : from) {
            to.add(e.copy());
        }
    }

    public String toPrettyJson() {
        try {
            // org.json writes a forward slash as \/, which is valid and which nobody writes by
            // hand. This file is read by people, and handed to something that was asked to
            // write one like it, so it comes out the way a person would type it.
            return toJson().toString(2).replace("\\/", "/");
        } catch (final JSONException e) {
            return "{}";
        }
    }

    public DesignSpec copy() {
        try {
            return fromJson(toJson());
        } catch (final JSONException e) {
            return new DesignSpec();
        }
    }

    private static double round(final float value) {
        return Math.round(value * 100f) / 100.0;
    }

    /** A file-safe, stable name for a design, made from what it is called. */
    public static String slug(@Nullable final String name) {
        final StringBuilder out = new StringBuilder();
        final String source = transliterate(name == null ? "" : name)
                .toLowerCase(Locale.ROOT);
        for (int i = 0; i < source.length() && out.length() < 24; i++) {
            final char c = source.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                out.append(c);
            } else if (out.length() > 0 && out.charAt(out.length() - 1) != '_') {
                out.append('_');
            }
        }
        while (out.length() > 0 && out.charAt(out.length() - 1) == '_') {
            out.deleteCharAt(out.length() - 1);
        }
        if (out.length() == 0) {
            out.append("design");
        }
        // Long enough that two designs made in the same minute cannot land on the same name.
        // It used to be the clock modulo a hundred thousand, which comes round every hundred
        // seconds - two designs called the same thing, made a hundred seconds apart, were one
        // design and the second quietly replaced the first.
        final String stamp = Long.toString(System.currentTimeMillis(), 36);
        return out + "_" + stamp.substring(Math.max(0, stamp.length() - 5))
                + Long.toString(Math.round(Math.random() * 1295), 36);
    }

    /**
     * German, and the rest of Latin Europe, written the way a file name can hold it.
     * <p>
     * Without this a design called "Küche" became "k_che" and one called "Büro" "b_ro": the
     * app is in German, people name things in German, and the name is what they see again
     * when they export the file and look for it.
     */
    private static String transliterate(final String name) {
        final StringBuilder out = new StringBuilder(name.length() + 4);
        for (int i = 0; i < name.length(); i++) {
            final char c = name.charAt(i);
            switch (c) {
                case '\u00e4': out.append("ae"); break;
                case '\u00c4': out.append("Ae"); break;
                case '\u00f6': out.append("oe"); break;
                case '\u00d6': out.append("Oe"); break;
                case '\u00fc': out.append("ue"); break;
                case '\u00dc': out.append("Ue"); break;
                case '\u00df': out.append("ss"); break;
                default:
                    // everything else that carries a mark: keep the letter, drop the mark
                    final String one = java.text.Normalizer.normalize(String.valueOf(c),
                            java.text.Normalizer.Form.NFD);
                    for (int j = 0; j < one.length(); j++) {
                        if (Character.getType(one.charAt(j))
                                != Character.NON_SPACING_MARK) {
                            out.append(one.charAt(j));
                        }
                    }
                    break;
            }
        }
        return out.toString();
    }
}
