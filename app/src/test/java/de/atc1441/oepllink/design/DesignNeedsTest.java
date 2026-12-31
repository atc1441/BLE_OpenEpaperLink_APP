package de.atc1441.oepllink.design;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.design.DesignNeeds.Need;
import de.atc1441.oepllink.oepl.CardContentFactory;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.card.OeplCardFactory;

/**
 * What a design is read to want, which is what the notice after choosing one is built on.
 * <p>
 * The thing worth guarding here is the reading itself: an element says what it draws through
 * its kind, its source or a variable in its text, and all three have to be looked at, in both
 * arrangements. A reading that misses one of them is a notice that stays quiet over a panel
 * with a hole in it, which is worse than no notice at all - and a reading that is too eager is
 * a dialog in front of somebody who asked for a clock.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DesignNeedsTest {

    private static final String FOLDER = "designs";

    private static DesignSpec.Element element(final String type) {
        final DesignSpec.Element e = new DesignSpec.Element();
        e.type = type;
        return e;
    }

    private static DesignSpec wide(final DesignSpec.Element... elements) {
        final DesignSpec design = new DesignSpec();
        for (final DesignSpec.Element e : elements) {
            design.elements.add(e);
        }
        return design;
    }

    // ------------------------------------------------------------------ the kinds

    @Test
    public void theWeatherIconWantsAPlace() {
        assertEquals(EnumSet.of(Need.PLACE),
                DesignNeeds.of(wide(element(DesignSpec.Element.Type.WEATHER_ICON))));
    }

    @Test
    public void theRainBarsAreTheForecastToo() {
        assertEquals(EnumSet.of(Need.PLACE),
                DesignNeeds.of(wide(element(DesignSpec.Element.Type.BARS))));
    }

    @Test
    public void theAllergyCalendarWantsAPlace() {
        assertEquals(EnumSet.of(Need.PLACE),
                DesignNeeds.of(wide(element(DesignSpec.Element.Type.POLLEN))));
    }

    @Test
    public void aPictureFrameWantsAPicture() {
        assertEquals(EnumSet.of(Need.PICTURE),
                DesignNeeds.of(wide(element(DesignSpec.Element.Type.IMAGE))));
    }

    @Test
    public void aClockWantsNothing() {
        assertTrue(DesignNeeds.of(wide(element(DesignSpec.Element.Type.CLOCK))).isEmpty());
    }

    // ------------------------------------------------------------------ the sources

    @Test
    public void aListWithNoSourceIsTheAppointments() {
        assertEquals(EnumSet.of(Need.CALENDAR),
                DesignNeeds.of(wide(element(DesignSpec.Element.Type.LIST))));
    }

    @Test
    public void aListOfNotificationsWantsTheAccess() {
        final DesignSpec.Element e = element(DesignSpec.Element.Type.LIST);
        e.source = "notifications";
        assertEquals(EnumSet.of(Need.NOTIFICATIONS), DesignNeeds.of(wide(e)));
    }

    @Test
    public void aListOfHeadlinesWantsNothingOfThePhone() {
        final DesignSpec.Element e = element(DesignSpec.Element.Type.LIST);
        e.source = "news";
        assertTrue(DesignNeeds.of(wide(e)).isEmpty());
    }

    @Test
    public void aListOfValuesGathersTheWeatherAndTheAgenda() {
        final DesignSpec.Element e = element(DesignSpec.Element.Type.LIST);
        e.source = "readings";
        assertEquals(EnumSet.of(Need.PLACE, Need.CALENDAR), DesignNeeds.of(wide(e)));
    }

    @Test
    public void aChartWithNothingNamedDrawsTheHoursAhead() {
        assertEquals(EnumSet.of(Need.PLACE),
                DesignNeeds.of(wide(element(DesignSpec.Element.Type.CHART))));
    }

    @Test
    public void aChartOfAPriceWantsNoPlace() {
        final DesignSpec.Element e = element(DesignSpec.Element.Type.CHART);
        e.source = "market.1";
        assertTrue(DesignNeeds.of(wide(e)).isEmpty());
    }

    @Test
    public void aChartOfPollenStillWantsThePlace() {
        final DesignSpec.Element e = element(DesignSpec.Element.Type.CHART);
        e.source = "pollen.birch";
        assertEquals(EnumSet.of(Need.PLACE), DesignNeeds.of(wide(e)));
    }

    // ------------------------------------------------------------------ the variables

    @Test
    public void theVariablesInTheTextCount() {
        final DesignSpec.Element e = element(DesignSpec.Element.Type.TEXT);
        e.text = "{{weather.temp}} and {{event.1.title}}";
        assertEquals(EnumSet.of(Need.PLACE, Need.CALENDAR), DesignNeeds.of(wide(e)));
    }

    @Test
    public void aNoteIsANotification() {
        final DesignSpec.Element e = element(DesignSpec.Element.Type.TEXT);
        e.text = "{{note.1.title}}";
        assertEquals(EnumSet.of(Need.NOTIFICATIONS), DesignNeeds.of(wide(e)));
    }

    @Test
    public void whatIsPlayingNeedsTheAccessButTheBatteryDoesNot() {
        final DesignSpec.Element playing = element(DesignSpec.Element.Type.TEXT);
        playing.text = "{{phone.track}}";
        assertEquals(EnumSet.of(Need.NOTIFICATIONS), DesignNeeds.of(wide(playing)));

        final DesignSpec.Element battery = element(DesignSpec.Element.Type.TEXT);
        battery.text = "{{phone.battery}} {{display.name}} {{now.time}}";
        assertTrue(DesignNeeds.of(wide(battery)).isEmpty());
    }

    @Test
    public void aFallbackCountsAsWell() {
        // {{a|b}} is a fallback, and the app has no way to know which half will answer
        final DesignSpec.Element e = element(DesignSpec.Element.Type.TEXT);
        e.text = "{{weather.place|display.name}}";
        assertEquals(EnumSet.of(Need.PLACE), DesignNeeds.of(wide(e)));
    }

    @Test
    public void halfWrittenBracesDoNotHangTheReading() {
        final DesignSpec.Element e = element(DesignSpec.Element.Type.TEXT);
        e.text = "{{weather.temp}} {{event.";
        assertEquals(EnumSet.of(Need.PLACE), DesignNeeds.of(wide(e)));
    }

    @Test
    public void theTallArrangementIsReadToo() {
        final DesignSpec design = new DesignSpec();
        design.elements.add(element(DesignSpec.Element.Type.CLOCK));
        design.portrait.add(element(DesignSpec.Element.Type.WEATHER_ICON));
        assertEquals(EnumSet.of(Need.PLACE), DesignNeeds.of(design));
    }

    // ------------------------------------------------------------------ the app's own cards

    @Test
    public void theAppsOwnCardsAnswerThroughTheirOptions() {
        assertEquals(EnumSet.of(Need.PLACE), DesignNeeds.ofCard(OeplCardFactory.WEATHER));
        assertEquals(EnumSet.of(Need.CALENDAR), DesignNeeds.ofCard(OeplCardFactory.CALENDAR));
        assertTrue(DesignNeeds.ofCard(OeplCardFactory.CLOCK).isEmpty());
        assertTrue(DesignNeeds.ofCard(CardContentFactory.IMAGE).contains(Need.PICTURE));
        assertEquals(EnumSet.of(Need.NOTIFICATIONS),
                DesignNeeds.ofCard(CardContentFactory.NOTIFICATIONS));
    }

    @Test
    public void aDesignIdIsNotACard() {
        assertTrue(DesignNeeds.ofCard("design_sample_weather").isEmpty());
    }

    // ------------------------------------------------------------------ what is missing

    @Test
    public void aPlaceThatIsSetIsNotMissing() {
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs("AA:BB:CC:DD:EE:11");
        final Context context = ApplicationProvider.getApplicationContext();
        final EnumSet<Need> wants = EnumSet.of(Need.PLACE);
        assertEquals(1, DesignNeeds.missing(context, prefs, wants).size());

        prefs.edit().putString(OEPLPrefs.PREF_WEATHER_LOCATION, "53.55,9.99").commit();
        assertTrue(DesignNeeds.missing(context, prefs, wants).isEmpty());
    }

    @Test
    public void theCalendarIsMissingUntilItIsGranted() {
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs("AA:BB:CC:DD:EE:12");
        final List<Need> missing = DesignNeeds.missing(
                ApplicationProvider.getApplicationContext(), prefs,
                EnumSet.of(Need.CALENDAR, Need.NOTIFICATIONS));
        // neither is granted to a freshly started app, and the order is the order of the fix
        assertEquals(2, missing.size());
        assertEquals(Need.CALENDAR, missing.get(0));
        assertEquals(Need.NOTIFICATIONS, missing.get(1));
    }

    @Test
    public void nothingWantedIsNothingMissing() {
        assertTrue(DesignNeeds.missing(ApplicationProvider.getApplicationContext(),
                App.getDeviceSpecificSharedPrefs("AA:BB:CC:DD:EE:13"),
                EnumSet.noneOf(Need.class)).isEmpty());
    }

    // ------------------------------------------------------------------ the shipped designs

    /**
     * The samples are read the same way, and the ones whose subject is plain are checked
     * against it - a weather design that stopped asking for a place would mean the notice had
     * quietly stopped working for the designs most people start from.
     */
    @Test
    public void theShippedDesignsAreReadAsWhatTheyAre() throws Exception {
        assertTrue(DesignNeeds.of(sample("sample_weather")).contains(Need.PLACE));
        assertTrue(DesignNeeds.of(sample("sample_forecast")).contains(Need.PLACE));
        assertTrue(DesignNeeds.of(sample("sample_pollen")).contains(Need.PLACE));
        assertTrue(DesignNeeds.of(sample("sample_agenda")).contains(Need.CALENDAR));
        assertTrue(DesignNeeds.of(sample("sample_photo")).contains(Need.PICTURE));
        // a headline design reads a feed, which is not something the person has to grant
        assertFalse(DesignNeeds.of(sample("sample_headlines")).contains(Need.CALENDAR));
        // and the label on a shelf asks for nothing at all
        assertTrue(DesignNeeds.of(sample("sample_label")).isEmpty());
    }

    private static DesignSpec sample(final String id) throws Exception {
        try (InputStream in = ApplicationProvider.<Context>getApplicationContext()
                .getAssets().open(FOLDER + "/" + id + ".json")) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] chunk = new byte[4096];
            int read;
            while ((read = in.read(chunk)) > 0) {
                out.write(chunk, 0, read);
            }
            final DesignSpec design = DesignSpec.fromJson(
                    out.toString(StandardCharsets.UTF_8.name()));
            assertNotNull(design);
            return design;
        }
    }
}
