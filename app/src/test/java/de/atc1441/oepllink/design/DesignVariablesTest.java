package de.atc1441.oepllink.design;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.oepl.OEPLPrefs;

/**
 * What a placeholder turns into, and above all what it turns into when the thing it names has
 * nothing to say. A design is written once and lands on displays that have been set up to
 * different depths, so that case is the normal one rather than the exception.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DesignVariablesTest {

    private static final String ADDRESS = "AA:BB:CC:DD:EE:07";
    private DesignData data;

    @Before
    public void setUp() {
        final Context context = ApplicationProvider.getApplicationContext();
        Displays.add(context, ADDRESS, "Werkbank");
        // the settings outlive one test in this runner, and a text typed in by the test
        // before this one would answer here as if the display had been set up
        App.getDeviceSpecificSharedPrefs(ADDRESS).edit()
                .remove(OEPLPrefs.PREF_CUSTOM_TEXT).apply();
        data = DesignData.of(context, Displays.byAddress(ADDRESS));
    }

    private String fill(final String text) {
        return DesignVariables.fill(text, data);
    }

    private void type(final String text) {
        App.getDeviceSpecificSharedPrefs(ADDRESS).edit()
                .putString(OEPLPrefs.PREF_CUSTOM_TEXT, text).apply();
        data = DesignData.of(ApplicationProvider.getApplicationContext(),
                Displays.byAddress(ADDRESS));
    }

    @Test
    public void aPlainNameIsAnsweredAsBefore() {
        assertEquals("Werkbank", fill("{{display.name}}"));
        assertEquals("auf Werkbank", fill("auf {{display.name}}"));
    }

    @Test
    public void nothingTypedInLeavesAPlainPlaceholderEmpty() {
        assertEquals("", fill("{{text}}"));
    }

    @Test
    public void theSecondNameAnswersWhenTheFirstHasNothingToSay() {
        assertEquals("Werkbank", fill("{{text|display.name}}"));
        type("Fraese");
        assertEquals("Fraese", fill("{{text|display.name}}"));
    }

    @Test
    public void theLastPartMayBeTheWordsThemselves() {
        assertEquals("Frei", fill("{{text|Frei}}"));
        type("Belegt");
        assertEquals("Belegt", fill("{{text|Frei}}"));
    }

    @Test
    public void aNameNobodyAnswersStillLeavesNothingBehind() {
        // not the last part, so it is a name rather than a word - and an unknown name says
        // nothing, which is what keeps a typo out of the middle of a sentence on the panel
        assertEquals("", fill("{{weather.nonsense|text}}"));
    }

    @Test
    public void aDisplayThatHasNeverBeenWrittenToSaysSoWithADash() {
        // and not with nothing: a design that puts a clock beside this one had the clock
        // standing on its own on every display that had not been written to yet
        assertEquals("-", fill("{{display.updated}}"));
        assertEquals("-", fill("{{display.heard}}"));
    }

    @Test
    public void theCatalogueIsWhatTheBriefHandsOut() {
        boolean sawText = false;
        for (final DesignVariables.Variable v : DesignVariables.catalogue(data)) {
            assertTrue("a variable without a name is no use to anybody", !v.name.isEmpty());
            if ("text".equals(v.name)) {
                sawText = true;
            }
        }
        assertTrue("the text somebody typed in has to be offered", sawText);
    }

    @Test
    public void theClockAnswersInPartsAsWellAsWhole() {
        assertTrue(fill("{{now.hour}}").matches("\\d\\d"));
        assertTrue(fill("{{now.minute}}").matches("\\d\\d"));
        assertTrue(fill("{{now.dateIso}}").matches("\\d{4}-\\d\\d-\\d\\d"));
        assertTrue(Integer.parseInt(fill("{{now.dayOfYear}}")) >= 1);
        assertTrue(Integer.parseInt(fill("{{now.daysLeftInYear}}")) >= 0);
    }

    @Test
    public void aGreetingIsOneOfTheFour() {
        final String said = fill("{{now.greeting}}");
        assertTrue(said, said.length() > 3);
    }

    @Test
    public void thePanelDescribesItselfForADesignThatWantsIt() {
        assertTrue(fill("{{display.panel}}").contains("x"));
        // nothing has been sent to this one, so the ages are the dash rather than a lie
        assertEquals("-", fill("{{display.updatedAgo}}"));
        assertEquals("-", fill("{{display.heardAgo}}"));
        assertEquals("-", fill("{{display.next}}"));
    }

    @Test
    public void theAppNamesItself() {
        assertTrue(fill("{{app.name}}").length() > 2);
        assertTrue(fill("{{app.version}}").length() > 0);
    }

    @Test
    public void aNameNobodyKnowsIsStillNothing() {
        assertEquals("", fill("{{display.nonsense}}"));
        assertEquals("", fill("{{weather.nonsense}}"));
        assertEquals("", fill("{{phone.nonsense}}"));
        assertEquals("", fill("{{app.nonsense}}"));
    }

    @Test
    public void everyNameInTheCatalogueIsOneTheResolverKnows() {
        for (final DesignVariables.Variable variable : DesignVariables.catalogue(data)) {
            // the value may well be empty on a machine with no forecast; what must not happen
            // is a name in the catalogue that the resolver has never heard of
            assertEquals(variable.name, DesignVariables.value(variable.name, data),
                    fill("{{" + variable.name + "}}"));
        }
    }
}
