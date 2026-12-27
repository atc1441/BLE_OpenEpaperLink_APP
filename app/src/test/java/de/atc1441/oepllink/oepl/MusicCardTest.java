package de.atc1441.oepllink.oepl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.MusicInfo;
import de.atc1441.oepllink.oepl.content.MusicContent;

/**
 * What the music card says, and in particular which of its two headings it uses.
 * <p>
 * On the panel this was only ever seen as "last played": the browser that held the session
 * paused itself every time another app came forward, so by the moment the card was drawn the
 * state was honestly paused. That is the card being right, not wrong - but it left the other
 * half untested, and the two headings are the whole point of the card. So they are pinned
 * here instead.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class MusicCardTest {

    private final Context context = ApplicationProvider.getApplicationContext();

    @After
    public void forget() {
        PhoneStateStore.setMusic(null, false);
    }

    private static MusicInfo track() {
        return new MusicInfo("Testband", "Probelauf", "Nachtmusik");
    }

    @Test
    public void whileItPlaysItSaysSo() {
        PhoneStateStore.setMusic(track(), true);
        final MusicContent content = new MusicContent(PhoneStateStore.music(),
                PhoneStateStore.musicPlaying(),
                context.getString(PhoneStateStore.musicPlaying()
                        ? R.string.oepl_card_music_playing
                        : R.string.oepl_card_music_last));
        assertEquals(context.getString(R.string.oepl_card_music_playing), content.title());
        assertTrue(content.hasData());
    }

    @Test
    public void onceItStopsItIsTheLastOne() {
        PhoneStateStore.setMusic(track(), false);
        final MusicContent content = new MusicContent(PhoneStateStore.music(),
                PhoneStateStore.musicPlaying(),
                context.getString(PhoneStateStore.musicPlaying()
                        ? R.string.oepl_card_music_playing
                        : R.string.oepl_card_music_last));
        assertEquals(context.getString(R.string.oepl_card_music_last), content.title());
        assertTrue("a track that stopped is still worth showing", content.hasData());
    }

    @Test
    public void thatTheyAreNotTheSameWords() {
        assertNotNull(context.getString(R.string.oepl_card_music_playing));
        assertFalse(context.getString(R.string.oepl_card_music_playing)
                .equals(context.getString(R.string.oepl_card_music_last)));
    }

    @Test
    public void nothingPlayingIsAnEmptyCard() {
        PhoneStateStore.setMusic(null, false);
        final MusicContent content = new MusicContent(PhoneStateStore.music(), false, "x");
        assertFalse("an empty card is what makes the panel say so", content.hasData());
    }

    @Test
    public void aSessionWithNoMetadataIsNotATrack() {
        PhoneStateStore.setMusic(new MusicInfo(null, null, null), true);
        final MusicContent content = new MusicContent(PhoneStateStore.music(), true, "x");
        assertFalse(content.hasData());
    }
}
