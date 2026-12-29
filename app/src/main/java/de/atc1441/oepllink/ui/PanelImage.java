package de.atc1441.oepllink.ui;

import android.util.TypedValue;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.R;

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

    /**
     * Gives the frame around a preview the shape of the panel inside it.
     * <p>
     * Everywhere a panel is shown, the picture is the panel: a box wider or taller than the
     * panel is, filled out with white, reads as part of the picture and says the wrong thing
     * about what the display will look like. So the frame is made exactly as large as the
     * panel allows - as wide as there is room for, or less when the panel is tall enough to
     * run into the ceiling, which is a share of the screen and smaller on a screen lying
     * down than on one standing up.
     * <p>
     * Measured after the fact rather than guessed: the room a frame has depends on the
     * paddings and margins of everything around it, and reading them off the parent is the
     * only way that stays right when a layout changes.
     */
    public static void shape(final View frame, final int panelWidth, final int panelHeight) {
        if (panelWidth <= 0 || panelHeight <= 0) {
            return;
        }
        frame.post(() -> {
            final ViewGroup parent = frame.getParent() instanceof ViewGroup
                    ? (ViewGroup) frame.getParent() : null;
            if (parent == null) {
                return;
            }
            final ViewGroup.LayoutParams raw = frame.getLayoutParams();
            int sides = parent.getPaddingLeft() + parent.getPaddingRight();
            if (raw instanceof ViewGroup.MarginLayoutParams) {
                final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) raw;
                sides += lp.leftMargin + lp.rightMargin;
            }
            final int room = parent.getWidth() - sides;
            if (room <= 0) {
                return;
            }
            final TypedValue share = new TypedValue();
            frame.getResources().getValue(R.dimen.preview_most_high, share, true);
            final float tallest = frame.getResources().getDisplayMetrics().heightPixels
                    * share.getFloat();
            final float scale = Math.min(room / (float) panelWidth, tallest / panelHeight);
            raw.width = Math.max(1, Math.round(panelWidth * scale));
            raw.height = Math.max(1, Math.round(panelHeight * scale));
            frame.setLayoutParams(raw);
        });
    }

    /** The same, taking the shape from the picture that is going into it. */
    public static void shape(final View frame, @Nullable final Bitmap panel) {
        if (panel != null) {
            shape(frame, panel.getWidth(), panel.getHeight());
        }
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
