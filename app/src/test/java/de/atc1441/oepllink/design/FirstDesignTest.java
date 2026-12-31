package de.atc1441.oepllink.design;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.HashSet;
import java.util.Set;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.oepl.OEPLPrefs;

/**
 * The design a new display starts out with.
 * <p>
 * Two things are worth holding on to. A display that was never set gets one of the designs,
 * which is the whole point; and a display that was set keeps what it was set to, which is the
 * part that would be a bug - a seeding that ran twice would quietly throw away a choice
 * somebody had made.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class FirstDesignTest {

    private Context context;

    @Before
    public void shelfIsStocked() {
        context = ApplicationProvider.getApplicationContext();
        DesignSamples.installAgain(context);
        assertTrue(DesignStore.all(context).size() > 10);
    }

    @Test
    public void aNewDisplayGetsOneOfTheDesigns() {
        final String address = "AA:BB:CC:DD:EE:21";
        final DesignSpec given = FirstDesign.give(context, address);
        assertNotNull(given);
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        assertEquals(DesignStore.contentIdOf(given),
                prefs.getString(OEPLPrefs.PREF_CONTENT, ""));
        // and it is a design that is really on the shelf, not a name of one
        assertNotNull(DesignStore.byId(context, given.id));
    }

    @Test
    public void aDisplayThatWasSetIsLeftAlone() {
        final String address = "AA:BB:CC:DD:EE:22";
        App.getDeviceSpecificSharedPrefs(address).edit()
                .putString(OEPLPrefs.PREF_CONTENT, "oepl_11").commit();
        assertNull(FirstDesign.give(context, address));
        assertEquals("oepl_11", App.getDeviceSpecificSharedPrefs(address)
                .getString(OEPLPrefs.PREF_CONTENT, ""));
    }

    @Test
    public void itIsNotTheSameDesignEveryTime() {
        final Set<String> seen = new HashSet<>();
        for (int i = 0; i < 20; i++) {
            final DesignSpec given = FirstDesign.give(context, "AA:BB:CC:DD:F0:" + i);
            assertNotNull(given);
            seen.add(given.id);
        }
        assertTrue("twenty displays should not all have drawn the same design",
                seen.size() > 1);
    }

    /**
     * Nothing a brand new phone has not granted. A first panel showing an empty appointment
     * list would be the app's first impression of itself.
     */
    @Test
    public void whatItPicksCanBeDrawnStraightAway() {
        // Nothing has been granted and no place has been picked on this phone, so the designs
        // that can draw themselves are the ones that read nothing of either. If a version ever
        // ships without a single one of those there is nothing here to prove.
        boolean any = false;
        for (final DesignSpec design : DesignStore.all(context)) {
            any |= DesignNeeds.of(design).isEmpty();
        }
        if (!any) {
            return;
        }
        for (int i = 0; i < 12; i++) {
            final String address = "AA:BB:CC:DD:F1:" + i;
            final DesignSpec given = FirstDesign.give(context, address);
            assertNotNull(given);
            assertTrue(given.name + " cannot draw itself yet",
                    DesignNeeds.missing(context, App.getDeviceSpecificSharedPrefs(address),
                            DesignNeeds.of(given)).isEmpty());
        }
    }
}
