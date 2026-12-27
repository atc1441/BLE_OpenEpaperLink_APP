package de.atc1441.oepllink.oepl.card;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The time, large and centred, with the date under it. An e-paper tag that wakes every few
 * minutes cannot show seconds, so this is a clock in the sense a station board is one.
 */
public class OeplClockCard extends OeplCard {

    public OeplClockCard() {
        super(true);
    }

    @Override
    protected void paint(final OeplCanvas c) {
        final float w = c.width;
        final float h = c.height;
        final Date now = new Date();
        final String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now);
        final String date = new SimpleDateFormat("EEEE, d. MMMM", Locale.getDefault()).format(now);

        c.textFilling(time, w / 2f, h * 0.37f, w * 0.94f, h * 0.60f, c.ink);
        c.textFilling(date, w / 2f, h * 0.84f, w * 0.94f, h * 0.17f, c.accent);
    }
}
