package de.atc1441.oepllink.design;

import android.content.Context;

import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.R;

/**
 * Everything somebody - or something - needs in order to write a design for one particular
 * panel, as one piece of text to hand over.
 * <p>
 * This exists because the useful way to get a new design is to ask for one, and the thing being
 * asked has never seen the display. It does not know how many pixels there are, how many
 * colours, which way round the panel sits, what the app can tell it about the weather, or what
 * the file is supposed to look like. All of that is here, together with what the variables say
 * at this moment - an author who can see that {@code weather.temp} currently reads "6.2°" needs
 * no further explanation of it.
 * <p>
 * The prose follows the app's language; the schema does not, because the field names in the
 * file are English and a translated schema would be a schema nobody can use.
 */
public final class DesignBrief {

    private DesignBrief() {
    }

    /**
     * The whole handoff.
     *
     * @param current the design being worked on, or null when asking for a new one
     */
    public static String compose(final Context context, final DesignData data,
                                 @Nullable final DesignSpec current) {
        final StringBuilder out = new StringBuilder(4096);

        out.append(context.getString(R.string.brief_intro)).append("\n\n");

        out.append("## ").append(context.getString(R.string.brief_panel_heading)).append('\n');
        out.append(String.format(Locale.ROOT,
                "- %s: %d x %d px\n", context.getString(R.string.brief_panel_size),
                data.panelWidth, data.panelHeight));
        out.append(String.format(Locale.ROOT, "- %s: %d\n",
                context.getString(R.string.brief_panel_colors), data.panelColors));
        out.append("- ").append(context.getString(data.panelColors >= 4
                ? R.string.brief_palette_four : data.panelColors == 3
                ? R.string.brief_palette_three : R.string.brief_palette_two)).append('\n');
        out.append("- ").append(context.getString(R.string.brief_panel_display,
                data.display.getAliasOrName())).append("\n\n");

        out.append("## ").append(context.getString(R.string.brief_rules_heading)).append('\n');
        out.append(context.getString(R.string.brief_rules)).append("\n\n");

        out.append("## ").append(context.getString(R.string.brief_schema_heading)).append('\n');
        out.append(context.getString(R.string.brief_schema_about)).append("\n\n");
        out.append("```json\n").append(SCHEMA).append("\n```\n\n");

        out.append("## ").append(context.getString(R.string.brief_variables_heading))
                .append('\n');
        out.append(context.getString(R.string.brief_variables_about)).append("\n\n");
        out.append("| name | meaning | right now |\n|---|---|---|\n");
        final List<DesignVariables.Variable> variables = DesignVariables.catalogue(data);
        for (final DesignVariables.Variable v : variables) {
            out.append("| `{{").append(v.name).append("}}` | ").append(v.about).append(" | ")
                    .append(v.example.isEmpty() ? "-" : v.example.replace('|', '/'))
                    .append(" |\n");
        }
        out.append('\n');

        out.append("## ").append(context.getString(R.string.brief_icons_heading)).append('\n');
        out.append(context.getString(R.string.brief_icons_about)).append("\n\n");
        final StringBuilder names = new StringBuilder();
        for (final de.atc1441.oepllink.oepl.card.OeplGlyphs.Glyph glyph
                : de.atc1441.oepllink.oepl.card.OeplGlyphs.Glyph.values()) {
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append('`').append(glyph.name().toLowerCase(Locale.ROOT)).append('`');
        }
        for (final String named : de.atc1441.oepllink.oepl.card.OeplIcons.NAMED) {
            names.append(", `").append(named).append('`');
        }
        out.append(names).append("\n\n");

        if (current != null) {
            out.append("## ").append(context.getString(R.string.brief_current_heading))
                    .append('\n');
            out.append(context.getString(R.string.brief_current_about)).append("\n\n");
            out.append("```json\n").append(current.toPrettyJson()).append("\n```\n\n");
        }

        out.append("## ").append(context.getString(R.string.brief_answer_heading)).append('\n');
        out.append(context.getString(R.string.brief_answer));
        return out.toString();
    }

    /** The format itself, written out as an annotated example rather than as a grammar. */
    private static final String SCHEMA =
            "{\n"
            + "  \"format\": \"oepl-design/1\",\n"
            + "  \"name\": \"Kitchen\",\n"
            + "  \"fullBleed\": true,        // true: you draw the whole panel. false: the app\n"
            + "                            //   puts its own title bar and footer around you.\n"
            + "  \"elements\": [\n"
            + "    // Every box is given in percent of the panel. 0,0 is the top left corner,\n"
            + "    // 100,100 the bottom right. w and h are widths, not second corners.\n"
            + "    {\n"
            + "      \"type\": \"box\",       // a filled or outlined rectangle\n"
            + "      \"x\": 0, \"y\": 0, \"w\": 100, \"h\": 16,\n"
            + "      \"color\": \"ink\",      // ink | accent | paper\n"
            + "      \"fill\": true,\n"
            + "      \"stroke\": 0.5         // percent of the panel, when fill is false\n"
            + "    },\n"
            + "    {\n"
            + "      \"type\": \"text\",\n"
            + "      \"text\": \"{{weather.place}}\",\n"
            + "      \"x\": 3, \"y\": 1, \"w\": 60, \"h\": 14,\n"
            + "      \"size\": 0,            // 0: the glyphs fill the box. Otherwise the\n"
            + "                            //   share of the box height they may take, and\n"
            + "                            //   still shrunk when the line would not fit.\n"
            + "      \"bold\": true,\n"
            + "      \"wrap\": false,        // true: break the text over several lines\n"
            + "                            //   inside the box. A sentence wants this; a\n"
            + "                            //   temperature does not.\n"
            + "      \"align\": \"left\",     // left | center | right\n"
            + "      \"valign\": \"middle\",  // top | middle | bottom\n"
            + "      \"color\": \"paper\"\n"
            + "    },\n"
            + "    { \"type\": \"line\", \"x\": 0, \"y\": 50, \"w\": 100, \"h\": 0,\n"
            + "      \"color\": \"ink\", \"stroke\": 0.4 },\n"
            + "    { \"type\": \"weather_icon\", \"x\": 70, \"y\": 20, \"w\": 28, \"h\": 50 },\n"
            + "    { \"type\": \"icon\", \"icon\": \"battery\", \"x\": 90, \"y\": 2, \"w\": 8, \"h\": 10 },\n"
            + "    { \"type\": \"qr\", \"text\": \"https://example.org\",\n"
            + "      \"x\": 72, \"y\": 40, \"w\": 26, \"h\": 55 },\n"
            + "    { \"type\": \"image\", \"x\": 0, \"y\": 0, \"w\": 100, \"h\": 100,\n"
            + "      \"fit\": \"cover\" },   // contain | cover; uses the picture chosen for\n"
            + "                            //   this display in its settings\n"
            + "    { \"type\": \"list\", \"source\": \"calendar\", \"rows\": 4,\n"
            + "      \"x\": 2, \"y\": 55, \"w\": 66, \"h\": 42 },\n"
            + "                            // source: calendar | notifications | readings |\n"
            + "                            //   forecast | news | markets | markets.change |\n"
            + "                            //   polls | pollen\n"
            + "    { \"type\": \"bars\", \"x\": 2, \"y\": 70, \"w\": 96, \"h\": 28 },\n"
            + "                            // the rain of the hours ahead\n"
            + "    { \"type\": \"circle\", \"x\": 86, \"y\": 4, \"w\": 10, \"h\": 16,\n"
            + "      \"fill\": false, \"stroke\": 1 },\n"
            + "    { \"type\": \"progress\", \"text\": \"{{display.battery}}\",\n"
            + "      \"x\": 2, \"y\": 92, \"w\": 40, \"h\": 6, \"stroke\": 1 },\n"
            + "                            // a bar filled to the figure its text reads,\n"
            + "                            //   0 to 100; anything but a number stays empty\n"
            + "    { \"type\": \"chart\", \"source\": \"hours.temp\", \"rows\": 12,\n"
            + "      \"x\": 50, \"y\": 60, \"w\": 48, \"h\": 30, \"fill\": false },\n"
            + "                            // source: hours.temp | hours.rain | days.max |\n"
            + "                            //   days.min | days.rain | polls | market.1 (or\n"
            + "                            //   any symbol of the watch list, market.BTC-EUR)\n"
            + "                            //   | pollen.birch and the other five. rows: how\n"
            + "                            //   many points. fill true draws columns from\n"
            + "                            //   zero, false a line scaled to the series.\n"
            + "    { \"type\": \"clock\", \"x\": 70, \"y\": 20, \"w\": 26, \"h\": 50,\n"
            + "      \"stroke\": 1 },      // a face with hands, at the time it is drawn\n"
            + "    { \"type\": \"moon\", \"x\": 90, \"y\": 70, \"w\": 8, \"h\": 16 },\n"
            + "                            // the moon as it stands tonight\n"
            + "    { \"type\": \"pollen\", \"x\": 3, \"y\": 20, \"w\": 94, \"h\": 76,\n"
            + "      \"rows\": 4 }\n"
            + "                            // the allergy calendar: a row per pollen the owner\n"
            + "                            //   reacts to, rows columns of days across, each\n"
            + "                            //   cell a bar as tall as that day's load\n"
            + "  ],\n"
            + "  \"portrait\": [\n"
            + "    // The same design arranged for a panel taller than it is wide. Send both.\n"
            + "    // Percentages carry a layout from a price tag to a wall panel but not\n"
            + "    // around the corner: what sits beside something on a wide panel belongs\n"
            + "    // under it on a tall one, and three columns become three rows. Each\n"
            + "    // display is handed the one that fits its panel; a square one counts as\n"
            + "    // wide. Leave this list out and the one above is used for everything.\n"
            + "  ]\n"
            + "}";
}
