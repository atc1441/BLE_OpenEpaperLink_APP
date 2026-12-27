package de.atc1441.oepllink.design;

import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import androidx.annotation.Nullable;

import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.core.CalendarEvent;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.OEPLImageSource;
import de.atc1441.oepllink.oepl.PhoneStateStore;
import de.atc1441.oepllink.oepl.card.OeplCanvas;
import de.atc1441.oepllink.oepl.card.OeplCard;
import de.atc1441.oepllink.oepl.card.OeplDays;
import de.atc1441.oepllink.oepl.card.OeplGlyphs;
import de.atc1441.oepllink.oepl.card.OeplIcons;
import de.atc1441.oepllink.oepl.card.OeplReading;
import de.atc1441.oepllink.oepl.card.OeplWeather;

/**
 * Draws a design that was written rather than programmed.
 * <p>
 * Every box is given in percent and turned into pixels here, once, against the panel actually
 * in front of it. Text is then set to the size its own box allows rather than to a size the
 * author typed, which is what makes one design work on a price tag and on a nine inch panel -
 * and what makes it safe to let somebody who has never seen the display write one.
 * <p>
 * Nothing here throws. An element of an unknown kind, a variable nobody knows, a picture that
 * is not there: each is skipped and the rest of the card is drawn. A panel showing most of a
 * design is worth more than a panel showing an error.
 */
public class DesignCard extends OeplCard {
    private static final Logger LOG = LoggerFactory.getLogger(DesignCard.class);

    private final DesignSpec design;
    private final DesignData data;

    public DesignCard(final DesignSpec design, final DesignData data) {
        super(design.fullBleed);
        this.design = design;
        this.data = data;
    }

    @Override
    public boolean hasData() {
        return !design.elements.isEmpty();
    }

    @Nullable
    @Override
    public String title() {
        return design.fullBleed ? null : design.name;
    }

    @Override
    protected void paint(final OeplCanvas c) {
        for (final DesignSpec.Element e : design.elements) {
            try {
                one(c, e);
            } catch (final Exception problem) {
                // one element of a design somebody wrote must not cost them the whole card
                LOG.warn("could not draw a {} element of {}", e.type, design.name, problem);
            }
        }
    }

    private void one(final OeplCanvas c, final DesignSpec.Element e) {
        final RectF box = boxOf(c, e);
        final int color = colorOf(c, e.color);
        switch (e.type) {
            case DesignSpec.Element.Type.TEXT:
                text(c, e, box, color);
                break;
            case DesignSpec.Element.Type.BOX:
                if (e.fill) {
                    c.fillRect(box.left, box.top, box.width(), box.height(), color);
                } else {
                    c.strokeRect(box.left, box.top, box.width(), box.height(), color,
                            thickness(c, e));
                }
                break;
            case DesignSpec.Element.Type.LINE:
                c.line(box.left, box.top, box.right, box.bottom, color, thickness(c, e));
                break;
            case DesignSpec.Element.Type.ICON:
                glyph(c, e, box, color);
                break;
            case DesignSpec.Element.Type.WEATHER_ICON:
                weatherIcon(c, box, color);
                break;
            case DesignSpec.Element.Type.IMAGE:
                picture(c, e, box);
                break;
            case DesignSpec.Element.Type.QR:
                qr(c, e, box, color);
                break;
            case DesignSpec.Element.Type.LIST:
                list(c, e, box, color);
                break;
            case DesignSpec.Element.Type.BARS:
                bars(c, box, color);
                break;
            default:
                // a kind from a later version of the format; the rest of the card still draws
                break;
        }
    }

    // ------------------------------------------------------------------ the kinds

    private void text(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                      final int color) {
        final String written = DesignVariables.fill(e.text, data);
        if (written.isEmpty()) {
            return;
        }
        final float wanted = e.size > 0f ? box.height() * e.size / 100f : box.height();
        final float size = Math.min(wanted, c.fillingSize(written, box.width(), box.height()));
        if (size <= 0f) {
            return;
        }
        final Paint paint = c.textPaint(size, color);
        paint.setFakeBoldText(e.bold);
        final Rect ink = new Rect();
        paint.getTextBounds(written, 0, written.length(), ink);

        float x = box.left - ink.left;
        if ("center".equals(e.align)) {
            x = box.centerX() - ink.width() / 2f - ink.left;
        } else if ("right".equals(e.align)) {
            x = box.right - ink.width() - ink.left;
        }
        float baseline = box.top - ink.top;
        if ("middle".equals(e.valign)) {
            baseline = box.centerY() + ink.height() / 2f - ink.bottom;
        } else if ("bottom".equals(e.valign)) {
            baseline = box.bottom - ink.bottom;
        }
        c.canvas.drawText(written, x, baseline, paint);
    }

    private void glyph(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                       final int color) {
        final OeplGlyphs.Glyph shape = glyphNamed(e.icon);
        if (shape == null) {
            return;
        }
        OeplGlyphs.draw(c, shape, box.centerX(), box.centerY(),
                Math.min(box.width(), box.height()), color);
    }

    @Nullable
    private static OeplGlyphs.Glyph glyphNamed(final String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            return OeplGlyphs.Glyph.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }

    private void weatherIcon(final OeplCanvas c, final RectF box, final int color) {
        final OeplWeather w = data.weather;
        if (w == null) {
            return;
        }
        drawIcon(c, OeplIcons.weather(w.current.wmoCode, !w.current.day), box, color);
    }

    /** A pictogram inside its box, on both axes; see {@link OeplCanvas#iconFitted}. */
    private void drawIcon(final OeplCanvas c, final String glyph, final RectF box,
                          final int color) {
        c.iconFitted(glyph, box.centerX(), box.centerY(), box.width(), box.height(), color);
    }

    private void picture(final OeplCanvas c, final DesignSpec.Element e, final RectF box) {
        final Bitmap picture = OEPLImageSource.load(data.context, data.prefs,
                de.atc1441.oepllink.oepl.CardContentFactory.IMAGE,
                data.display.getAddress(), (int) box.width(), (int) box.height());
        if (picture == null) {
            return;
        }
        final float scale = "cover".equals(e.fit)
                ? Math.max(box.width() / picture.getWidth(), box.height() / picture.getHeight())
                : Math.min(box.width() / picture.getWidth(), box.height() / picture.getHeight());
        final float w = picture.getWidth() * scale;
        final float h = picture.getHeight() * scale;
        final RectF where = new RectF(box.centerX() - w / 2f, box.centerY() - h / 2f,
                box.centerX() + w / 2f, box.centerY() + h / 2f);
        c.canvas.save();
        c.canvas.clipRect(box);
        c.canvas.drawBitmap(picture, null, where, new Paint(Paint.FILTER_BITMAP_FLAG));
        c.canvas.restore();
    }

    private void qr(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                    final int color) {
        final String content = DesignVariables.fill(e.text, data);
        if (content.isEmpty()) {
            return;
        }
        final boolean[][] bits = DesignQr.encode(content);
        if (bits == null) {
            return;
        }
        final int cells = bits.length;
        // whole pixels per cell, or the quantiser turns the edges of every module into grey
        final int scale = Math.max(1, (int) (Math.min(box.width(), box.height()) / cells));
        final float side = cells * scale;
        final float left = Math.round(box.centerX() - side / 2f);
        final float top = Math.round(box.centerY() - side / 2f);
        final Paint paint = new Paint();
        paint.setColor(color);
        for (int row = 0; row < cells; row++) {
            for (int col = 0; col < cells; col++) {
                if (bits[row][col]) {
                    c.canvas.drawRect(left + col * scale, top + row * scale,
                            left + (col + 1) * scale, top + (row + 1) * scale, paint);
                }
            }
        }
    }

    /**
     * A column of rows out of one of the lists the app keeps. The rows are sized to the box
     * rather than to a figure in the design, so the same list fills a tag and a wall panel.
     */
    private void list(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                      final int color) {
        final int rows = Math.max(1, Math.min(e.rows, 12));
        final float rowHeight = box.height() / rows;
        final float size = c.sizeForHeight(rowHeight * 0.74f, rowHeight * 0.9f,
                OeplCanvas.READABLE);
        if (size <= 0f) {
            return;
        }
        final float lead = c.measure("00:00 ", size);
        for (int i = 0; i < rows; i++) {
            final String[] row = rowOf(e.source, i);
            if (row == null) {
                break;
            }
            final float y = box.top + rowHeight * i + (rowHeight - c.lineHeight(size)) / 2f;
            if (row[0] != null && !row[0].isEmpty()) {
                c.textClipped(row[0], box.left, y, size, OeplCanvas.LEFT, c.accent, lead - 2f);
                c.textClipped(row[1], box.left + lead, y, size, OeplCanvas.LEFT, color,
                        box.width() - lead);
            } else {
                c.textClipped(row[1], box.left, y, size, OeplCanvas.LEFT, color, box.width());
            }
        }
    }

    /** One row of a list: a short lead-in and the line itself, or null when there are no more. */
    @Nullable
    private String[] rowOf(final String source, final int index) {
        if ("notifications".equals(source)) {
            final List<PhoneStateStore.Note> notes = data.notifications;
            if (index >= notes.size()) {
                return null;
            }
            final PhoneStateStore.Note n = notes.get(index);
            return new String[]{n.source == null ? "" : n.source,
                    n.title != null ? n.title : (n.body == null ? "" : n.body)};
        }
        if ("readings".equals(source)) {
            if (index >= data.readings.size()) {
                return null;
            }
            final OeplReading r = data.readings.get(index);
            return new String[]{"", r.label + "  " + r.value};
        }
        if ("forecast".equals(source)) {
            final OeplWeather w = data.weather;
            if (w == null) {
                return null;
            }
            final List<OeplWeather.Day> days = w.upcomingDays();
            if (index >= days.size()) {
                return null;
            }
            final OeplWeather.Day d = days.get(index);
            final String name = d.epochSeconds <= 0 ? ""
                    : w.format("EE").format(new Date(d.epochSeconds * 1000L));
            return new String[]{name, Math.round(d.minTemperature) + "° / "
                    + Math.round(d.maxTemperature) + "°"};
        }
        // the default is the one most designs want
        if (index >= data.events.size()) {
            return null;
        }
        final CalendarEvent event = data.events.get(index);
        final String when = event.isAllDay()
                ? (OeplDays.coversToday(event) ? "-" : shortDay(event))
                : (OeplDays.beginsToday(event)
                        ? new java.text.SimpleDateFormat("HH:mm", Locale.getDefault())
                                .format(new Date(event.getBegin()))
                        : shortDay(event));
        return new String[]{when, event.getTitle()};
    }

    private static String shortDay(final CalendarEvent event) {
        return new java.text.SimpleDateFormat("EE", Locale.getDefault())
                .format(OeplDays.dayOf(event));
    }

    /** The rain of the hours ahead, as the bars a forecast card draws. */
    private void bars(final OeplCanvas c, final RectF box, final int color) {
        final OeplWeather w = data.weather;
        if (w == null || w.hours.isEmpty()) {
            return;
        }
        final long now = System.currentTimeMillis() / 1000L;
        float most = 0.2f;
        int shown = 0;
        for (final OeplWeather.Hour h : w.hours) {
            if (h.epochSeconds >= now && shown < 24) {
                most = Math.max(most, Math.max(0f, h.precipitation));
                shown++;
            }
        }
        if (shown == 0) {
            return;
        }
        final float step = box.width() / shown;
        int at = 0;
        for (final OeplWeather.Hour h : w.hours) {
            if (h.epochSeconds < now || at >= shown) {
                continue;
            }
            final float value = Math.max(0f, h.precipitation);
            final float height = Math.max(value > 0f ? 1f : 0f, box.height() * value / most);
            if (height > 0f) {
                c.fillRect(box.left + at * step + step * 0.15f, box.bottom - height,
                        Math.max(1f, step * 0.7f), height, color);
            }
            at++;
        }
    }

    // ------------------------------------------------------------------ geometry

    private RectF boxOf(final OeplCanvas c, final DesignSpec.Element e) {
        final float x = c.width * clamp(e.x) / 100f;
        final float y = c.height * clamp(e.y) / 100f;
        final float w = c.width * clamp(e.w) / 100f;
        final float h = c.height * clamp(e.h) / 100f;
        return new RectF(x, y, Math.min(c.width, x + w), Math.min(c.height, y + h));
    }

    private static float clamp(final float percent) {
        return Math.max(-100f, Math.min(200f, percent));
    }

    private float thickness(final OeplCanvas c, final DesignSpec.Element e) {
        return Math.max(1f, Math.min(c.width, c.height) * Math.max(0.1f, e.stroke) / 100f);
    }

    private int colorOf(final OeplCanvas c, final String name) {
        if ("accent".equals(name)) {
            return c.accent;
        }
        if ("paper".equals(name)) {
            return c.paper;
        }
        return c.ink;
    }
}
