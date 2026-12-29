package de.atc1441.oepllink.oepl;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.design.DesignCard;
import de.atc1441.oepllink.design.DesignData;
import de.atc1441.oepllink.design.DesignSpec;

/**
 * What the picker draws has to be what the panel prints.
 * <p>
 * The preview is the one screen whose whole purpose is showing a design before it is sent, and
 * it used to decide the third colour differently from the push: the push asks the tag what its
 * accent is whenever the setting is left on automatic, the preview took everything that was not
 * the word "yellow" for red. Every design on a yellow tag was therefore shown in a colour that
 * tag cannot print.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class OEPLCardPreviewTest {

    /** A tag whose third colour is yellow: the 3.5" BWY. */
    private static final int YELLOW_TAG = 0x60;
    private static final String ADDRESS = "AA:BB:CC:DD:EE:A0";

    private Context context;
    private OeplDisplay display;
    private SharedPreferences prefs;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        Displays.add(context, ADDRESS, "Panel");
        display = Displays.byAddress(ADDRESS);
        prefs = App.getDeviceSpecificSharedPrefs(ADDRESS);
        prefs.edit().putInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, YELLOW_TAG).apply();
    }

    /** A card that is nothing but a block of accent, so the colour is easy to count. */
    private Bitmap drawn() {
        final DesignSpec design = new DesignSpec();
        design.name = "Accent";
        design.fullBleed = true;
        final DesignSpec.Element block = new DesignSpec.Element();
        block.type = DesignSpec.Element.Type.BOX;
        block.color = "accent";
        block.fill = true;
        design.elements.add(block);
        final int[] panel = OEPLCardPreview.panelSize(prefs);
        return OEPLCardPreview.render(context, display, prefs,
                new DesignCard(design, new DesignData(context, display, prefs)),
                panel[0], panel[1], panel[2], null);
    }

    private static boolean holds(final Bitmap card, final int color) {
        final int[] pixels = new int[card.getWidth() * card.getHeight()];
        card.getPixels(pixels, 0, card.getWidth(), 0, 0, card.getWidth(), card.getHeight());
        int seen = 0;
        for (final int pixel : pixels) {
            if ((pixel | 0xff000000) == (color | 0xff000000)) {
                seen++;
            }
        }
        return seen > pixels.length / 10;
    }

    @Test
    public void aYellowTagIsPreviewedInYellow() {
        final Bitmap card = drawn();
        assertTrue("the panel prints yellow, so the preview has to show yellow",
                holds(card, OEPLImageCodec.YELLOW));
        assertTrue("and nothing the panel cannot print",
                !holds(card, OEPLImageCodec.RED));
    }

    @Test
    public void theSettingStillWins() {
        prefs.edit().putString(OEPLPrefs.PREF_ACCENT_COLOR, "red").apply();
        assertTrue("red was asked for by hand", holds(drawn(), OEPLImageCodec.RED));
        prefs.edit().putString(OEPLPrefs.PREF_ACCENT_COLOR, "yellow").apply();
        assertTrue("and yellow likewise", holds(drawn(), OEPLImageCodec.YELLOW));
    }
}
