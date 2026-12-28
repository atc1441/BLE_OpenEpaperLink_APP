package de.atc1441.oepllink.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Telling two displays apart when they arrive under the same name.
 * <p>
 * A tag names itself after the last three bytes of its address, so a household can perfectly
 * well end up with two of them called ATC_05E411 - which happened here, with the two differing
 * in a single byte further up the address. The list then has to say which is which.
 */
public class DisplayNamesTest {

    private static OeplDisplay display(final String address, final String name) {
        return new OeplDisplay(address, name);
    }

    private static List<String> shown(final List<OeplDisplay> displays) {
        final List<String> names = new ArrayList<>();
        for (final OeplDisplay display : displays) {
            names.add(display.getAliasOrName());
        }
        return names;
    }

    @Test
    public void aNameOfItsOwnIsLeftAlone() {
        final List<OeplDisplay> displays = Arrays.asList(
                display("FF:FC:49:05:E4:11", "ATC_05E411"),
                display("33:69:27:6E:86:C5", "ATC_6E86C5"));
        Displays.retag(displays);
        assertNull(displays.get(0).getTieBreaker());
        assertNull(displays.get(1).getTieBreaker());
        assertEquals(Arrays.asList("ATC_05E411", "ATC_6E86C5"), shown(displays));
    }

    @Test
    public void twoOfTheSameNameCarryTheByteThatDiffers() {
        final List<OeplDisplay> displays = Arrays.asList(
                display("FF:FC:49:05:E4:11", "ATC_05E411"),
                display("FF:FC:4F:05:E4:11", "ATC_05E411"));
        Displays.retag(displays);
        // One byte apart, so one byte is the whole of it - not the fifteen characters they
        // have in common as well.
        assertEquals("49", displays.get(0).getTieBreaker());
        assertEquals("4F", displays.get(1).getTieBreaker());
        assertEquals(Arrays.asList("ATC_05E411 (49)", "ATC_05E411 (4F)"), shown(displays));
    }

    @Test
    public void severalDifferingBytesAllGoIn() {
        final List<OeplDisplay> displays = Arrays.asList(
                display("FF:AC:49:05:E4:11", "ATC_05E411"),
                display("FE:FC:4F:05:E4:11", "ATC_05E411"));
        Displays.retag(displays);
        assertEquals(Arrays.asList("ATC_05E411 (FF:AC:49)", "ATC_05E411 (FE:FC:4F)"),
                shown(displays));
    }

    @Test
    public void threeOfOneNameStayTellableApart() {
        final List<OeplDisplay> displays = Arrays.asList(
                display("FF:FC:49:05:E4:11", "ATC_05E411"),
                display("FF:FC:4F:05:E4:11", "ATC_05E411"),
                display("A1:FC:49:05:E4:11", "ATC_05E411"));
        Displays.retag(displays);
        final Set<String> distinct = new HashSet<>(shown(displays));
        assertEquals(3, distinct.size());
        // The first two differ only in the third byte, the third only in the first, so both
        // positions are needed and both are there.
        assertEquals("FF:49", displays.get(0).getTieBreaker());
        assertEquals("FF:4F", displays.get(1).getTieBreaker());
        assertEquals("A1:49", displays.get(2).getTieBreaker());
    }

    @Test
    public void anAliasOfItsOwnEndsTheClash() {
        final OeplDisplay kitchen = display("FF:FC:49:05:E4:11", "ATC_05E411");
        kitchen.setAlias("Kueche");
        final List<OeplDisplay> displays = Arrays.asList(
                kitchen, display("FF:FC:4F:05:E4:11", "ATC_05E411"));
        Displays.retag(displays);
        assertEquals(Arrays.asList("Kueche", "ATC_05E411"), shown(displays));
    }

    @Test
    public void twoOfTheSameAliasAreTakenApartTheSameWay() {
        final OeplDisplay one = display("FF:FC:49:05:E4:11", "ATC_05E411");
        final OeplDisplay two = display("FF:FC:4F:05:E4:11", "ATC_05E411");
        one.setAlias("Flur");
        two.setAlias("Flur");
        final List<OeplDisplay> displays = Arrays.asList(one, two);
        Displays.retag(displays);
        assertEquals(Arrays.asList("Flur (49)", "Flur (4F)"), shown(displays));
    }

    @Test
    public void aClashThatGoesAwayTakesTheBracketWithIt() {
        final OeplDisplay one = display("FF:FC:49:05:E4:11", "ATC_05E411");
        final OeplDisplay two = display("FF:FC:4F:05:E4:11", "ATC_05E411");
        Displays.retag(Arrays.asList(one, two));
        assertEquals("ATC_05E411 (49)", one.getAliasOrName());
        // The second one is removed from the list, and the first is simply ATC_05E411 again.
        Displays.retag(Arrays.asList(one));
        assertNull(one.getTieBreaker());
        assertEquals("ATC_05E411", one.getAliasOrName());
    }

    @Test
    public void aRenameStartsFromTheNameWithoutTheBracket() {
        final OeplDisplay one = display("FF:FC:49:05:E4:11", "ATC_05E411");
        Displays.retag(Arrays.asList(one, display("FF:FC:4F:05:E4:11", "ATC_05E411")));
        assertEquals("ATC_05E411 (49)", one.getAliasOrName());
        // What the rename field is filled with. Were it the shown name, saving it unchanged
        // would turn the app's own bracket into part of the display's alias.
        assertEquals("ATC_05E411", one.getPlainName());
    }

    @Test
    public void aDisplayBehindAnAccessPointHasNoColonsAndIsStillTakenApart() {
        final List<OeplDisplay> displays = Arrays.asList(
                display("D6606404D7757B21", "Panel"),
                display("D6606404D7165721", "Panel"));
        Displays.retag(displays);
        final Set<String> distinct = new HashSet<>(shown(displays));
        assertEquals(2, distinct.size());
        assertEquals("75:7B", displays.get(0).getTieBreaker());
        assertEquals("16:57", displays.get(1).getTieBreaker());
    }
}
