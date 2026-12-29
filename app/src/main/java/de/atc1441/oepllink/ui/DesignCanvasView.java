package de.atc1441.oepllink.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.List;

import de.atc1441.oepllink.design.DesignSnap;
import de.atc1441.oepllink.design.DesignSpec;

/**
 * The design, drawn as the panel will draw it, with the elements movable by finger.
 * <p>
 * Typing a percentage into a form is a poor way to place anything, and on a panel where the
 * type is set to whatever its box allows it is worse than poor: the size follows the box, so
 * moving a box is the design work. Here the box is the thing that is touched.
 * <p>
 * While a finger is down only the outline moves - a card is redrawn from the weather, the
 * calendar and the clock, and doing that sixty times a second to follow a thumb would make the
 * drag stutter on the panels that matter most, the large ones. The real redraw happens when the
 * finger lifts, which is also the moment the result is worth looking at.
 */
public class DesignCanvasView extends View {

    /** Told when an element is picked up, moved or let go. */
    public interface Listener {
        void onSelected(int index);

        /** The element has new numbers; redraw it. */
        void onChanged(int index);
    }

    private static final float HANDLE_DP = 22f;

    @Nullable
    private Bitmap card;
    @Nullable
    private DesignSpec design;
    /** Which of the design's two arrangements is being shown and moved about. */
    private boolean tall;
    /** While something is being dragged: the line it has just landed on, or -1. */
    private float guideX = -1f;
    private float guideY = -1f;
    /**
     * The lines it was on one move ago, so landing on one can be felt.
     * <p>
     * A box that snaps to the edge of another gives a small knock under the finger, and that
     * knock is most of what makes the snapping worth having: without it the box simply stops
     * agreeing with the finger for a few pixels, which reads as the drag going wrong rather
     * than as the box lining up with something.
     */
    private float knockedX = -1f;
    private float knockedY = -1f;
    @Nullable
    private Listener listener;
    private int selected = -1;

    private final RectF panel = new RectF();
    // no smoothing: the picture under the boxes is the panel's own pixels, and the editor
    // is where it matters most that they are the panel's rather than a tidied up version
    private final Paint bitmapPaint = new Paint();
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** The line a dragged box has just landed on, drawn only while the finger is down. */
    private final Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int grabbed = -1;
    private boolean resizing;
    private float fromX;
    private float fromY;
    private float startX;
    private float startY;
    private float startW;
    private float startH;

    public DesignCanvasView(final Context context, @Nullable final AttributeSet attrs) {
        super(context, attrs);
        final float density = getResources().getDisplayMetrics().density;
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(density);
        outline.setColor(Color.argb(90, 0, 140, 255));
        outline.setPathEffect(new DashPathEffect(new float[]{4 * density, 3 * density}, 0));
        frame.setStyle(Paint.Style.STROKE);
        frame.setStrokeWidth(2 * density);
        frame.setColor(Color.argb(230, 0, 140, 255));
        handle.setColor(Color.argb(230, 0, 140, 255));
        guide.setStyle(Paint.Style.STROKE);
        guide.setStrokeWidth(density);
        guide.setColor(Color.argb(200, 255, 80, 0));
        setClickable(true);
    }

    public void show(final DesignSpec design, @Nullable final Bitmap card) {
        show(design, card, false);
    }

    /** The same, saying which of the design's two arrangements the boxes belong to. */
    public void show(final DesignSpec design, @Nullable final Bitmap card, final boolean tall) {
        this.design = design;
        this.tall = tall;
        this.card = card;
        requestLayout();
        invalidate();
    }

    public void setListener(@Nullable final Listener listener) {
        this.listener = listener;
    }

    public void select(final int index) {
        selected = index;
        invalidate();
    }

    public int selected() {
        return selected;
    }

    @Override
    protected void onMeasure(final int widthSpec, final int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = width / 2;
        if (card != null && card.getWidth() > 0) {
            height = Math.round(width * (float) card.getHeight() / card.getWidth());
            // A tall panel drawn to the full width of a phone is taller than the phone, and
            // everything below it - the side switch, the name, the elements - is pushed off
            // the screen. It gets the height a card of any shape gets, and the width that
            // leaves it the shape it is. The ceiling is a third of the screen rather than
            // more, because the panel no longer scrolls away: it sits above the list for as
            // long as the screen is open, and the list needs room of its own under it.
            // Lying down it may have most of the height instead, because there the list is
            // beside it rather than under it - see res/values-land.
            final android.util.TypedValue share = new android.util.TypedValue();
            getResources().getValue(de.atc1441.oepllink.R.dimen.editor_most_high, share, true);
            final int ceiling = Math.round(
                    getResources().getDisplayMetrics().heightPixels * share.getFloat());
            if (height > ceiling) {
                height = ceiling;
                width = Math.max(1, Math.round(
                        height * (float) card.getWidth() / card.getHeight()));
            }
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(final Canvas canvas) {
        super.onDraw(canvas);
        if (card == null) {
            return;
        }
        panel.set(0, 0, getWidth(), getHeight());
        canvas.drawBitmap(card, new Rect(0, 0, card.getWidth(), card.getHeight()), panel,
                bitmapPaint);
        if (design == null) {
            return;
        }
        if (guideX >= 0f) {
            final float at = getWidth() * guideX / 100f;
            canvas.drawLine(at, 0f, at, getHeight(), guide);
        }
        if (guideY >= 0f) {
            final float at = getHeight() * guideY / 100f;
            canvas.drawLine(0f, at, getWidth(), at, guide);
        }
        final List<DesignSpec.Element> elements = design.side(tall);
        for (int i = 0; i < elements.size(); i++) {
            final RectF box = boxOf(elements.get(i));
            if (i == selected) {
                canvas.drawRect(box, frame);
                final float size = HANDLE_DP * getResources().getDisplayMetrics().density / 2f;
                canvas.drawCircle(box.right, box.bottom, size / 2f, handle);
            } else {
                canvas.drawRect(box, outline);
            }
        }
    }

    private RectF boxOf(final DesignSpec.Element element) {
        return new RectF(getWidth() * element.x / 100f, getHeight() * element.y / 100f,
                getWidth() * (element.x + element.w) / 100f,
                getHeight() * (element.y + element.h) / 100f);
    }

    @Override
    public boolean onTouchEvent(final MotionEvent event) {
        if (design == null || design.side(tall).isEmpty() || getWidth() == 0) {
            return super.onTouchEvent(event);
        }
        final float x = event.getX();
        final float y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                final float reach = HANDLE_DP * getResources().getDisplayMetrics().density / 2f;
                resizing = false;
                if (selected >= 0 && selected < design.side(tall).size()) {
                    final RectF box = boxOf(design.side(tall).get(selected));
                    if (Math.hypot(x - box.right, y - box.bottom) <= reach) {
                        // the corner of the one already picked, which is how it is resized
                        grabbed = selected;
                        resizing = true;
                    }
                }
                if (!resizing) {
                    grabbed = topmostAt(x, y);
                    if (grabbed < 0) {
                        return false;
                    }
                    selected = grabbed;
                    // picked up: a light tap, so it is clear the box and not the page is
                    // now following the finger
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    if (listener != null) {
                        listener.onSelected(grabbed);
                    }
                }
                final DesignSpec.Element element = design.side(tall).get(grabbed);
                fromX = x;
                fromY = y;
                startX = element.x;
                startY = element.y;
                startW = element.w;
                startH = element.h;
                getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (grabbed < 0) {
                    return false;
                }
                final DesignSpec.Element element = design.side(tall).get(grabbed);
                final float dx = (x - fromX) * 100f / getWidth();
                final float dy = (y - fromY) * 100f / getHeight();
                final float[] across = DesignSnap.guides(design.side(tall), grabbed, true);
                final float[] down = DesignSnap.guides(design.side(tall), grabbed, false);
                if (resizing) {
                    // never smaller than a sliver: a box of nothing cannot be grabbed again
                    final DesignSnap.Landing w =
                            DesignSnap.resize(element.x, startW + dx, across);
                    final DesignSnap.Landing h =
                            DesignSnap.resize(element.y, startH + dy, down);
                    element.w = clamp(Math.round(w.at), 2f, 100f - element.x);
                    element.h = clamp(Math.round(h.at), 2f, 100f - element.y);
                    guideX = w.guide;
                    guideY = h.guide;
                } else {
                    final DesignSnap.Landing to =
                            DesignSnap.move(startX + dx, element.w, across);
                    final DesignSnap.Landing down2 =
                            DesignSnap.move(startY + dy, element.h, down);
                    element.x = clamp(Math.round(to.at), 0f, 100f - element.w);
                    element.y = clamp(Math.round(down2.at), 0f, 100f - element.h);
                    guideX = to.guide;
                    guideY = down2.guide;
                }
                knock();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (grabbed < 0) {
                    return false;
                }
                final int moved = grabbed;
                grabbed = -1;
                resizing = false;
                guideX = -1f;
                guideY = -1f;
                knockedX = -1f;
                knockedY = -1f;
                getParent().requestDisallowInterceptTouchEvent(false);
                if (listener != null) {
                    listener.onChanged(moved);
                }
                return true;
            }
            default:
                return super.onTouchEvent(event);
        }
    }

    /** A knock whenever the box lands on a line it was not on a moment ago. */
    private void knock() {
        if (guideX >= 0f && guideX != knockedX || guideY >= 0f && guideY != knockedY) {
            performHapticFeedback(android.os.Build.VERSION.SDK_INT >= 34
                    ? HapticFeedbackConstants.SEGMENT_TICK
                    : HapticFeedbackConstants.CLOCK_TICK);
        }
        knockedX = guideX;
        knockedY = guideY;
    }

    /**
     * Which element a finger landed on: the last one in the list, because that is the one on
     * top. Picking the first would make a box behind a heading impossible to reach past it.
     */
    private int topmostAt(final float x, final float y) {
        for (int i = design.side(tall).size() - 1; i >= 0; i--) {
            if (boxOf(design.side(tall).get(i)).contains(x, y)) {
                return i;
            }
        }
        return -1;
    }

    private static float clamp(final float value, final float least, final float most) {
        return Math.max(least, Math.min(most, value));
    }
}
