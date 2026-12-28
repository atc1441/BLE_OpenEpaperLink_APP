package de.atc1441.oepllink.design;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a dragged box lands. Pure arithmetic, so it is checked here rather than by moving a
 * finger about on a phone and hoping.
 */
public class DesignSnapTest {

    private static DesignSpec.Element at(final float x, final float y, final float w,
                                         final float h) {
        final DesignSpec.Element e = new DesignSpec.Element();
        e.x = x;
        e.y = y;
        e.w = w;
        e.h = h;
        return e;
    }

    private static List<DesignSpec.Element> list(final DesignSpec.Element... elements) {
        final List<DesignSpec.Element> out = new ArrayList<>();
        for (final DesignSpec.Element e : elements) {
            out.add(e);
        }
        return out;
    }

    @Test
    public void thePanelItselfIsAlwaysOnOffer() {
        final float[] guides = DesignSnap.guides(list(), -1, true);
        assertEquals(3, guides.length);
        assertEquals(0f, guides[0], 0.01f);
        assertEquals(50f, guides[1], 0.01f);
        assertEquals(100f, guides[2], 0.01f);
    }

    @Test
    public void theBoxBeingMovedDoesNotOfferGuidesToItself() {
        final List<DesignSpec.Element> elements = list(at(10, 10, 20, 20), at(60, 10, 20, 20));
        final float[] guides = DesignSnap.guides(elements, 0, true);
        // the panel's three, plus the other element's left, middle and right
        assertEquals(6, guides.length);
        for (final float guide : guides) {
            assertTrue("the box in hand must not pull itself", Math.abs(guide - 10f) > 0.01f);
        }
    }

    @Test
    public void aLeadingEdgeJustShortOfAGuideLandsOnIt() {
        final float[] guides = {0f, 50f, 100f};
        assertEquals(50f, DesignSnap.move(49.2f, 20f, guides).at, 0.01f);
        assertEquals(50f, DesignSnap.move(49.2f, 20f, guides).guide, 0.01f);
    }

    @Test
    public void aTrailingEdgeLinesUpAsWell() {
        final float[] guides = {0f, 50f, 100f};
        // a box 20 wide dropped at 29.4 has its far edge at 49.4, so it goes to 30
        final DesignSnap.Landing landing = DesignSnap.move(29.4f, 20f, guides);
        assertEquals(30f, landing.at, 0.01f);
        assertEquals(50f, landing.guide, 0.01f);
    }

    @Test
    public void soDoesTheMiddle() {
        final float[] guides = {0f, 50f, 100f};
        // a box 30 wide whose middle is near the half way line is centred on it
        final DesignSnap.Landing landing = DesignSnap.move(34.3f, 30f, guides);
        assertEquals(35f, landing.at, 0.01f);
        assertEquals(50f, landing.guide, 0.01f);
    }

    @Test
    public void anythingFurtherOffIsLeftWhereItWasPut() {
        final float[] guides = {0f, 50f, 100f};
        final DesignSnap.Landing landing = DesignSnap.move(44f, 20f, guides);
        assertEquals("four percent away is a decision, not a miss", 44f, landing.at, 0.01f);
        assertEquals(-1f, landing.guide, 0.01f);
    }

    @Test
    public void twoBoxesEndUpSharingAnEdge() {
        final List<DesignSpec.Element> elements = list(at(10, 20, 30, 10), at(70, 70, 10, 10));
        final float[] guides = DesignSnap.guides(elements, 1, true);
        // dragged to just short of the first one's right hand edge, it lands exactly on it
        assertEquals(40f, DesignSnap.move(39.1f, 10f, guides).at, 0.01f);
        // and just short of its left edge, exactly on that
        assertEquals(10f, DesignSnap.move(10.6f, 10f, guides).at, 0.01f);
    }

    @Test
    public void aCornerDragOnlyEverMovesTheFarEdge() {
        final float[] guides = {0f, 50f, 100f};
        // a box starting at 20, dragged out to 29.3 wide, has its far edge at 49.3
        final DesignSnap.Landing landing = DesignSnap.resize(20f, 29.3f, guides);
        assertEquals(30f, landing.at, 0.01f);
        assertEquals(50f, landing.guide, 0.01f);
        // the near edge is not up for discussion here, however close to a guide it is
        assertEquals(12f, DesignSnap.resize(49.4f, 12f, guides).at, 0.01f);
    }

    @Test
    public void theNearestGuideWinsWhenSeveralAreInReach() {
        final float[] guides = {48f, 50f};
        assertEquals(50f, DesignSnap.move(49.4f, 10f, guides).at, 0.01f);
        assertEquals(48f, DesignSnap.move(48.4f, 10f, guides).at, 0.01f);
    }
}
