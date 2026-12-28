package de.atc1441.oepllink.oepl.card;

import android.graphics.Paint;

/**
 * A test pattern for the panel itself rather than for anything it is meant to say.
 * <p>
 * Hanging a display is a hardware job: the glass sits in a frame that hides an unknown amount
 * of the edge, the driver may be fed the buffer the wrong way round, a fine line may be thinner
 * than the panel can hold, and a three colour panel's second colour may not be the one the
 * catalogue claims. Every one of those shows up here at a glance and nowhere else - the rest of
 * the cards are made to look right, which is exactly what hides a panel's faults.
 * <p>
 * Nothing on it is written in words. A test pattern that says "top left" in German is no use to
 * somebody reading it in English, and a panel that is upside down is more obvious from an arrow
 * than from a sentence. The only text is the panel's size in pixels, which is a number.
 */
public class OeplTestCard extends OeplCard {

    public OeplTestCard() {
        super(true);
    }

    @Override
    public boolean hasData() {
        return true;
    }

    @Override
    protected void paint(final OeplCanvas c) {
        final float w = c.width;
        final float h = c.height;
        final float small = Math.min(w, h);
        final float pad = Math.max(3f, small * 0.05f);

        // Two columns with a gap down the middle, rather than figures worked out from the
        // width alone. A panel stood on end is half as wide as the one this was drawn against
        // first, and the line gauge ran straight through the colour swatches there.
        final float leftFrom = pad;
        final float leftTo = w * 0.44f;
        final float rightFrom = w * 0.56f;
        final float rightTo = w - pad;

        // The outermost ring of pixels. What is left of it on the glass is what the frame does
        // not cover, which is the figure every layout here is quietly betting on.
        c.strokeRect(0.5f, 0.5f, w - 1f, h - 1f, c.ink, 1f);

        corner(c, small);
        centre(c, w, h, small);
        gauge(c, leftFrom, leftTo, h, small);
        swatches(c, rightFrom, rightTo, h, small);
        dither(c, rightFrom, rightTo, h, small);
        size(c, w, h, small);
    }

    /**
     * The top left corner, marked so that it can be told from the other three: a filled wedge
     * and, inside it, an arrow pointing up. A panel fed its buffer sideways or upside down
     * puts this somewhere else, and that is the whole of the rotation check.
     */
    private void corner(final OeplCanvas c, final float small) {
        final float side = Math.max(8f, small * 0.17f);
        final android.graphics.Path wedge = new android.graphics.Path();
        wedge.moveTo(1f, 1f);
        wedge.lineTo(1f + side, 1f);
        wedge.lineTo(1f, 1f + side);
        wedge.close();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(c.accent);
        c.canvas.drawPath(wedge, paint);

        // an arrow in the paper colour on top of the wedge, pointing at the corner
        final float from = 1f + side * 0.62f;
        final float to = 1f + side * 0.16f;
        final float stroke = Math.max(1f, small * 0.012f);
        c.line(from, from, to, to, c.paper, stroke);
        c.line(to, to, to, to + side * 0.22f, c.paper, stroke);
        c.line(to, to, to + side * 0.22f, to, c.paper, stroke);
    }

    /**
     * A cross on the exact middle of the buffer, in the gap between the two columns. A picture
     * packed to the wrong row length, or sent a row short, puts the panel's middle somewhere
     * other than this - and the shift is easier to see against a cross than against anything
     * that is supposed to look nice.
     */
    private void centre(final OeplCanvas c, final float w, final float h, final float small) {
        final float arm = Math.max(3f, Math.min(small * 0.07f, w * 0.055f));
        final float x = Math.round(w / 2f);
        final float y = Math.round(h / 2f);
        c.canvas.drawRect(x - arm, y, x + arm, y + 1f, inkPaint(c));
        c.canvas.drawRect(x, y - arm, x + 1f, y + arm, inkPaint(c));
        c.strokeRect(x - arm / 2f, y - arm / 2f, arm, arm, c.ink, 1f);
    }

    /**
     * Lines of one, two, three and four pixels, across and down. Whichever of them survives on
     * the glass is the thinnest stroke worth drawing on this panel; the ones that do not are
     * why hairlines disappear.
     */
    private void gauge(final OeplCanvas c, final float from, final float to, final float h,
                       final float small) {
        final float left = Math.round(from);
        final float length = Math.max(6f, Math.round(to - from));
        final float step = Math.max(3f, small * 0.07f);
        final float top = Math.round(h * 0.24f);
        for (int i = 0; i < 4; i++) {
            final float y = Math.round(top + i * step);
            c.canvas.drawRect(left, y, left + length, y + i + 1, inkPaint(c));
        }
        final float columnTop = Math.round(h * 0.56f);
        final float columnLength = Math.round(h * 0.26f);
        for (int i = 0; i < 4; i++) {
            final float x = Math.round(left + i * step);
            c.canvas.drawRect(x, columnTop, x + i + 1, columnTop + columnLength, inkPaint(c));
        }
    }

    /**
     * The panel's colours side by side, each as a filled block with a ring of the ink colour
     * around it: paper, ink, accent. On a two colour panel the third block is black, which is
     * how a tag sold as three colour but wired as two gives itself away.
     */
    private void swatches(final OeplCanvas c, final float from, final float to, final float h,
                          final float small) {
        final float gap = Math.max(2f, small * 0.03f);
        final float side = Math.max(5f, Math.min((to - from - gap * 2f) / 3f, h * 0.16f));
        final float top = Math.round(h * 0.24f);
        final int[] colours = {c.paper, c.ink, c.accent};
        for (int i = 0; i < colours.length; i++) {
            final float x = Math.round(to - side - i * (side + gap));
            c.fillRect(x, top, side, side, colours[i]);
            c.strokeRect(x + 0.5f, top + 0.5f, side - 1f, side - 1f, c.ink, 1f);
        }
    }

    /**
     * A block of alternating single pixels. On a panel this is the finest pattern there is: it
     * should read as an even tone from a step away and as a chequerboard from close up. A panel
     * that cannot hold it shows bands, and one that is still carrying its last picture shows
     * that too, because ghosting is never even.
     */
    private void dither(final OeplCanvas c, final float from, final float to, final float h,
                        final float small) {
        final float side = Math.round(Math.max(6f, Math.min(to - from, h * 0.22f)));
        final float left = Math.round(to - side);
        final float top = Math.round(h * 0.56f);
        final Paint paint = inkPaint(c);
        for (int y = 0; y < side; y++) {
            for (int x = (int) (y % 2); x < side; x += 2) {
                c.canvas.drawRect(left + x, top + y, left + x + 1, top + y + 1, paint);
            }
        }
        c.strokeRect(left - 1.5f, top - 1.5f, side + 3f, side + 3f, c.ink, 1f);
    }

    /** The buffer this card was handed, in pixels, which is the figure to check against. */
    private void size(final OeplCanvas c, final float w, final float h, final float small) {
        final String text = (int) w + "x" + (int) h;
        final float size = c.fillingSize(text, w * 0.5f, Math.max(6f, small * 0.12f));
        if (size <= 0f) {
            return;
        }
        c.text(text, w / 2f, h - c.lineHeight(size) - Math.max(2f, small * 0.03f), size,
                OeplCanvas.CENTER, c.ink);
    }

    private static Paint inkPaint(final OeplCanvas c) {
        final Paint paint = new Paint();
        paint.setColor(c.ink);
        return paint;
    }
}
