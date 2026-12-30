package de.atc1441.oepllink.design;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.oepl.card.OeplGlyphs;
import de.atc1441.oepllink.oepl.card.OeplIcons;

/**
 * The designs the app ships with, held to the same rules an outside author is given.
 * <p>
 * These go out with every copy of the app and are the first thing anybody opens in the editor,
 * so a sample that names a variable nobody answers, or that puts two lines of text in the same
 * place, teaches the wrong thing to everybody who copies it. The geometry is checked in percent
 * rather than in pixels on purpose: that is the space the format is written in, and a design
 * whose boxes are disjoint there is disjoint on every panel, which is the whole point of the
 * format.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DesignSamplesTest {

    private static final String FOLDER = "designs";

    /** Every variable name the app answers, as a design may write it. */
    private static Set<String> knownVariables() {
        final Context context = ApplicationProvider.getApplicationContext();
        Displays.add(context, "AA:BB:CC:DD:EE:01", "Panel");
        final DesignData data = DesignData.of(context,
                Displays.byAddress("AA:BB:CC:DD:EE:01"));
        final Set<String> names = new HashSet<>();
        for (final DesignVariables.Variable v : DesignVariables.catalogue(data)) {
            names.add(v.name);
        }
        // The catalogue names one of each numbered family; the rest answer just the same.
        for (int i = 1; i <= 8; i++) {
            for (final String tail : new String[]{"when", "title", "time", "date", "weekday",
                    "location"}) {
                names.add("event." + i + "." + tail);
            }
        }
        for (int i = 1; i <= 6; i++) {
            for (final String tail : new String[]{"app", "title", "body", "time"}) {
                names.add("note." + i + "." + tail);
            }
        }
        for (int i = 1; i <= 12; i++) {
            for (final String tail : new String[]{"label", "value", "section"}) {
                names.add("reading." + i + "." + tail);
            }
        }
        for (int i = 1; i <= 5; i++) {
            for (final String tail : new String[]{"name", "min", "max", "rain", "condition"}) {
                names.add("weather.d" + i + "." + tail);
            }
        }
        for (int i = 1; i <= 24; i++) {
            for (final String tail : new String[]{"time", "temp", "rain", "condition"}) {
                names.add("weather.h" + i + "." + tail);
            }
        }
        for (int i = 1; i <= 16; i++) {
            for (final String tail : new String[]{"title", "body"}) {
                names.add("news." + i + "." + tail);
            }
        }
        for (int i = 1; i <= 10; i++) {
            for (final String tail : new String[]{"name", "symbol", "price", "cur", "money",
                    "change", "changeAbs", "sign"}) {
                names.add("market." + i + "." + tail);
            }
            for (final String tail : new String[]{"party", "value", "number"}) {
                names.add("poll." + i + "." + tail);
            }
        }
        for (int i = 1; i <= 6; i++) {
            for (final String tail : new String[]{"name", "level", "band", "value"}) {
                names.add("pollen." + i + "." + tail);
            }
        }
        // the pollen is also nameable by plant, and the calendar's columns by number
        for (final String plant : new String[]{"alder", "birch", "grass", "mugwort", "ragweed",
                "olive"}) {
            for (final String tail : new String[]{"name", "level", "band", "value"}) {
                names.add("pollen." + plant + "." + tail);
            }
        }
        for (int i = 1; i <= 4; i++) {
            names.add("pollen.d" + i + ".name");
        }
        return names;
    }

    private static List<String> ids() {
        final List<String> ids = new ArrayList<>();
        try {
            final String[] files = ApplicationProvider.<Context>getApplicationContext()
                    .getAssets().list(FOLDER);
            assertNotNull(files);
            for (final String file : files) {
                if (file.endsWith(".json")) {
                    ids.add(file.substring(0, file.length() - 5));
                }
            }
        } catch (final Exception e) {
            throw new AssertionError("the designs folder should be in the assets", e);
        }
        return ids;
    }

    private static String raw(final String id) throws Exception {
        try (InputStream in = ApplicationProvider.<Context>getApplicationContext()
                .getAssets().open(FOLDER + "/" + id + ".json")) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] chunk = new byte[4096];
            int read;
            while ((read = in.read(chunk)) > 0) {
                out.write(chunk, 0, read);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    /**
     * Both arrangements of one design: the wide one and the tall one.
     * <p>
     * Every rule here applies to each of them on its own. A design is two layouts of one idea,
     * and a sample whose tall side names a variable nobody answers teaches that to everybody
     * who opens it on a tag stood on end.
     */
    private static List<List<DesignSpec.Element>> sides(final String id) throws Exception {
        final DesignSpec design = DesignSpec.fromJson(raw(id));
        final List<List<DesignSpec.Element>> both = new ArrayList<>();
        both.add(design.elements);
        both.add(design.portrait);
        return both;
    }

    /** Every element of both sides at once, for the rules that are about one element. */
    private static List<DesignSpec.Element> everything(final String id) throws Exception {
        final List<DesignSpec.Element> all = new ArrayList<>();
        for (final List<DesignSpec.Element> side : sides(id)) {
            all.addAll(side);
        }
        return all;
    }

    // ------------------------------------------------------------------ the checks

    @Test
    public void theAppBringsAShelfOfThemAndKnowsAboutEveryOne() {
        final List<String> onDisk = ids();
        assertTrue("a handful of examples is not a shelf", onDisk.size() >= 10);
        assertEquals("every file has to be listed in DesignSamples, and the other way round",
                new HashSet<>(onDisk), new HashSet<>(installedIds()));
        assertEquals(onDisk.size(), DesignSamples.count());
    }

    /** What {@link DesignSamples} writes out, read back from the folder it writes into. */
    private static List<String> installedIds() {
        final Context context = ApplicationProvider.getApplicationContext();
        App.getPrefs().edit().clear().apply();
        assertTrue(DesignSamples.anythingToOffer(context));
        assertEquals(DesignSamples.count(), DesignSamples.install(context));
        // and a second start writes nothing more, which is what keeps an edited sample edited
        assertFalse(DesignSamples.anythingToOffer(context));
        assertEquals(0, DesignSamples.install(context));

        final List<String> ids = new ArrayList<>();
        for (final DesignSpec design : DesignStore.all(context)) {
            ids.add(design.id);
        }
        return ids;
    }

    @Test
    public void eachOneIsNamedAndExplainedInTheAppsOwnLanguage() {
        final Context context = ApplicationProvider.getApplicationContext();
        App.getPrefs().edit().clear().apply();
        DesignSamples.install(context);
        for (final DesignSpec design : DesignStore.all(context)) {
            assertFalse(design.id + " should be named", design.name.trim().isEmpty());
            assertFalse(design.id + " should say what to change first",
                    design.note.trim().isEmpty());
            // the name in the file is English; what is shown comes from the resources
            assertFalse(design.id + " still carries the name out of the file",
                    design.name.equals(design.id));
        }
    }

    @Test
    public void everyFileSaysWhatItIsAndCarriesItsOwnId() throws Exception {
        for (final String id : ids()) {
            final JSONObject json = new JSONObject(raw(id));
            assertEquals(id + ": wrong format marker", DesignSpec.FORMAT,
                    json.optString("format"));
            assertEquals(id + ": the id has to match the file name", id, json.optString("id"));
            assertTrue(id + " should actually draw something",
                    DesignSpec.fromJson(json).elements.size() >= 3);
        }
    }

    @Test
    public void everyOneOfThemIsArrangedBothWaysRound() throws Exception {
        for (final String id : ids()) {
            final DesignSpec design = DesignSpec.fromJson(raw(id));
            assertTrue(id + " has no wide arrangement", design.elements.size() >= 3);
            assertTrue(id + " has no tall arrangement", design.portrait.size() >= 3);
            // and the panel is handed the right one
            assertSame(id, design.elements, design.forPanel(296, 128));
            assertSame(id, design.elements, design.forPanel(152, 152));
            assertSame(id, design.portrait, design.forPanel(128, 296));
        }
    }

    @Test
    public void nothingIsDrawnWithAKindOrAnIconOrASourceTheAppDoesNotKnow() throws Exception {
        // Straight from the editor's own list, so a kind added there and never drawn, or a
        // sample written against a kind that has since gone, is caught here rather than on
        // somebody's wall.
        final Set<String> types = new HashSet<>(
                Arrays.asList(DesignSpec.Element.Type.ALL));
        final Set<String> sources = new HashSet<>(Arrays.asList(
                "calendar", "notifications", "readings", "forecast", "news", "markets",
                "markets.change", "polls", "pollen"));
        final Set<String> series = new HashSet<>(Arrays.asList(
                "hours.temp", "hours.rain", "days.max", "days.min", "days.rain", "polls",
                "market.1", "market.2", "market.3", "pollen.alder", "pollen.birch",
                "pollen.grass", "pollen.mugwort", "pollen.ragweed", "pollen.olive"));
        final Set<String> icons = new HashSet<>();
        for (final OeplGlyphs.Glyph glyph : OeplGlyphs.Glyph.values()) {
            icons.add(glyph.name().toLowerCase(Locale.ROOT));
        }
        // and the ones drawn from the weather face, which are pickable by picture
        icons.addAll(Arrays.asList(OeplIcons.NAMED));
        for (final String id : ids()) {
            for (final DesignSpec.Element e : everything(id)) {
                assertTrue(id + ": unknown kind " + e.type, types.contains(e.type));
                assertTrue(id + ": unknown colour " + e.color,
                        Arrays.asList("ink", "accent", "paper").contains(e.color));
                assertTrue(id + ": unknown alignment " + e.align,
                        Arrays.asList("left", "center", "right").contains(e.align));
                assertTrue(id + ": unknown vertical alignment " + e.valign,
                        Arrays.asList("top", "middle", "bottom").contains(e.valign));
                if (!e.icon.isEmpty()) {
                    assertTrue(id + ": unknown icon " + e.icon, icons.contains(e.icon));
                }
                if (DesignSpec.Element.Type.LIST.equals(e.type)) {
                    assertTrue(id + ": unknown list source " + e.source,
                            sources.contains(e.source));
                    assertTrue(id + ": a list of " + e.rows + " rows",
                            e.rows >= 1 && e.rows <= 12);
                }
                if (DesignSpec.Element.Type.POLLEN.equals(e.type)) {
                    assertTrue(id + ": a calendar of " + e.rows + " days",
                            e.rows >= 1 && e.rows <= 4);
                }
                if (DesignSpec.Element.Type.CHART.equals(e.type)) {
                    assertTrue(id + ": unknown chart series " + e.source,
                            series.contains(e.source));
                    assertTrue(id + ": a chart of " + e.rows + " points",
                            e.rows >= 2 && e.rows <= 48);
                }
            }
        }
    }

    @Test
    public void everyVariableAnyOfThemWritesIsOneTheAppAnswers() throws Exception {
        final Set<String> known = knownVariables();
        final List<String> unknown = new ArrayList<>();
        for (final String id : ids()) {
            for (final DesignSpec.Element e : everything(id)) {
                for (final String name : mentioned(e.text)) {
                    if (!known.contains(name)) {
                        unknown.add(id + ": {{" + name + "}}");
                    }
                }
            }
        }
        assertEquals("a sample that writes a variable nobody answers teaches it to everybody "
                + "who copies it: " + unknown, 0, unknown.size());
    }

    private static List<String> mentioned(final String text) {
        final List<String> names = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            final int open = text.indexOf("{{", i);
            if (open < 0) {
                break;
            }
            final int close = text.indexOf("}}", open + 2);
            if (close < 0) {
                break;
            }
            // a placeholder may name several things, the first that says anything winning,
            // and every one of them has to be a name the app answers
            for (final String one : text.substring(open + 2, close).trim().split("\\|")) {
                if (!one.trim().isEmpty()) {
                    names.add(one.trim());
                }
            }
            i = close + 2;
        }
        return names;
    }

    @Test
    public void nothingReachesOffThePanel() throws Exception {
        final List<String> escapes = new ArrayList<>();
        for (final String id : ids()) {
            for (final DesignSpec.Element e : everything(id)) {
                if (e.x < 0f || e.y < 0f || e.x + e.w > 100.01f || e.y + e.h > 100.01f) {
                    escapes.add(String.format(Locale.ROOT, "%s: %s at %.1f,%.1f %.1fx%.1f",
                            id, e.type, e.x, e.y, e.w, e.h));
                }
            }
        }
        assertEquals("boxes off the panel: " + escapes, 0, escapes.size());
    }

    /**
     * Two pieces of text may never share a box.
     * <p>
     * Checked in percent, which is where it matters: the text of an element is set to the size
     * its own box allows, so two boxes that do not touch cannot produce two lines that do -
     * on a price tag or on a nine inch panel. The sweep in OeplLayoutAuditTest does the same
     * thing in pixels for the cards the app draws from Java.
     */
    @Test
    public void noTwoPiecesOfTextShareABox() throws Exception {
        final List<String> collisions = new ArrayList<>();
        for (final String id : ids()) {
            for (final List<DesignSpec.Element> side : sides(id)) {
                final List<DesignSpec.Element> texts = new ArrayList<>();
                for (final DesignSpec.Element e : side) {
                    if (DesignSpec.Element.Type.TEXT.equals(e.type)
                            || DesignSpec.Element.Type.LIST.equals(e.type)) {
                        texts.add(e);
                    }
                }
                for (int i = 0; i < texts.size(); i++) {
                    for (int j = i + 1; j < texts.size(); j++) {
                        final float shared = overlap(texts.get(i), texts.get(j));
                        if (shared > 0.01f) {
                            collisions.add(String.format(Locale.ROOT, "%s: %s <> %s, %.2f %%",
                                    id, texts.get(i).text, texts.get(j).text, shared));
                        }
                    }
                }
            }
        }
        assertEquals("text on top of text: " + collisions, 0, collisions.size());
    }

    private static float overlap(final DesignSpec.Element a, final DesignSpec.Element b) {
        final float left = Math.max(a.x, b.x);
        final float right = Math.min(a.x + a.w, b.x + b.w);
        final float top = Math.max(a.y, b.y);
        final float bottom = Math.min(a.y + a.h, b.y + b.h);
        return Math.max(0f, right - left) * Math.max(0f, bottom - top);
    }
}
