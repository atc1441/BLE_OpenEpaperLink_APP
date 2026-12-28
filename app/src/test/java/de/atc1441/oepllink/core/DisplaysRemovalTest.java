package de.atc1441.oepllink.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Taking several displays off the list in one go, which is what the ticks on the list screen
 * end in.
 * <p>
 * Removing them one at a time was a menu, an entry and a dialog for each. Ticking a handful and
 * answering once is the same work done once - so what has to hold is that every ticked display
 * goes, that nothing else does, and that the order of what is left is the order it had.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DisplaysRemovalTest {

    private static final String[] ADDRESSES = {
            "AA:BB:CC:00:00:01", "AA:BB:CC:00:00:02", "AA:BB:CC:00:00:03",
            "AA:BB:CC:00:00:04", "AA:BB:CC:00:00:05"};

    @Before
    public void fillTheList() {
        App.getPrefs().edit().clear().apply();
        Displays.load(App.getContext());
        for (int i = 0; i < ADDRESSES.length; i++) {
            Displays.add(App.getContext(), ADDRESSES[i], "Panel " + (i + 1));
        }
        assertEquals(ADDRESSES.length, Displays.count());
    }

    private static List<String> namesLeft() {
        final List<String> names = new ArrayList<>();
        for (final OeplDisplay display : Displays.all()) {
            names.add(display.getAliasOrName());
        }
        return names;
    }

    @Test
    public void everyTickedDisplayGoesAndNothingElseDoes() {
        for (final String address : Arrays.asList(ADDRESSES[1], ADDRESSES[3])) {
            Displays.remove(App.getContext(), address);
        }
        assertEquals(3, Displays.count());
        assertNull(Displays.byAddress(ADDRESSES[1]));
        assertNull(Displays.byAddress(ADDRESSES[3]));
        assertNotNull(Displays.byAddress(ADDRESSES[0]));
        assertNotNull(Displays.byAddress(ADDRESSES[2]));
        assertNotNull(Displays.byAddress(ADDRESSES[4]));
    }

    @Test
    public void whatIsLeftKeepsTheOrderItHad() {
        Displays.remove(App.getContext(), ADDRESSES[0]);
        Displays.remove(App.getContext(), ADDRESSES[2]);
        assertEquals(Arrays.asList("Panel 2", "Panel 4", "Panel 5"), namesLeft());
    }

    @Test
    public void tickingEveryOneOfThemEmptiesTheList() {
        for (final String address : ADDRESSES) {
            Displays.remove(App.getContext(), address);
        }
        assertEquals(0, Displays.count());
        assertEquals(0, namesLeft().size());
    }

    @Test
    public void aRemovedDisplayTakesItsOwnSettingsWithIt() {
        App.getDeviceSpecificSharedPrefs(ADDRESSES[2]).edit()
                .putString("something", "kept here").apply();
        assertEquals("kept here", App.getDeviceSpecificSharedPrefs(ADDRESSES[2])
                .getString("something", ""));
        Displays.remove(App.getContext(), ADDRESSES[2]);
        assertEquals("", App.getDeviceSpecificSharedPrefs(ADDRESSES[2])
                .getString("something", ""));
    }

    @Test
    public void whatWasRemovedStaysRemovedAfterTheListIsReadBack() {
        Displays.remove(App.getContext(), ADDRESSES[1]);
        Displays.remove(App.getContext(), ADDRESSES[4]);
        // The list lives in one string in the app's settings, and the screen that ticked them
        // can be gone a moment later; this is the state the next start reads.
        Displays.load(App.getContext());
        assertEquals(Arrays.asList("Panel 1", "Panel 3", "Panel 4"), namesLeft());
    }

    @Test
    public void anAddressThatIsNotOnTheListIsNoCauseForAlarm() {
        // The ticks are held as addresses while the list underneath is rebuilt on every
        // change, so one of them can name a display that has gone in the meantime.
        Displays.remove(App.getContext(), "AA:BB:CC:00:00:09");
        assertEquals(ADDRESSES.length, Displays.count());
    }
}
