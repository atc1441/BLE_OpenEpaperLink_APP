package de.atc1441.oepllink.ui;

import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.widget.ImageView;

import androidx.annotation.Nullable;

/**
 * Puts a rendered panel on screen at its own resolution: every pixel of the picture becomes a
 * square block of phone pixels, and nothing in between is invented.
 * <p>
 * A card is drawn at the panel's own size - 296 by 128, or 152 by 152 - and then quantised to
 * the two, three or four colours the panel has. Handing that to an ImageView draws it smoothed:
 * Android interpolates it up to the width of the view, which turns a hard black edge into a
 * grey ramp and a dithered area into an even tone. The result looks better than the display
 * ever will, which makes the preview useless for the one thing it is for - deciding whether a
 * design works on that panel. Shown unsmoothed, a line that will come out ragged looks ragged
 * here, and text that the panel is too coarse to carry is too coarse here as well.
 */
public final class PanelImage {

    private PanelImage() {
    }

    /** Shows a rendered panel in an image view, pixel for pixel. */
    public static void show(final ImageView view, @Nullable final Bitmap panel) {
        if (panel == null) {
            view.setImageDrawable(null);
            return;
        }
        final BitmapDrawable drawable = new BitmapDrawable(view.getResources(), panel);
        drawable.setFilterBitmap(false);
        drawable.setAntiAlias(false);
        drawable.setDither(false);
        view.setImageDrawable(drawable);
    }
}
