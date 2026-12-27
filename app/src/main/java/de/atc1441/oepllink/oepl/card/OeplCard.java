package de.atc1441.oepllink.oepl.card;

import android.graphics.Canvas;
import android.graphics.RectF;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.oepl.content.CardContent;
import de.atc1441.oepllink.oepl.content.CardStyle;

/**
 * Base for the cards that are laid out the way an OpenEPaperLink access point lays them out:
 * no title bar, no status strip, the whole panel is the card.
 * <p>
 * Every layout is written as a fraction of the panel rather than in pixels. The proportions
 * are those of the OpenEPaperLink reference layout for a 296x128 tag, which is the shape most
 * of its tag types inherit, so the same card holds together on a 152x152 price tag and on a
 * 960x768 panel.
 */
public abstract class OeplCard implements CardContent {

    /** Whether temperatures are shown in fahrenheit, filled in from the card style. */
    protected boolean fahrenheit;
    /** Whether wind is shown as a Beaufort number rather than metres per second. */
    protected final boolean beaufort;

    protected OeplCard(final boolean beaufort) {
        this.beaufort = beaufort;
    }

    @Nullable
    @Override
    public String title() {
        return null;
    }

    @Override
    public boolean fullBleed() {
        return true;
    }

    @Override
    public final void draw(final Canvas canvas, final CardStyle style, final RectF area) {
        fahrenheit = style.fahrenheit;
        final OeplCanvas c = new OeplCanvas(canvas, area.width(), area.height(),
                style.ink, style.paper, style.accent);
        canvas.save();
        canvas.translate(area.left, area.top);
        try {
            paint(c);
        } finally {
            canvas.restore();
        }
    }

    /** Draws the card into a surface whose origin is the top left of the panel. */
    protected abstract void paint(OeplCanvas c);

    /** A temperature as it goes onto the panel, without the degree sign. */
    protected String temp(final float celsius) {
        final double value = fahrenheit ? celsius * 9.0 / 5.0 + 32.0 : celsius;
        return String.valueOf(Math.round(value));
    }

    /**
     * A temperature with one decimal, the way the current reading is shown. The decimal point
     * is a point in every locale: this is a figure drawn onto a panel, not a string in a user
     * interface, and a comma would also sit lower than the digits around it.
     */
    protected String tempFine(final float celsius) {
        final double value = fahrenheit ? celsius * 9.0 / 5.0 + 32.0 : celsius;
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    /** The wind as the configured unit, with the Beaufort scale as the default. */
    protected String wind(final float metresPerSecond) {
        return beaufort
                ? String.valueOf(OeplIcons.beaufort(metresPerSecond))
                : String.valueOf(Math.round(metresPerSecond));
    }

    /** True once the wind is strong enough to deserve the accent colour. */
    protected boolean windy(final float metresPerSecond) {
        return OeplIcons.beaufort(metresPerSecond) > 4;
    }

    /**
     * What a forecast column is called: the word for today where it fits, the weekday
     * otherwise - and the caller draws it in the accent colour, so that the day one is
     * standing in is never in doubt.
     *
     * @param room how wide the label may be, or 0 when it does not matter
     */
    protected String dayLabel(final OeplCanvas c, final OeplWeather weather,
                              final OeplWeather.Day day,
                              final java.text.SimpleDateFormat weekday, final float size,
                              final float room) {
        final String name = weekday.format(new java.util.Date(day.epochSeconds * 1000L));
        if (weather == null || !weather.isToday(day)) {
            return name;
        }
        final String today = todayWord();
        return room <= 0f || c.measure(today, size) <= room ? today : name;
    }

    /** "Today", in the user's language where the resources can be reached. */
    protected String todayWord() {
        try {
            final android.content.Context context =
                    de.atc1441.oepllink.core.App.getContext();
            if (context != null) {
                return context.getString(
                        de.atc1441.oepllink.R.string.oepl_card_today);
            }
        } catch (final Throwable ignored) {
            // a unit test without resources, where the English word will do
        }
        return "Today";
    }

    protected int inkOrAccent(final OeplCanvas c, final boolean accent) {
        return accent ? c.accent : c.ink;
    }
}
