package de.atc1441.oepllink.oepl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.HashSet;
import java.util.Set;

import de.atc1441.oepllink.core.App;

/**
 * What the app keeps as "the picture this display is showing" has to be the picture the display
 * is showing.
 * <p>
 * Everything on a card is drawn with smoothed edges, and the panel has two, three or four
 * colours and no greys at all. The encoder quantises a copy of the pixels on its way to the
 * radio, so for a long while the bitmap the app kept for the list and for the display's own
 * page was the unquantised one: softer and cleaner than any of these panels can manage, which
 * is the one thing a preview must never be.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, manifest = Config.NONE)
public class CardFlattenTest {

    private static Bitmap smoothed() {
        final Bitmap card = Bitmap.createBitmap(60, 40, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(card);
        canvas.drawColor(0xffffffff);
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xff000000);
        // a circle, because no straight edge produces the grey this is about
        canvas.drawCircle(30f, 20f, 14f, paint);
        return card;
    }

    private static int greys(final Bitmap card) {
        final int[] pixels = OEPLImageCodec.pixelsOf(card);
        int greys = 0;
        for (final int pixel : pixels) {
            final int rgb = pixel & 0xffffff;
            if (rgb != 0xffffff && rgb != 0x000000 && rgb != 0xff0000 && rgb != 0xffff00) {
                greys++;
            }
        }
        return greys;
    }

    private static SharedPreferences prefs() {
        return App.getDeviceSpecificSharedPrefs("AA:BB:CC:DD:EE:11");
    }

    private static OEPLDisplayConfig panel(final int colors) {
        final OEPLDisplayConfig config = new OEPLDisplayConfig();
        config.bufferWidth = 60;
        config.bufferHeight = 40;
        config.colors = colors;
        return config;
    }

    @Test
    public void aDrawnCardCarriesGreyThePanelCannotShow() {
        assertTrue("an anti aliased edge is what this is about", greys(smoothed()) > 0);
    }

    @Test
    public void flatteningLeavesOnlyColoursThePanelHas() {
        final Bitmap card = smoothed();
        CardMaker.flatten(card, prefs(), panel(3));
        assertEquals("nothing between black and white may survive", 0, greys(card));

        final Set<Integer> used = new HashSet<>();
        for (final int pixel : OEPLImageCodec.pixelsOf(card)) {
            used.add(pixel & 0xffffff);
        }
        assertTrue("the panel is black on white here", used.contains(0xffffff));
        assertTrue(used.contains(0x000000));
        assertEquals("a three colour panel showing a black circle uses two of them",
                2, used.size());
    }

    @Test
    public void flatteningTwiceChangesNothingFurther() {
        // the preview is flattened after the encoder has already quantised its own copy, so
        // this has to be a thing that can be done again without cost
        final Bitmap once = smoothed();
        CardMaker.flatten(once, prefs(), panel(3));
        final int[] after = OEPLImageCodec.pixelsOf(once);
        CardMaker.flatten(once, prefs(), panel(3));
        final int[] again = OEPLImageCodec.pixelsOf(once);
        for (int i = 0; i < after.length; i++) {
            assertEquals(after[i], again[i]);
        }
    }
}
