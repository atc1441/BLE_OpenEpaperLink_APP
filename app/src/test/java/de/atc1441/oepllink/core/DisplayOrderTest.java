package de.atc1441.oepllink.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The sorting of the display list, checked without a phone: the comparator is handed a list and
 * an order and has to give back the right sequence.
 * <p>
 * Only the orders that do not read a stored reading are checked here - name, the manual order
 * and the pinning - because the others ask the preferences for a figure per display, which is
 * the one thing a plain unit test has nothing to answer with.
 */
// Robolectric, only because the round trip below uses org.json: the stub on a plain unit test
// classpath answers every call with a default, so a flag would look lost when it is not.
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class DisplayOrderTest {

    private static OeplDisplay display(final String name, final boolean favourite) {
        final OeplDisplay display = new OeplDisplay(name.toUpperCase() + ":00", name);
        display.setFavourite(favourite);
        return display;
    }

    private static List<String> names(final List<OeplDisplay> displays) {
        final List<String> names = new ArrayList<>();
        for (final OeplDisplay display : displays) {
            names.add(display.getAliasOrName());
        }
        return names;
    }

    @Test
    public void theManualOrderIsLeftAlone() {
        final List<OeplDisplay> given = Arrays.asList(
                display("Werkstatt", false), display("Flur", false), display("Kueche", false));
        assertEquals(Arrays.asList("Werkstatt", "Flur", "Kueche"),
                names(DisplayOrder.sorted(given, DisplayOrder.MANUAL, false)));
    }

    @Test
    public void byNameRunsLikeAPhoneBook() {
        final List<OeplDisplay> given = Arrays.asList(
                display("Werkstatt", false), display("Flur", false), display("Kueche", false));
        assertEquals(Arrays.asList("Flur", "Kueche", "Werkstatt"),
                names(DisplayOrder.sorted(given, DisplayOrder.NAME, false)));
    }

    @Test
    public void anUmlautSortsBesideItsPlainLetter() {
        final List<OeplDisplay> given = Arrays.asList(
                display("Ofen", false), display("Nische", false), display("\u00d6fen", false));
        // "Ofen" and "Oefen" belong together, not at opposite ends of the list
        final List<String> sorted = names(DisplayOrder.sorted(given, DisplayOrder.NAME, false));
        assertEquals("Nische", sorted.get(0));
        assertTrue(sorted.get(1).endsWith("fen") && sorted.get(2).endsWith("fen"));
    }

    @Test
    public void pinnedOnesComeFirstAndKeepTheirOwnOrder() {
        final List<OeplDisplay> given = Arrays.asList(
                display("Werkstatt", false), display("Flur", true),
                display("Kueche", false), display("Balkon", true));
        assertEquals(Arrays.asList("Balkon", "Flur", "Kueche", "Werkstatt"),
                names(DisplayOrder.sorted(given, DisplayOrder.NAME, true)));
    }

    @Test
    public void pinningCanBeSwitchedOff() {
        final List<OeplDisplay> given = Arrays.asList(
                display("Werkstatt", false), display("Flur", true));
        assertEquals(Arrays.asList("Flur", "Werkstatt"),
                names(DisplayOrder.sorted(given, DisplayOrder.NAME, false)));
    }

    @Test
    public void pinningSurvivesBeingWrittenDownAndReadBack() throws Exception {
        final OeplDisplay display = display("Flur", true);
        final JSONObject json = new JSONObject(display.toJson().toString());
        assertTrue(OeplDisplay.fromJson(json).isFavourite());
        assertEquals(false, OeplDisplay.fromJson(
                new JSONObject(display("Flur", false).toJson().toString())).isFavourite());
    }

    @Test
    public void theListHandedInIsNeverTouched() {
        final List<OeplDisplay> given = new ArrayList<>(Arrays.asList(
                display("Werkstatt", false), display("Flur", false)));
        DisplayOrder.sorted(given, DisplayOrder.NAME, true);
        assertEquals(Arrays.asList("Werkstatt", "Flur"), names(given));
    }
}
