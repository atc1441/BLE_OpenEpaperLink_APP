package de.atc1441.oepllink.oepl;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.content.CardContent;

/**
 * Draws a design the way it would reach a particular display - same panel size, same colours,
 * same frame, same quantiser, and with that display's own data - but the right way up instead of
 * in the panel's buffer orientation.
 * <p>
 * This is what the design picker shows. Keeping it out of the activity is what lets the previews
 * be tested without a screen, and it is the same code path the real push goes through, so what
 * the picker shows is what the panel gets.
 */
public final class OEPLCardPreview {

    /** Used when the display has not said what it is yet: a common 2.9" tag. */
    public static final int FALLBACK_WIDTH = 296;
    public static final int FALLBACK_HEIGHT = 128;

    private OEPLCardPreview() {
    }

    /** The panel as it is read, which is a quarter turn away from the buffer on most tags. */
    public static int[] panelSize(final SharedPreferences prefs) {
        final OEPLTagTypes.TagType type = tagType(prefs);
        if (type == null) {
            return new int[]{FALLBACK_WIDTH, FALLBACK_HEIGHT, 3};
        }
        return new int[]{type.width, type.height, type.colorCount};
    }

    @Nullable
    private static OEPLTagTypes.TagType tagType(final SharedPreferences prefs) {
        final int hardware = prefs.getInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, -1);
        return hardware >= 0 ? OEPLTagTypes.byHardwareType(hardware) : null;
    }

    /**
     * Which accent this panel actually prints with.
     * <p>
     * The push works this out through {@link CardMaker}, which asks the tag what its third
     * colour is whenever the setting is left on automatic. The preview used to treat anything
     * that was not the word "yellow" as red, so every design on a yellow tag was shown in a
     * colour the panel cannot print - on the one screen whose whole purpose is showing what
     * the panel will get.
     */
    static boolean accentIsYellow(final SharedPreferences prefs) {
        final String mode = OEPLPrefs.accentMode(prefs);
        if ("yellow".equals(mode)) {
            return true;
        }
        if ("red".equals(mode)) {
            return false;
        }
        final OEPLTagTypes.TagType type = tagType(prefs);
        return type != null && type.accentIsYellow();
    }

    public static Bitmap render(final Context context, final OeplDisplay device,
                                final SharedPreferences prefs, final String id,
                                final int width, final int height, final int colors,
                                final String emptyHint) {
        return render(context, device, prefs,
                CardContentFactory.create(context, device, prefs, id),
                width, height, colors, emptyHint);
    }

    /**
     * The same, for content that has been built already.
     * <p>
     * The design editor needs this: what it is showing is the design being edited, which is not
     * saved anywhere yet and therefore has no id to look it up by.
     */
    public static Bitmap render(final Context context, final OeplDisplay device,
                                final SharedPreferences prefs, final CardContent content,
                                final int width, final int height, final int colors,
                                final String emptyHint) {
        final CardRenderer.Options options = new CardRenderer.Options();
        options.frame = OEPLPrefs.frame(prefs);
        options.accent = colors <= 2 ? OEPLImageCodec.BLACK
                : (accentIsYellow(prefs) ? OEPLImageCodec.YELLOW : OEPLImageCodec.RED);
        options.showFooter = OEPLPrefs.showFooter(prefs);
        options.batteryMillivolts = prefs.getInt(OEPLPrefs.LAST_BATTERY_MV, CardRenderer.NO_VALUE);
        options.panelTemperature = prefs.getInt(OEPLPrefs.LAST_PANEL_TEMPERATURE,
                CardRenderer.NO_VALUE);
        if (emptyHint != null) {
            options.emptyHint = emptyHint;
        }
        // the preview is what the panel gets, name tag included, so that the mode can be seen
        // to be on without walking up to a display
        options.nameTag = OEPLPrefs.nameTag(device);

        final Bitmap card = new CardRenderer(options).render(width, height, 0, content);

        // through the quantiser as well, so a preview shows the three or four colours the panel
        // really has rather than the greys a phone screen would happily draw
        final int[] pixels = OEPLImageCodec.pixelsOf(card);
        OEPLImageCodec.quantize(pixels,
                OEPLImageCodec.palette(colors, accentIsYellow(prefs)));
        card.setPixels(pixels, 0, width, 0, 0, width, height);
        return card;
    }
}
