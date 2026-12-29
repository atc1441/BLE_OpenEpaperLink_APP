package de.atc1441.oepllink.ui;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.OEPLPrefs;

/**
 * The panel the designer draws against when no display has been paired yet.
 * <p>
 * Everything in the designer is drawn for a particular panel: its size decides which of the
 * design's two arrangements is shown, its colours decide what the quantiser does to it, and
 * its settings decide whether there is a frame and a footer. With no display there was none of
 * that, so the editor opened on a blank white rectangle and the designs list had no pictures at
 * all - the one screen somebody is most likely to open before they have paired anything, and
 * the one that showed them nothing.
 * <p>
 * So there is a stand-in: a 2.9 inch three colour tag, the commonest thing these panels are.
 * It is not in the list of displays and never will be; it only exists so that a design can be
 * drawn and worked on before the first tag arrives. The moment a real display is paired, that
 * one is used instead.
 */
final class SamplePanel {

    /**
     * Not a Bluetooth address and not an access point one either, so it can never be mistaken
     * for a display somebody owns.
     */
    static final String ADDRESS = "sample:panel";

    private SamplePanel() {
    }

    static boolean is(@Nullable final OeplDisplay display) {
        return display != null && ADDRESS.equals(display.getAddress());
    }

    static OeplDisplay display(final Context context) {
        return new OeplDisplay(ADDRESS, context.getString(R.string.editor_sample_panel));
    }

    /**
     * Its settings, in a file of its own.
     * <p>
     * Deliberately not named the way a display's file is named: those are gathered up by the
     * backup, and a panel nobody owns has no business turning up in a backup of the displays
     * somebody does own.
     */
    static SharedPreferences prefs(final Context context) {
        final SharedPreferences prefs =
                context.getSharedPreferences("design_sample_panel", Context.MODE_PRIVATE);
        if (prefs.getInt(OEPLPrefs.PANEL_WIDTH, -1) <= 0) {
            prefs.edit()
                    .putInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, 0x01)
                    .putInt(OEPLPrefs.PANEL_WIDTH, 296)
                    .putInt(OEPLPrefs.PANEL_HEIGHT, 128)
                    .putInt(OEPLPrefs.PANEL_COLORS, 3)
                    .apply();
        }
        return prefs;
    }

    /** The settings of whichever panel this is: a real display's, or the stand-in's. */
    static SharedPreferences prefsOf(final Context context, final OeplDisplay display) {
        return is(display) ? prefs(context)
                : App.getDeviceSpecificSharedPrefs(display.getAddress());
    }
}
