package de.atc1441.oepllink.oepl.content;

import android.graphics.Canvas;
import android.graphics.RectF;

import androidx.annotation.Nullable;

/**
 * One thing a display can show. The card frame draws the title bar and the status strip; a
 * content only fills the area in between, which keeps every content type looking consistent
 * and makes adding a new one a matter of implementing this interface.
 */
public interface CardContent {

    /** What goes into the title bar, or null to leave it to the frame. */
    @Nullable
    String title();

    /**
     * Draws into the area the frame reserved. Implementations must scale everything off the
     * rectangle they are given: the same content runs on panels from 152x152 to 960x768.
     */
    void draw(Canvas canvas, CardStyle style, RectF area);

    /** False when there is nothing worth showing, so the frame can fall back to a hint. */
    default boolean hasData() {
        return true;
    }

    /**
     * True for a content that lays out the whole panel itself, title bar and status line
     * included. The OpenEPaperLink style cards do that, because their layouts assume every
     * pixel is theirs.
     */
    default boolean fullBleed() {
        return false;
    }
}
