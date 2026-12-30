package de.atc1441.oepllink.oepl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/**
 * The three services the Content screen draws on, read from answers they really gave.
 * <p>
 * Each of these is somebody else's JSON, fetched over the open internet by a phone that is
 * about to spend coin cell on a radio link. What matters is not that the happy path works but
 * that a symbol nobody knows, a poll for another parliament and a pollen forecast with holes in
 * it all come back as something a panel can draw rather than as an exception on the way to one.
 * The bodies below are trimmed copies of real answers.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class ContentSourcesTest {

    // ------------------------------------------------------------------ the watch list

    @Test
    public void aWatchListMayBeWrittenOnOneLineOrOnSeveral() {
        final List<MarketsClient.Spec> specs = MarketsClient.parseSymbols(
                "BTC-EUR|Bitcoin, ^GDAXI | DAX\nAAPL\n# a note\n\nGC=F|Gold");
        assertEquals(4, specs.size());
        assertEquals("BTC-EUR", specs.get(0).symbol);
        assertEquals("Bitcoin", specs.get(0).label);
        assertEquals("^GDAXI", specs.get(1).symbol);
        assertEquals("DAX", specs.get(1).label);
        assertEquals("AAPL", specs.get(2).symbol);
        assertNull("without a bar there is no name, and the symbol stands in",
                specs.get(2).label);
        assertEquals("GC=F", specs.get(3).symbol);
    }

    @Test
    public void somethingThatIsNotASymbolIsLeftOutRatherThanAsked() {
        final List<MarketsClient.Spec> specs = MarketsClient.parseSymbols(
                "Apple Inc,AAPL,  , MSFT");
        assertEquals(2, specs.size());
        assertEquals("AAPL", specs.get(0).symbol);
        assertEquals("MSFT", specs.get(1).symbol);
    }

    @Test
    public void noMoreThanTenOfThemAreEverAsked() {
        final StringBuilder many = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            many.append("SYM").append(i).append(',');
        }
        assertEquals(MarketsClient.MAX_SYMBOLS,
                MarketsClient.parseSymbols(many.toString()).size());
    }

    /** A trimmed answer of the price service for three symbols, one of them unknown. */
    private static final String PRICES = "{"
            + "\"BTC-EUR\":{\"symbol\":\"BTC-EUR\",\"fulldayPrice\":45963.09,"
            + "\"fulldayChange\":789.719,\"fulldayChangePercent\":1.748,"
            + "\"close\":[44100.5,44800.0,45200.25,45963.09],"
            + "\"chartPreviousClose\":45197.574},"
            + "\"^GDAXI\":{\"symbol\":\"^GDAXI\",\"fulldayPrice\":26575.48,"
            + "\"fulldayChange\":81.84,\"fulldayChangePercent\":0.309,"
            + "\"close\":[26400.1,26493.64,26575.48],\"chartPreviousClose\":26493.64}"
            + "}";

    @Test
    public void thePricesComeBackInTheOrderTheyWereAskedFor() throws Exception {
        final List<MarketsClient.Spec> specs =
                MarketsClient.parseSymbols("^GDAXI|DAX, BTC-EUR|Bitcoin, NOSUCH|Nothing");
        final List<MarketsClient.Quote> quotes = MarketsClient.parse(PRICES, specs);

        assertEquals("the one nobody knows is left out, the rest keep their order",
                2, quotes.size());
        assertEquals("DAX", quotes.get(0).label);
        assertEquals("Bitcoin", quotes.get(1).label);
        assertEquals(26575.48f, quotes.get(0).price, 0.01f);
        assertEquals(1.748f, quotes.get(1).changePercent, 0.001f);
        assertTrue("it is up, so it says so", quotes.get(1).rising());
        assertEquals("the series is kept for the chart under the figure",
                4, quotes.get(1).series.length);
    }

    @Test
    public void aCurrencyIsGuessedFromTheSymbolAndAnIndexHasNone() throws Exception {
        final List<MarketsClient.Quote> quotes = MarketsClient.parse(PRICES,
                MarketsClient.parseSymbols("BTC-EUR|Bitcoin, ^GDAXI|DAX"));
        assertEquals("\u20ac", quotes.get(0).currency());
        assertEquals("an index is points, not money", "", quotes.get(1).currency());
        assertTrue("the move always carries its sign",
                quotes.get(0).percent().startsWith("+"));
    }

    @Test
    public void anAnswerWithoutTheDaysMoveWorksItOutFromWhereTheRangeStarted() throws Exception {
        final String body = "{\"AAPL\":{\"symbol\":\"AAPL\",\"close\":[100.0,110.0],"
                + "\"chartPreviousClose\":100.0}}";
        final List<MarketsClient.Quote> quotes = MarketsClient.parse(body,
                MarketsClient.parseSymbols("AAPL"));
        assertEquals(1, quotes.size());
        assertEquals(110f, quotes.get(0).price, 0.01f);
        assertEquals(10f, quotes.get(0).changePercent, 0.01f);
    }

    // ------------------------------------------------------------------ the polls

    /** Three polls out of the archive, for two different parliaments. */
    private static final String POLLS = "{"
            + "\"Database\":{\"Publisher\":\"dawum.de\"},"
            + "\"Parliaments\":{\"0\":{\"Shortcut\":\"Bundestag\",\"Name\":\"Bundestag\"},"
            + "\"10\":{\"Shortcut\":\"NRW\",\"Name\":\"Landtag\"}},"
            + "\"Institutes\":{\"2\":{\"Name\":\"Forsa\"},\"5\":{\"Name\":\"INSA\"}},"
            + "\"Parties\":{\"1\":{\"Shortcut\":\"CDU/CSU\"},\"2\":{\"Shortcut\":\"SPD\"},"
            + "\"7\":{\"Shortcut\":\"AfD\"},\"0\":{\"Shortcut\":\"Sonstige\"}},"
            + "\"Surveys\":{"
            + "\"4421\":{\"Date\":\"2026-12-29\",\"Parliament_ID\":\"10\",\"Institute_ID\":\"2\","
            + "\"Surveyed_Persons\":\"1505\",\"Results\":{\"1\":28,\"7\":23,\"2\":15}},"
            + "\"4419\":{\"Date\":\"2026-12-22\",\"Parliament_ID\":\"0\",\"Institute_ID\":\"2\","
            + "\"Surveyed_Persons\":\"2502\",\"Results\":{\"7\":28,\"1\":20,\"2\":15,\"0\":8}},"
            + "\"4400\":{\"Date\":\"2026-11-30\",\"Parliament_ID\":\"0\",\"Institute_ID\":\"5\","
            + "\"Surveyed_Persons\":\"1000\",\"Results\":{\"7\":26,\"1\":22,\"2\":16}}"
            + "}}";

    @Test
    public void theNewestPollForOneParliamentIsTheOneThatIsShown() throws Exception {
        final PollsClient.Poll poll = PollsClient.newest(POLLS, "0");
        assertNotNull(poll);
        assertEquals("Bundestag", poll.parliament);
        assertEquals("the later of the two, not the first in the file", "2026-12-22", poll.date);
        assertEquals("Forsa", poll.institute);
        assertEquals(2502, poll.persons);
        assertEquals("dawum.de", poll.publisher);
    }

    @Test
    public void thePartiesComeOutStrongestFirst() throws Exception {
        final PollsClient.Poll poll = PollsClient.newest(POLLS, "0");
        assertNotNull(poll);
        assertEquals(4, poll.shares.size());
        assertEquals("AfD", poll.shares.get(0).party);
        assertEquals(28f, poll.shares.get(0).percent, 0.01f);
        assertEquals("CDU/CSU", poll.shares.get(1).party);
        assertEquals("SPD", poll.shares.get(2).party);
        assertEquals("Sonstige", poll.shares.get(3).party);
        assertTrue("a whole number stays whole", poll.shares.get(0).percent().startsWith("28"));
    }

    @Test
    public void aParliamentNobodyHasPolledSaysSoRatherThanShowingAnothersFigures()
            throws Exception {
        assertNull(PollsClient.newest(POLLS, "16"));
    }

    // ------------------------------------------------------------------ the pollen

    /** Two days of hours for three of the six, one of them with nothing to say. */
    private static final String AIR = "{"
            + "\"current\":{\"european_aqi\":20,\"pm10\":5.3,\"pm2_5\":3.4,\"uv_index\":0.05,"
            + "\"alder_pollen\":12.0,\"birch_pollen\":180.0,\"grass_pollen\":0.0,"
            + "\"mugwort_pollen\":null,\"ragweed_pollen\":null,\"olive_pollen\":null},"
            + "\"hourly\":{\"time\":[\"2026-04-01T00:00\",\"2026-04-01T12:00\","
            + "\"2026-04-02T00:00\",\"2026-04-02T12:00\"],"
            + "\"alder_pollen\":[4.0,14.0,3.0,22.0],"
            + "\"birch_pollen\":[90.0,210.0,120.0,340.0],"
            + "\"grass_pollen\":[0.0,0.0,0.0,0.0],"
            + "\"mugwort_pollen\":[null,null,null,null]}"
            + "}";

    @Test
    public void eachDayIsTakenAtItsWorstHour() throws Exception {
        final PollenClient.Pollen pollen = PollenClient.parse(new JSONObject(AIR), "Hamburg");
        assertEquals("Hamburg", pollen.place);
        assertEquals("the worse of the two hours", 14f, pollen.day("alder", 0), 0.01f);
        assertEquals(22f, pollen.day("alder", 1), 0.01f);
        assertEquals(210f, pollen.day("birch", 0), 0.01f);
        assertEquals(340f, pollen.day("birch", 1), 0.01f);
    }

    @Test
    public void aForecastWithNothingToSayIsNotTheSameAsNoPollen() throws Exception {
        final PollenClient.Pollen pollen = PollenClient.parse(new JSONObject(AIR), "Hamburg");
        assertEquals("a quiet day is zero", 0f, pollen.now("grass"), 0.01f);
        assertEquals("an answer of null is not known", PollenClient.UNKNOWN,
                pollen.now("mugwort"), 0.01f);
        assertEquals("and neither is a day of nulls", PollenClient.UNKNOWN,
                pollen.day("mugwort", 0), 0.01f);
        assertEquals("one the service was not even asked about", PollenClient.UNKNOWN,
                pollen.day("olive", 0), 0.01f);
    }

    @Test
    public void theBandsDifferByPlantBecauseThePlantsDo() {
        // fifty grains of mugwort is as bad as it gets and fifty of birch is a middling day
        assertEquals(4, PollenClient.band("mugwort", 50f));
        assertEquals(3, PollenClient.band("birch", 50f));
        assertEquals(2, PollenClient.band("birch", 12f));
        assertEquals(0, PollenClient.band("grass", 0f));
        assertEquals(1, PollenClient.band("grass", 3f));
        assertEquals("an unknown count has no band at all",
                0, PollenClient.band("olive", PollenClient.UNKNOWN));
        assertEquals("and neither has something that is not one of the six",
                0, PollenClient.band("oak", 400f));
    }

    @Test
    public void theAirItselfComesWithThePollen() throws Exception {
        final PollenClient.Pollen pollen = PollenClient.parse(new JSONObject(AIR), "Hamburg");
        assertEquals(20, pollen.aqi);
        assertEquals(5.3f, pollen.pm10, 0.01f);
        assertEquals(3.4f, pollen.pm25, 0.01f);
    }

    @Test
    public void nothingTickedMeansAllOfThemRatherThanNoneOfThem() {
        assertEquals(ContentSources.ALLERGENS.length, ContentSources.allergies().size());
        assertTrue(ContentSources.allergicTo("birch"));
    }
}
