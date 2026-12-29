package de.atc1441.oepllink.design;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * What actually lands on the clipboard when somebody asks for a design somewhere else and
 * copies the answer. Every one of these was a paste that used to be refused.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DesignJsonTest {

    private static final String PLAIN = "{\n"
            + "  \"name\": \"Hamburg week\",\n"
            + "  \"elements\": [\n"
            + "    {\"type\": \"text\", \"x\": 4, \"y\": 4, \"w\": 60, \"h\": 20,"
            + " \"text\": \"{{weather.temp}}\"},\n"
            + "    {\"type\": \"weather_icon\", \"x\": 70, \"y\": 4, \"w\": 26, \"h\": 30}\n"
            + "  ]\n"
            + "}";

    private Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    private DesignJson.Reading read(final String raw) {
        return DesignJson.read(context(), raw);
    }

    @Test
    public void aBareFileGoesInAsItIs() {
        final DesignJson.Reading reading = read(PLAIN);
        assertTrue(reading.ok());
        assertEquals(1, reading.designs.size());
        assertEquals("Hamburg week", reading.designs.get(0).name);
        assertEquals(2, reading.designs.get(0).elements.size());
        assertFalse(reading.tidied);
    }

    @Test
    public void aCodeFenceWithASentenceEitherSideOfIt() {
        final String pasted = "Sure! Here is a design for your 2.9 inch panel:\n\n"
                + "```json\n" + PLAIN + "\n```\n\n"
                + "Let me know if you want the {{weather.temp}} larger.";
        final DesignJson.Reading reading = read(pasted);
        assertTrue(reading.ok());
        assertTrue(reading.tidied);
        assertEquals("Hamburg week", reading.designs.get(0).name);
    }

    @Test
    public void aSentenceAfterItThatHasBracesInIt() {
        // The old reader cut to the last brace in the whole text, which swallowed this line
        // and left the design unreadable.
        final String pasted = PLAIN + "\n\nThe {{weather.temp}} variable fills itself in.";
        final DesignJson.Reading reading = read(pasted);
        assertTrue(reading.ok());
        assertEquals(2, reading.designs.get(0).elements.size());
    }

    @Test
    public void theQuotationMarksAChatWindowPutsIn() {
        final String curly = PLAIN.replace('"', '\u201c');
        final DesignJson.Reading reading = read(curly);
        assertTrue(reading.ok());
        assertTrue(reading.tidied);
        assertEquals("Hamburg week", reading.designs.get(0).name);
    }

    @Test
    public void commentsExplainingTheLines() {
        final String withComments = "{\n"
                + "  // the card for the kitchen\n"
                + "  \"name\": \"Hamburg week\",\n"
                + "  \"elements\": [\n"
                + "    {\"type\": \"text\", \"x\": 4, \"y\": 4, \"w\": 60, \"h\": 20,"
                + " \"text\": \"hi\"}  /* the big number */\n"
                + "  ]\n"
                + "}";
        final DesignJson.Reading reading = read(withComments);
        assertTrue(reading.ok());
        assertEquals(1, reading.designs.get(0).elements.size());
    }

    @Test
    public void oneCommaTooMany() {
        final String trailing = "{\"name\": \"X\", \"elements\": ["
                + "{\"type\": \"text\", \"text\": \"hi\", \"w\": 10, \"h\": 10},"
                + "]}";
        assertTrue(read(trailing).ok());
    }

    @Test
    public void aSlashInATextIsNotAComment() {
        final String slashes = "{\"name\": \"24/7\", \"elements\": ["
                + "{\"type\": \"text\", \"text\": \"https://a.b // not a comment\","
                + " \"w\": 10, \"h\": 10}]}";
        final DesignJson.Reading reading = read(slashes);
        assertTrue(reading.ok());
        assertEquals("24/7", reading.designs.get(0).name);
        assertEquals("https://a.b // not a comment",
                reading.designs.get(0).elements.get(0).text);
    }

    @Test
    public void severalOfferedAtOnce() {
        final DesignJson.Reading reading = read("[" + PLAIN + "," + PLAIN + "]");
        assertTrue(reading.ok());
        assertEquals(2, reading.designs.size());
    }

    @Test
    public void jsonThatIsNotADesignSaysSo() {
        final DesignJson.Reading reading = read("{\"hello\": \"world\"}");
        assertFalse(reading.ok());
        assertNotNull(reading.problem);
        assertTrue(reading.problem.contains("elements"));
    }

    @Test
    public void somethingBrokenSaysWhichLine() {
        final String broken = "{\n"
                + "  \"name\": \"X\",\n"
                + "  \"elements\": [\n"
                + "    {\"type\": \"text\" \"text\": \"a comma is missing\"}\n"
                + "  ]\n"
                + "}";
        final DesignJson.Reading reading = read(broken);
        assertFalse(reading.ok());
        assertTrue("should point at line 4, pointed at " + reading.line, reading.line >= 3);
        assertTrue(DesignJson.summary(context(), reading).contains("4")
                || DesignJson.summary(context(), reading).contains("3"));
    }

    @Test
    public void anEmptyFieldIsNotAnError() {
        final DesignJson.Reading reading = read("   ");
        assertFalse(reading.ok());
        assertNotNull(reading.problem);
    }

    @Test
    public void aKindThisVersionDoesNotKnowIsWorthSaying() {
        final String future = "{\"name\": \"X\", \"elements\": ["
                + "{\"type\": \"hologram\", \"w\": 10, \"h\": 10}]}";
        final DesignJson.Reading reading = read(future);
        assertTrue(reading.ok());
        assertTrue(reading.notes.toString().contains("hologram"));
    }

    @Test
    public void aBoxOverTheEdgeIsWorthSaying() {
        final String over = "{\"name\": \"X\", \"elements\": ["
                + "{\"type\": \"text\", \"x\": 80, \"y\": 10, \"w\": 40, \"h\": 10}]}";
        assertFalse(read(over).notes.isEmpty());
    }

    @Test
    public void tidyingWritesItTheWayTheAppWould() {
        final String pasted = "```json\n" + PLAIN + "\n```";
        final String neat = DesignJson.tidy(context(), pasted);
        assertFalse(neat.contains("```"));
        assertTrue(neat.startsWith("{"));
        assertTrue(read(neat).ok());
    }

    @Test
    public void tidyingLeavesSomethingUnreadableAlone() {
        final String hopeless = "not a design at all";
        assertEquals(hopeless, DesignJson.tidy(context(), hopeless));
    }

    @Test
    public void theQuietReadingTakesTheSameThings() {
        assertEquals(1, DesignJson.readQuietly("```\n" + PLAIN + "\n```").size());
        assertTrue(DesignJson.readQuietly("{\"hello\": 1}").isEmpty());
        assertTrue(DesignJson.readQuietly(null).isEmpty());
    }
}
