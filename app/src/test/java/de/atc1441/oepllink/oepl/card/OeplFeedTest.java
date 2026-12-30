package de.atc1441.oepllink.oepl.card;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/**
 * What a feed says about itself, and what a panel makes of it.
 * <p>
 * The heading over a column of headlines comes out of the feed rather than out of a settings
 * field, so that switching from one newspaper to another says so without anybody having to
 * remember a caption as well. What a feed calls itself, though, is often a sentence - and a
 * sentence across the top of a tag is a smear that pushes the clock off the other end.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class OeplFeedTest {

    @Test
    public void theHeadingIsTheMastheadAndNotTheSlogan() {
        assertEquals("tagesschau.de", OeplRssClient.masthead(
                "tagesschau.de - die erste Adresse f\u00fcr Nachrichten und Information"));
        assertEquals("DER SPIEGEL", OeplRssClient.masthead("DER SPIEGEL - Schlagzeilen"));
        assertEquals("heise online", OeplRssClient.masthead("heise online | News"));
        assertEquals("BBC News", OeplRssClient.masthead("BBC News"));
    }

    @Test
    public void aNameThatIsLongAllTheWayThroughIsCutRatherThanLetOut() {
        final String said = OeplRssClient.masthead(
                "Nachrichten aus aller Welt und von nebenan jede Stunde neu");
        assertTrue(said, said.length() <= 28);
        assertTrue(said, said.startsWith("Nachrichten aus aller Welt"));
    }

    @Test
    public void bothFamiliesOfFeedAreRead() {
        final String rss = "<rss version=\"2.0\"><channel><title>BBC News</title>"
                + "<item><title>One</title><description>About one</description></item>"
                + "<item><title>Two</title></item></channel></rss>";
        assertEquals("BBC News", OeplRssClient.parseChannelTitle(rss));
        final List<OeplRssClient.Item> items = OeplRssClient.parse(rss);
        assertEquals(2, items.size());
        assertEquals("One", items.get(0).title);
        assertEquals("About one", items.get(0).description);

        final String atom = "<feed xmlns=\"http://www.w3.org/2005/Atom\">"
                + "<title>heise online | News</title>"
                + "<entry><title>Drei</title><summary>Dazu</summary></entry></feed>";
        assertEquals("heise online", OeplRssClient.parseChannelTitle(atom));
        assertEquals("Drei", OeplRssClient.parse(atom).get(0).title);
    }

    /** An entry's own title is never mistaken for the feed's. */
    @Test
    public void theHeadingComesFromTheChannelAndNotFromTheFirstStory() {
        final String rss = "<rss version=\"2.0\"><channel><title>n-tv</title>"
                + "<item><title>Something happened</title></item></channel></rss>";
        assertEquals("n-tv", OeplRssClient.parseChannelTitle(rss));
    }
}
