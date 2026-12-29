package de.atc1441.oepllink.design;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/** The design file: what is written has to be what is read back. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class DesignSpecTest {

    private static DesignSpec sample() {
        final DesignSpec design = new DesignSpec();
        design.name = "Kitchen";
        design.id = "kitchen";
        final DesignSpec.Element bar = new DesignSpec.Element();
        bar.type = DesignSpec.Element.Type.BOX;
        bar.x = 0; bar.y = 0; bar.w = 100; bar.h = 22;
        design.elements.add(bar);
        final DesignSpec.Element text = new DesignSpec.Element();
        text.type = DesignSpec.Element.Type.TEXT;
        text.text = "{{weather.temp}}";
        text.x = 3; text.y = 26; text.w = 62; text.h = 56;
        text.bold = true;
        text.align = "center";
        text.color = "accent";
        design.elements.add(text);
        return design;
    }

    @Test
    public void writesSomethingAtAll() {
        final String json = sample().toPrettyJson();
        assertFalse("the file must not come out empty", json.isEmpty());
        assertTrue(json.contains("\"name\": \"Kitchen\""));
        assertTrue(json.contains("weather.temp"));
    }

    @Test
    public void surviveTheRoundTrip() throws Exception {
        final DesignSpec read = DesignSpec.fromJson(sample().toPrettyJson());
        assertEquals("Kitchen", read.name);
        assertEquals(2, read.elements.size());
        assertEquals(DesignSpec.Element.Type.BOX, read.elements.get(0).type);
        final DesignSpec.Element text = read.elements.get(1);
        assertEquals("{{weather.temp}}", text.text);
        assertEquals(62f, text.w, 0.01f);
        assertTrue(text.bold);
        assertEquals("center", text.align);
        assertEquals("accent", text.color);
    }

    @Test
    public void wrappingIsCarriedThroughTheFileAndLeftOutWhenItIsOff() throws Exception {
        final DesignSpec design = sample();
        design.elements.get(1).wrap = true;
        final String json = design.toPrettyJson();
        assertTrue("a wrapped text has to say so in the file", json.contains("\"wrap\": true"));
        assertTrue(DesignSpec.fromJson(json).elements.get(1).wrap);

        design.elements.get(1).wrap = false;
        // the default is a single line, and a file full of defaults written out is noise
        assertFalse(design.toPrettyJson().contains("wrap"));
        assertFalse(DesignSpec.fromJson(design.toPrettyJson()).elements.get(1).wrap);
    }

    @Test
    public void bothArrangementsSurviveTheRoundTripAndOnlyTheSecondIsOptional()
            throws Exception {
        final DesignSpec design = sample();
        // a design with one side writes one list, the way every file written so far has
        assertFalse(design.toPrettyJson().contains("portrait"));
        assertTrue(DesignSpec.fromJson(design.toPrettyJson()).portrait.isEmpty());

        design.copyAcross(false);
        design.portrait.get(1).text = "{{now.time}}";
        final DesignSpec read = DesignSpec.fromJson(design.toPrettyJson());
        assertEquals(2, read.elements.size());
        assertEquals(2, read.portrait.size());
        assertEquals("{{weather.temp}}", read.elements.get(1).text);
        assertEquals("{{now.time}}", read.portrait.get(1).text);
    }

    @Test
    public void aPanelIsHandedTheArrangementThatFitsIt() {
        final DesignSpec design = sample();
        // with one side, every panel gets it - which is what keeps older designs working
        assertSame(design.elements, design.forPanel(296, 128));
        assertSame(design.elements, design.forPanel(128, 296));

        design.copyAcross(false);
        assertSame(design.elements, design.forPanel(296, 128));
        assertSame("a square panel is a wide one", design.elements, design.forPanel(152, 152));
        assertSame(design.portrait, design.forPanel(128, 296));
    }

    @Test
    public void copyingOneSideAcrossLeavesTwoThatCanBeMovedApart() {
        final DesignSpec design = sample();
        design.copyAcross(false);
        design.portrait.get(0).y = 50f;
        assertEquals("moving one side must not move the other",
                0f, design.elements.get(0).y, 0.01f);
        // and doing it again overwrites rather than appends
        design.copyAcross(false);
        assertEquals(design.elements.size(), design.portrait.size());
        assertEquals(0f, design.portrait.get(0).y, 0.01f);
    }

    @Test
    public void readsOneOutOfWhateverItArrivedIn() {
        final List<DesignSpec> taken = DesignStore.fromText(
                "Here you go!\n```json\n" + sample().toPrettyJson() + "\n```\nHope that helps.");
        assertEquals(1, taken.size());
        assertEquals("Kitchen", taken.get(0).name);
    }

    /**
     * A ring stays a ring and a line chart stays a line.
     * <p>
     * Both fields fall back to "filled, half a percent thick" when the file is silent, so a
     * kind that draws a shape has to write them even when they look like defaults - otherwise
     * opening a design in the editor and keeping it turns every ring into a disc and every
     * curve into a row of columns.
     */
    @Test
    public void howAShapeIsDrawnSurvivesBeingSaved() throws Exception {
        final DesignSpec design = new DesignSpec();
        design.name = "Shapes";
        for (final String type : new String[]{DesignSpec.Element.Type.CIRCLE,
                DesignSpec.Element.Type.CHART, DesignSpec.Element.Type.PROGRESS,
                DesignSpec.Element.Type.CLOCK}) {
            final DesignSpec.Element e = new DesignSpec.Element();
            e.type = type;
            e.fill = false;
            e.stroke = 1.4f;
            e.rows = 9;
            design.elements.add(e);
        }

        final List<DesignSpec.Element> back =
                DesignSpec.fromJson(design.toPrettyJson()).elements;
        assertEquals(4, back.size());
        for (final DesignSpec.Element e : back) {
            assertEquals(e.type + " lost how thick it is drawn", 1.4f, e.stroke, 0.01f);
            if (!DesignSpec.Element.Type.PROGRESS.equals(e.type)
                    && !DesignSpec.Element.Type.CLOCK.equals(e.type)) {
                assertFalse(e.type + " came back filled", e.fill);
            }
        }
        // and a chart keeps how many points it draws, with or without a series named
        assertEquals(9, back.get(1).rows);
    }

    @Test
    public void anUnknownKindDoesNotTakeTheFileDown() throws Exception {
        final DesignSpec read = DesignSpec.fromJson(
                "{\"name\":\"X\",\"elements\":[{\"type\":\"something_later\"},"
                        + "{\"type\":\"text\",\"text\":\"hello\"}]}");
        assertEquals(2, read.elements.size());
        assertEquals("hello", read.elements.get(1).text);
    }

    @Test
    public void aGermanNameSurvivesIntoTheFileName() {
        assertTrue(DesignSpec.slug("K\u00fcche").startsWith("kueche_"));
        assertTrue(DesignSpec.slug("B\u00fcro").startsWith("buero_"));
        assertTrue(DesignSpec.slug("Gr\u00f6\u00dfe").startsWith("groesse_"));
        assertTrue(DesignSpec.slug("\u00c4nderung").startsWith("aenderung_"));
        // and the rest of Latin Europe keeps its letters, loses its marks
        assertTrue(DesignSpec.slug("Caf\u00e9").startsWith("cafe_"));
    }

    @Test
    public void twoDesignsOfTheSameNameAreTwoDesigns() {
        final java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 200; i++) {
            seen.add(DesignSpec.slug("Kueche"));
        }
        // the suffix used to be the clock modulo a hundred thousand, which comes round every
        // hundred seconds - two of the same name made either side of that were one design
        assertTrue("the names must not collide in a tight loop", seen.size() > 150);
    }

    @Test
    public void anImportedDesignKeepsItsIdentity() throws Exception {
        final DesignSpec first = sample();
        first.id = "kueche_abc12x";
        final DesignSpec read = DesignSpec.fromJson(first.toPrettyJson());
        assertEquals("exporting and importing again must update, not duplicate",
                "kueche_abc12x", read.id);
    }
}
