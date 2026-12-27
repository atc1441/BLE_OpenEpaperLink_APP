package de.atc1441.oepllink.oepl;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.CalendarReader;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.content.CardContent;
import de.atc1441.oepllink.oepl.card.OeplCardFactory;

/**
 * Drawing the card a display is owed, in one place.
 * <p>
 * There are now two ways a picture gets to a panel - over Bluetooth from the phone itself, or
 * over the network through an OpenEPaperLink access point - and they must draw the same card.
 * Keeping the drawing in the Bluetooth session would mean the network path either reached into
 * it or grew a second copy, and a second copy is how two displays of the same model end up
 * showing the same content with different margins.
 */
public final class CardMaker {

    private CardMaker() {
    }

    /** Rotation to apply, taking the OpenEPaperLink catalogue as the default. */
    public static int rotation(final SharedPreferences prefs,
                               @Nullable final OEPLDisplayConfig panel) {
        final int configured = OEPLPrefs.rotation(prefs);
        if (configured >= 0) {
            return configured;
        }
        return panel != null ? panel.autoRotationDegrees() : 0;
    }

    /** Whether to draw accents in yellow, likewise defaulting to the catalogue. */
    public static boolean accentIsYellow(final SharedPreferences prefs,
                                         @Nullable final OEPLDisplayConfig panel) {
        final String mode = OEPLPrefs.accentMode(prefs);
        if ("yellow".equals(mode)) {
            return true;
        }
        if ("red".equals(mode)) {
            return false;
        }
        return panel != null && panel.autoAccentIsYellow();
    }

    /** The card for this display at this panel's geometry. */
    public static Bitmap render(final Context context, final OeplDisplay display,
                                final SharedPreferences prefs, final OEPLDisplayConfig panel) {
        return render(context, display, prefs, panel, rotation(prefs, panel));
    }

    /**
     * The same card, turned by an angle the caller decides.
     * <p>
     * The Bluetooth path draws into the panel's buffer and has to turn the picture itself. The
     * access point does that turn on its own side, out of the tag type, so the picture it is
     * given must not be turned twice - which is what this overload is for.
     */
    public static Bitmap render(final Context context, final OeplDisplay display,
                                final SharedPreferences prefs, final OEPLDisplayConfig panel,
                                final int rotationDegrees) {
        final CardRenderer.Options options = new CardRenderer.Options();
        options.frame = OEPLPrefs.frame(prefs);
        options.accent = panel.colorCount() <= 2
                ? OEPLImageCodec.BLACK
                : (accentIsYellow(prefs, panel) ? OEPLImageCodec.YELLOW : OEPLImageCodec.RED);
        options.fahrenheit = de.atc1441.oepllink.core.AppPrefs.fahrenheit();
        options.showFooter = OEPLPrefs.showFooter(prefs);
        options.batteryMillivolts = prefs.getInt(OEPLPrefs.LAST_BATTERY_MV, CardRenderer.NO_VALUE);
        options.panelTemperature =
                prefs.getInt(OEPLPrefs.LAST_PANEL_TEMPERATURE, CardRenderer.NO_VALUE);
        options.emptyHint = emptyHint(context, prefs);
        options.nameTag = OEPLPrefs.nameTag(display);

        final CardContent content = CardContentFactory.create(context, display, prefs);
        return new CardRenderer(options)
                .render(panel.bufferWidth, panel.bufferHeight, rotationDegrees, content);
    }

    /**
     * Flattens a card onto the panel's own colours.
     * <p>
     * The Bluetooth path has to do this anyway, to pack the planes. The network path does not -
     * the access point would quantise it - but it does it all the same, because the access
     * point decides its colours from a JPEG, and a JPEG of an already flat picture is one it
     * can only agree with, while a JPEG of a smooth one leaves it guessing at every edge.
     */
    public static void flatten(final Bitmap card, final SharedPreferences prefs,
                               final OEPLDisplayConfig panel) {
        final int[] pixels = OEPLImageCodec.pixelsOf(card);
        OEPLImageCodec.quantize(pixels,
                OEPLImageCodec.palette(panel.colorCount(), accentIsYellow(prefs, panel)));
        card.setPixels(pixels, 0, card.getWidth(), 0, 0, card.getWidth(), card.getHeight());
    }

    /** Tells the user which source is missing instead of just leaving the card blank. */
    public static String emptyHint(final Context context, final SharedPreferences prefs) {
        final String content = OEPLPrefs.contentType(prefs);
        if (OeplCardFactory.RSS.equals(content)) {
            return context.getString(R.string.oepl_weather_no_feed);
        }
        if (OeplCardFactory.QR.equals(content)) {
            return context.getString(R.string.oepl_weather_no_qr);
        }
        if (CardContentFactory.IMAGE.equals(content)
                || CardContentFactory.IMAGE_URL.equals(content)) {
            return context.getString(R.string.oepl_image_none);
        }
        if (OeplCardFactory.CALENDAR.equals(content)
                || OeplCardFactory.CALENDAR_WEEK.equals(content)
                || OeplCardFactory.BOARD.equals(content)) {
            return calendarHint(context, prefs);
        }
        if (OeplCardFactory.isQuartered(content)) {
            return context.getString(R.string.oepl_weather_no_quarters);
        }
        if (OeplCardFactory.needsReadings(content)) {
            return context.getString(R.string.oepl_weather_no_readings);
        }
        if (OeplCardFactory.needsWeather(content)) {
            return context.getString(R.string.oepl_weather_no_weather);
        }
        if (content.contains(CardContentFactory.NOTIFICATIONS)) {
            return context.getString(R.string.oepl_weather_no_notifications);
        }
        if (CardContentFactory.MUSIC.equals(content)) {
            return context.getString(R.string.oepl_weather_no_music);
        }
        if (content.contains(CardContentFactory.CALENDAR)) {
            return calendarHint(context, prefs);
        }
        if (CardContentFactory.TEXT.equals(content) || OeplCardFactory.POSTER.equals(content)) {
            return context.getString(R.string.oepl_weather_no_text);
        }
        return context.getString(R.string.oepl_weather_no_weather);
    }

    private static String calendarHint(final Context context, final SharedPreferences prefs) {
        return context.getString(prefs.getBoolean(CalendarReader.PREF_SYNC_CALENDAR, false)
                ? R.string.oepl_weather_no_calendar : R.string.oepl_weather_calendar_off);
    }
}
