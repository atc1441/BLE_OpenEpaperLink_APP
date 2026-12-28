package de.atc1441.oepllink.design;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a box being dragged wants to land: level with the panel, or level with something else
 * that is already on it.
 * <p>
 * A finger places a box to about a thirtieth of the panel, and a layout where the bar starts at
 * 3 % and the heading under it at 4 % looks exactly like what it is - hand placed. The eye reads
 * a missed alignment long before it reads the text. So while a box is dragged its leading edge,
 * its middle and its trailing edge are each offered the edges and middles of everything else,
 * and the nearest within a percent and a half wins.
 * <p>
 * Pure arithmetic, on purpose: this is the part worth being sure about, and it can be tried out
 * without a screen.
 */
public final class DesignSnap {

    /** How near a guide has to be, in percent of the panel, before a box jumps onto it. */
    public static final float REACH = 1.5f;

    private DesignSnap() {
    }

    /** What a box moved to this position should be moved to instead; the guide, or nothing. */
    public static final class Landing {
        public final float at;
        /** The guide it landed on, or -1 when it landed nowhere in particular. */
        public final float guide;

        Landing(final float at, final float guide) {
            this.at = at;
            this.guide = guide;
        }
    }

    /**
     * The guides one axis offers: the panel's own edges and middle, and the edges and middle
     * of every element except the one in hand.
     *
     * @param horizontal true for the across axis, false for the down one
     */
    public static float[] guides(final List<DesignSpec.Element> elements, final int moving,
                                 final boolean horizontal) {
        final List<Float> out = new ArrayList<>();
        out.add(0f);
        out.add(50f);
        out.add(100f);
        for (int i = 0; i < elements.size(); i++) {
            if (i == moving) {
                continue;
            }
            final DesignSpec.Element e = elements.get(i);
            final float from = horizontal ? e.x : e.y;
            final float size = horizontal ? e.w : e.h;
            out.add(from);
            out.add(from + size / 2f);
            out.add(from + size);
        }
        final float[] array = new float[out.size()];
        for (int i = 0; i < array.length; i++) {
            array[i] = out.get(i);
        }
        return array;
    }

    /**
     * Moves a box of this size so that one of its three edges sits on the nearest guide.
     * <p>
     * All three are offered at once and the closest wins, so a box can be lined up by its left
     * edge with one thing and - on the next drag - by its middle with another.
     */
    public static Landing move(final float at, final float size, final float[] guides) {
        float best = at;
        float found = -1f;
        float gap = REACH;
        for (final float guide : guides) {
            if (Math.abs(at - guide) < gap) {
                gap = Math.abs(at - guide);
                best = guide;
                found = guide;
            }
            if (Math.abs(at + size - guide) < gap) {
                gap = Math.abs(at + size - guide);
                best = guide - size;
                found = guide;
            }
            if (Math.abs(at + size / 2f - guide) < gap) {
                gap = Math.abs(at + size / 2f - guide);
                best = guide - size / 2f;
                found = guide;
            }
        }
        return new Landing(best, found);
    }

    /**
     * The same for the far edge alone, which is the one a corner drag moves.
     *
     * @return the size that puts the far edge on a guide
     */
    public static Landing resize(final float at, final float size, final float[] guides) {
        float best = size;
        float found = -1f;
        float gap = REACH;
        for (final float guide : guides) {
            if (Math.abs(at + size - guide) < gap) {
                gap = Math.abs(at + size - guide);
                best = guide - at;
                found = guide;
            }
        }
        return new Landing(best, found);
    }
}
