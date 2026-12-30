package de.atc1441.oepllink.design;

import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.core.CalendarEvent;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.ContentSources;
import de.atc1441.oepllink.oepl.MarketsClient;
import de.atc1441.oepllink.oepl.OEPLImageSource;
import de.atc1441.oepllink.oepl.PhoneStateStore;
import de.atc1441.oepllink.oepl.PollenClient;
import de.atc1441.oepllink.oepl.PollsClient;
import de.atc1441.oepllink.oepl.card.OeplRssClient;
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
        return !design.elements.isEmpty() || !design.portrait.isEmpty();
    }

    @Nullable
    @Override
    public String title() {
        return design.fullBleed ? null : design.name;
    }

    @Override
    protected void paint(final OeplCanvas c) {
        // the arrangement this shape of panel gets, which is the whole point of having two
        for (final DesignSpec.Element e : design.forPanel(c.width, c.height)) {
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
            case DesignSpec.Element.Type.CIRCLE:
                circle(c, e, box, color);
                break;
            case DesignSpec.Element.Type.PROGRESS:
                progress(c, e, box, color);
                break;
            case DesignSpec.Element.Type.CHART:
                chart(c, e, box, color);
                break;
            case DesignSpec.Element.Type.CLOCK:
                clock(c, e, box, color);
                break;
            case DesignSpec.Element.Type.MOON:
                moon(c, box, color);
                break;
            case DesignSpec.Element.Type.POLLEN:
                pollenCalendar(c, e, box, color);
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
        if (e.wrap) {
            wrapped(c, e, box, color, written);
            return;
        }
        // What "size" asks for is how much of the box's height the glyphs may take, so the
        // room is given to the fitter rather than used as a ceiling on the text size. The two
        // are not the same number: a face sets its capitals well under its em, so a box forty
        // pixels tall holds a figure that is forty pixels tall at a text size near sixty.
        // Capping the text size at the height of the box instead - which is what this did -
        // left every heading and every large figure at about two thirds of the room it had
        // been given, and a panel of two thirds sized figures is the whole difference between
        // a design that looks drawn and one that looks like it fell short.
        final float room = e.size > 0f ? box.height() * e.size / 100f : box.height();
        // A ceiling all the same, because filling a box by the ink alone is nonsense for the
        // short pieces: a dash inks about a tenth of the line it sits on, so "-" told to fill
        // its box came out as a black brick across the panel. The ceiling says how far a text
        // may be scaled up on account of having no tall letters in it - a figure, which inks
        // about seven tenths, is nowhere near it and still reaches the top of its box.
        final float size = Math.min(room / 0.7f,
                c.fillingSize(written, box.width(), room));
        if (size <= 0f) {
            return;
        }
        final Paint paint = c.textPaint(size, color);
        paint.setFakeBoldText(e.bold);
        final Rect ink = new Rect();
        paint.getTextBounds(written, 0, written.length(), ink);
        // A line that cannot be made to fit is first set smaller and only then cut. Both steps
        // matter. The fitting above converges on the size where the glyphs just touch the box
        // and accepts a couple of percent over, so a temperature filling its box can end a
        // hair too wide - and cutting that is how "13 degrees" turned into nothing at all. A
        // feed that names itself in a whole sentence, on the other hand, is still four times
        // too wide at the smallest size worth reading, and then it is cut: it says what it
        // can and leaves whatever is beside it alone.
        String line = written;
        if (ink.width() > box.width() && box.width() > 0f) {
            final float floor = Math.max(OeplCanvas.READABLE, size * 0.6f);
            while (paint.getTextSize() > floor && ink.width() > box.width()) {
                paint.setTextSize(Math.max(floor, paint.getTextSize() * 0.96f));
                paint.getTextBounds(line, 0, line.length(), ink);
            }
            if (ink.width() > box.width()) {
                while (line.length() > 1
                        && paint.measureText(line + "\u2026") > box.width()) {
                    line = line.substring(0, line.length() - 1);
                }
                if (line.trim().length() < 2) {
                    return;
                }
                line = line.trim() + "\u2026";
            }
            paint.getTextBounds(line, 0, line.length(), ink);
        }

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
        c.canvas.drawText(line, x, baseline, paint);
    }

    /**
     * A sentence inside its box, broken over as many lines as the box holds.
     * <p>
     * Without this a design could hold a word and not a sentence: one line set to whatever the
     * box allowed meant a note of ten words came out at four pixels on a tag and was gone after
     * the quantiser. With a size given it is kept; without one the largest size whose lines all
     * fit is found, which is the same promise the single line kind makes.
     */
    private void wrapped(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                         final int color, final String written) {
        float size = e.size > 0f ? box.height() * e.size / 100f : 0f;
        List<String> lines;
        if (size > 0f) {
            lines = lines(c, written, box.width(), size);
        } else {
            // from a line the height of the box downwards: the first size whose lines all fit
            size = box.height();
            lines = lines(c, written, box.width(), size);
            for (int guard = 0; guard < 64 && size > OeplCanvas.READABLE
                    && (lines.size() * c.lineHeight(size) > box.height()
                    || widest(c, lines, size) > box.width()); guard++) {
                size = Math.max(OeplCanvas.READABLE, size * 0.92f);
                lines = lines(c, written, box.width(), size);
            }
        }
        if (size <= 0f || lines.isEmpty()) {
            return;
        }
        final float lineHeight = c.lineHeight(size);
        // as many as the box holds, and the last one carries an ellipsis when it is not the last
        final int room = Math.max(1, (int) Math.floor(box.height() / lineHeight));
        final boolean cut = lines.size() > room;
        if (cut) {
            lines = new ArrayList<>(lines.subList(0, room));
            String last = lines.get(room - 1);
            while (last.length() > 1 && c.measure(last + "\u2026", size) > box.width()) {
                last = last.substring(0, last.length() - 1);
            }
            lines.set(room - 1, last.trim() + "\u2026");
        }
        // a word with no break in it can still be wider than the box at the smallest size
        // this allows, and an unclipped one runs clean across whatever stands beside it
        for (int i = 0; i < lines.size(); i++) {
            String one = lines.get(i);
            if (c.measure(one, size) <= box.width()) {
                continue;
            }
            while (one.length() > 1 && c.measure(one + "\u2026", size) > box.width()) {
                one = one.substring(0, one.length() - 1);
            }
            lines.set(i, one + "\u2026");
        }
        final float block = lines.size() * lineHeight;
        float top = box.top;
        if ("middle".equals(e.valign)) {
            top = box.centerY() - block / 2f;
        } else if ("bottom".equals(e.valign)) {
            top = box.bottom - block;
        }
        final int align = "center".equals(e.align) ? OeplCanvas.CENTER
                : "right".equals(e.align) ? OeplCanvas.RIGHT : OeplCanvas.LEFT;
        final float x = align == OeplCanvas.CENTER ? box.centerX()
                : align == OeplCanvas.RIGHT ? box.right : box.left;
        for (int i = 0; i < lines.size(); i++) {
            final Paint paint = c.textPaint(size, color);
            paint.setFakeBoldText(e.bold);
            paint.setTextAlign(align == OeplCanvas.CENTER ? Paint.Align.CENTER
                    : align == OeplCanvas.RIGHT ? Paint.Align.RIGHT : Paint.Align.LEFT);
            final Paint.FontMetrics fm = paint.getFontMetrics();
            c.canvas.drawText(lines.get(i), x, top + lineHeight * i - fm.ascent
                    + (lineHeight - (fm.descent - fm.ascent)) / 2f, paint);
        }
    }

    /** The width of the longest line, which is what decides whether the block fits. */
    private static float widest(final OeplCanvas c, final List<String> lines,
                                final float size) {
        float widest = 0f;
        for (final String one : lines) {
            widest = Math.max(widest, c.measure(one, size));
        }
        return widest;
    }

    /** Greedy wrapping on spaces, hyphens and the line breaks the author typed. */
    private static List<String> lines(final OeplCanvas c, final String written,
                                      final float width, final float size) {
        final List<String> out = new ArrayList<>();
        for (final String paragraph : written.split("\n", -1)) {
            if (paragraph.isEmpty()) {
                continue;
            }
            final StringBuilder line = new StringBuilder();
            for (final String word : paragraph.split(" ")) {
                if (word.isEmpty()) {
                    continue;
                }
                final String tried = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && c.measure(tried, size) > width) {
                    out.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                } else {
                    line.setLength(0);
                    line.append(tried);
                }
            }
            if (line.length() > 0) {
                out.add(line.toString());
            }
        }
        return out;
    }

    private void glyph(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                       final int color) {
        final OeplGlyphs.Glyph shape = glyphNamed(e.icon);
        if (shape != null) {
            OeplGlyphs.draw(c, shape, box.centerX(), box.centerY(),
                    Math.min(box.width(), box.height()), color);
            return;
        }
        // not one of the drawn shapes, so try the weather face, where the sun, the cloud and
        // the rest already live - naming them costs nothing and doubles the set
        final String fromTheFace = OeplIcons.named(e.icon);
        if (fromTheFace != null) {
            drawIcon(c, fromTheFace, box, color);
        }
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
        final int wanted = Math.max(1, Math.min(e.rows, 12));
        final List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < wanted; i++) {
            final String[] row = rowOf(e.source, i);
            if (row == null) {
                break;
            }
            rows.add(row);
        }
        if (rows.isEmpty()) {
            return;
        }
        // the height is shared out over the rows asked for, not over the rows there are, so a
        // list that is short today sits where it will sit tomorrow instead of sprawling
        final float rowHeight = box.height() / wanted;
        float size = c.sizeForHeight(rowHeight * 0.74f, rowHeight * 0.9f, OeplCanvas.READABLE);
        if (size <= 0f) {
            return;
        }

        // What one row needs, against what it has. The parts are measured rather than assumed:
        // a column of weekdays wasted the width of "00:00" on every row because the lead was
        // taken to be a time of day, and on a tag stood on end that width was the whole panel.
        final float need = needed(c, rows, size, box.width());
        boolean stacked = false;
        if (need > box.width()) {
            final float factor = box.width() / need;
            // a list set a quarter smaller is still read across a room, so that comes first;
            // past that the two parts of a row go one above the other instead, which is what
            // a tag stood on end needs and what no amount of shrinking would have given it
            if (factor >= 0.72f || !twoParts(rows)) {
                size = Math.max(OeplCanvas.READABLE, size * Math.max(0.72f, factor));
            } else {
                stacked = true;
            }
        }

        if (stacked) {
            stack(c, rows, box, color, rowHeight);
            return;
        }

        float lead = 0f;
        for (final String[] row : rows) {
            if (row[0] != null && !row[0].isEmpty()) {
                lead = Math.max(lead, c.measure(row[0], size));
            }
        }
        if (lead > 0f) {
            lead = Math.min(lead + c.measure(" ", size) * 1.4f, box.width() * 0.5f);
        }

        for (int i = 0; i < rows.size(); i++) {
            final String[] row = rows.get(i);
            final float y = box.top + rowHeight * i + (rowHeight - c.lineHeight(size)) / 2f;
            final float x = box.left + (row[0] == null || row[0].isEmpty() ? 0f : lead);
            float room = box.right - x;
            if (!end(row).isEmpty()) {
                c.textClipped(end(row), box.right, y, size, OeplCanvas.RIGHT, color,
                        box.width() * 0.55f, size);
                room -= c.measure(end(row), size) + c.measure("  ", size);
            }
            if (row[0] != null && !row[0].isEmpty()) {
                c.textClipped(row[0], box.left, y, size, OeplCanvas.LEFT, c.accent, lead, size);
            }
            if (room > 0f && !row[1].isEmpty()) {
                c.textClipped(row[1], x, y, size, OeplCanvas.LEFT, color, room, size);
            }
        }
    }

    /**
     * The width a row needs at this size: the parts that cannot give way, plus half the box
     * for the line itself.
     * <p>
     * The lead and the value are rigid - a time of day and a temperature are the length they
     * are - while the line between them is elastic and is cut with an ellipsis when it has to
     * be. Measuring the whole of the longest line instead meant one appointment nobody could
     * have fitted anywhere restructured the entire list, on a panel with room to spare.
     */
    private static float needed(final OeplCanvas c, final List<String[]> rows,
                                final float size, final float width) {
        float rigid = 0f;
        for (final String[] row : rows) {
            float fixed = 0f;
            if (row[0] != null && !row[0].isEmpty()) {
                fixed += c.measure(row[0] + " ", size) * 1.1f;
            }
            if (!end(row).isEmpty()) {
                fixed += c.measure("  " + end(row), size);
            }
            rigid = Math.max(rigid, fixed);
        }
        return rigid + width * 0.5f;
    }

    /** Whether a row is in two pieces that could go one above the other. */
    private static boolean twoParts(final List<String[]> rows) {
        for (final String[] row : rows) {
            if (row[0] != null && !row[0].isEmpty()) {
                return true;
            }
            if (row[1] != null && !row[1].isEmpty() && !end(row).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** The piece that goes on top when a row is stacked: the lead, or else the name. */
    private static String over(final String[] row) {
        return row[0] != null && !row[0].isEmpty() ? row[0] : row[1];
    }

    /** And the piece that goes under it: the line, or else the value on its own. */
    private static String under(final String[] row) {
        return row[0] != null && !row[0].isEmpty() ? line(row) : end(row);
    }

    /**
     * The two pieces of a row one above the other, for a box too narrow to hold both beside
     * each other: the time over the appointment, the name of a reading over its value.
     */
    private void stack(final OeplCanvas c, final List<String[]> rows, final RectF box,
                       final int color, final float rowHeight) {
        float titleSize = c.sizeForHeight(rowHeight * 0.46f, rowHeight * 0.54f,
                OeplCanvas.READABLE);
        if (titleSize <= 0f) {
            return;
        }
        float widest = 0f;
        for (final String[] row : rows) {
            widest = Math.max(widest, c.measure(under(row), titleSize));
        }
        if (widest > box.width()) {
            titleSize = Math.max(OeplCanvas.READABLE,
                    titleSize * Math.max(0.72f, box.width() / widest));
        }
        final float leadSize = Math.max(OeplCanvas.READABLE, titleSize * 0.74f);
        for (int i = 0; i < rows.size(); i++) {
            final String[] row = rows.get(i);
            final float top = box.top + rowHeight * i
                    + (rowHeight - c.lineHeight(leadSize) - c.lineHeight(titleSize)) / 2f;
            c.textClipped(over(row), box.left, top, leadSize, OeplCanvas.LEFT, c.accent,
                    box.width(), leadSize);
            c.textClipped(under(row), box.left, top + c.lineHeight(leadSize), titleSize,
                    OeplCanvas.LEFT, color, box.width(), titleSize);
        }
    }

    /** The row's own line, with the right hand end folded in where there is no room for it. */
    private static String line(final String[] row) {
        if (row[1] == null || row[1].isEmpty()) {
            return end(row);
        }
        return end(row).isEmpty() ? row[1] : row[1] + "  " + end(row);
    }

    private static String end(final String[] row) {
        return row.length > 2 && row[2] != null ? row[2] : "";
    }

    /**
     * One row of a list: the lead-in, the line itself and what belongs at the right hand end,
     * or null when there are no more.
     * <p>
     * Three pieces rather than two because a reading is a name and a number, and a column of
     * "Wohnzimmer 21.8 °C" with the numbers wherever the names happened to end is a column
     * nobody reads down. The right hand end is measured first and the name gets the rest.
     */
    @Nullable
    private String[] rowOf(final String source, final int index) {
        if ("notifications".equals(source)) {
            final List<PhoneStateStore.Note> notes = data.notifications;
            if (index >= notes.size()) {
                return null;
            }
            final PhoneStateStore.Note n = notes.get(index);
            return new String[]{n.source == null ? "" : n.source,
                    n.title != null ? n.title : (n.body == null ? "" : n.body), ""};
        }
        if ("readings".equals(source)) {
            if (index >= data.readings.size()) {
                return null;
            }
            final OeplReading r = data.readings.get(index);
            return new String[]{"", r.label, r.value};
        }
        if ("news".equals(source)) {
            if (index >= data.headlines.size()) {
                return null;
            }
            final OeplRssClient.Item item = data.headlines.get(index);
            return new String[]{"", item.title == null ? "" : item.title, ""};
        }
        if (source != null && source.startsWith("markets")) {
            if (index >= data.quotes.size()) {
                return null;
            }
            final MarketsClient.Quote quote = data.quotes.get(index);
            return new String[]{"", quote.label,
                    source.endsWith("change") ? quote.percent() : quote.price()};
        }
        if ("polls".equals(source)) {
            final PollsClient.Poll poll = data.poll;
            if (poll == null || index >= poll.shares.size()) {
                return null;
            }
            final PollsClient.Share share = poll.shares.get(index);
            return new String[]{"", share.party, share.percent()};
        }
        if ("pollen".equals(source)) {
            final PollenClient.Pollen pollen = data.pollen;
            final java.util.List<String> wanted = ContentSources.allergies();
            if (pollen == null || index >= wanted.size()) {
                return null;
            }
            final String allergen = wanted.get(index);
            final float count = pollen.now(allergen);
            return new String[]{"", ContentSources.allergenName(data.context, allergen),
                    count < 0f ? "-" : PollenClient.bandName(data.context,
                            PollenClient.band(allergen, count))};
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
            return new String[]{name, "", Math.round(d.minTemperature) + "° / "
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
        return new String[]{when, event.getTitle(), ""};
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

    /** A disc, or a ring of the given thickness. */
    private void circle(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                        final int color) {
        final float r = Math.min(box.width(), box.height()) / 2f;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        if (e.fill) {
            paint.setStyle(Paint.Style.FILL);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(thickness(c, e));
        }
        c.canvas.drawCircle(box.centerX(), box.centerY(), Math.max(1f, r - (e.fill ? 0f
                : thickness(c, e) / 2f)), paint);
    }

    /**
     * A bar that fills up to a percentage.
     * <p>
     * The figure comes out of the element's own text, so it is written the same way everything
     * else on a panel is: {@code {{display.battery}}} reads "87 %" and fills the bar to 87.
     * Anything that is not a number leaves the bar empty rather than taking the card down, and
     * the track is always drawn - an empty track says "nothing yet", a missing one says
     * nothing at all.
     */
    private void progress(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                          final int color) {
        final float line = thickness(c, e);
        c.strokeRect(box.left, box.top, box.width(), box.height(), color, line);
        final float share = Math.max(0f, Math.min(100f, numberIn(DesignVariables.fill(e.text, data)))) / 100f;
        final float inner = box.width() - line * 4f;
        if (share <= 0f || inner <= 0f) {
            return;
        }
        c.fillRect(box.left + line * 2f, box.top + line * 2f,
                Math.max(1f, inner * share), Math.max(1f, box.height() - line * 4f), color);
    }

    /** The first number in a line, however it is dressed: "87 %", "3.4 V", "-2°". */
    private static float numberIn(final String text) {
        final StringBuilder digits = new StringBuilder();
        boolean started = false;
        for (int i = 0; i < text.length(); i++) {
            final char ch = text.charAt(i);
            final boolean part = ch >= '0' && ch <= '9' || ch == '.' || ch == ','
                    || (!started && (ch == '-' || ch == '+'));
            if (part) {
                digits.append(ch == ',' ? '.' : ch);
                started = true;
            } else if (started) {
                break;
            }
        }
        try {
            return digits.length() == 0 ? 0f : Float.parseFloat(digits.toString());
        } catch (final NumberFormatException problem) {
            return 0f;
        }
    }

    /**
     * A series as a line or as columns: the days ahead, or the hours.
     * <p>
     * A panel is a poor place for a chart with axes and labels, and a good one for a shape:
     * whether the week is climbing or falling is read in an instant and needs no figures. The
     * scale is the series itself, so the shape always fills the box.
     */
    private void chart(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                       final int color) {
        final float[] series = series(e);
        if (series == null || series.length < 2) {
            return;
        }
        float low = series[0];
        float high = series[0];
        for (final float value : series) {
            low = Math.min(low, value);
            high = Math.max(high, value);
        }
        if (e.fill) {
            // Columns are read against the floor of the box, so the floor has to be zero:
            // a day with no rain is a gap, not a column of half the height of the one beside
            // it. A series that is nothing but zeroes then draws nothing, which is the honest
            // picture of a dry week.
            low = Math.min(0f, low);
            if (high - low < 0.01f) {
                return;
            }
        } else if (high - low < 0.01f) {
            // a flat line would sit on the floor; lift it into the middle instead
            low -= 0.5f;
            high += 0.5f;
        }
        final float step = box.width() / (e.fill ? series.length : series.length - 1);
        final float line = thickness(c, e);
        if (e.fill) {
            for (int i = 0; i < series.length; i++) {
                final float height = box.height() * (series[i] - low) / (high - low);
                if (height < 0.5f) {
                    // nothing that hour, and a hairline on the floor would read as
                    // something: an empty place under the label is the truer picture
                    continue;
                }
                c.fillRect(box.left + i * step + step * 0.12f, box.bottom - height,
                        Math.max(1f, step * 0.76f), Math.max(1f, height), color);
            }
            return;
        }
        for (int i = 1; i < series.length; i++) {
            final float fromX = box.left + (i - 1) * step;
            final float toX = box.left + i * step;
            final float fromY = box.bottom - box.height() * (series[i - 1] - low) / (high - low);
            final float toY = box.bottom - box.height() * (series[i] - low) / (high - low);
            c.line(fromX, fromY, toX, toY, color, line);
        }
    }

    /** The numbers a chart draws, as its source names them. */
    @Nullable
    private float[] series(final DesignSpec.Element e) {
        final int most = Math.max(2, Math.min(48, e.rows <= 1 ? 12 : e.rows));
        final String source = e.source == null || e.source.isEmpty() ? "hours" : e.source;
        // the series that come from somewhere other than the forecast, which is the one thing
        // a chart used to be able to draw
        if (source.startsWith("market.")) {
            return priceSeries(source.substring(7), most);
        }
        if (source.startsWith("polls")) {
            return pollSeries(most);
        }
        if (source.startsWith("pollen.")) {
            return pollenSeries(source.substring(7));
        }
        final OeplWeather w = data.weather;
        if (w == null) {
            return null;
        }
        final List<Float> values = new ArrayList<>();
        if (source.startsWith("hours")) {
            final long now = System.currentTimeMillis() / 1000L;
            final boolean rain = source.endsWith("rain");
            for (final OeplWeather.Hour h : w.hours) {
                if (h.epochSeconds >= now && values.size() < most) {
                    values.add(rain ? Math.max(0f, h.precipitation) : h.temperature);
                }
            }
        } else {
            final List<OeplWeather.Day> days = w.upcomingDays();
            for (int i = 0; i < days.size() && values.size() < most; i++) {
                final OeplWeather.Day d = days.get(i);
                if (source.endsWith("rain")) {
                    values.add(Math.max(0f, d.precipitation));
                } else if (source.endsWith("min")) {
                    values.add(d.minTemperature);
                } else {
                    values.add(d.maxTemperature);
                }
            }
        }
        if (values.size() < 2) {
            return null;
        }
        final float[] out = new float[values.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = values.get(i);
        }
        return out;
    }

    /** The last weeks of one price, as the watch list names it or by its place in the list. */
    @Nullable
    private float[] priceSeries(final String which, final int most) {
        MarketsClient.Quote found = null;
        try {
            final int index = Integer.parseInt(which);
            if (index >= 1 && index <= data.quotes.size()) {
                found = data.quotes.get(index - 1);
            }
        } catch (final NumberFormatException notANumber) {
            for (final MarketsClient.Quote quote : data.quotes) {
                if (quote.symbol.equalsIgnoreCase(which) || quote.label.equalsIgnoreCase(which)) {
                    found = quote;
                    break;
                }
            }
        }
        if (found == null || found.series.length < 2) {
            return null;
        }
        // the end of the series rather than the start of it: what a price did last week is
        // what a panel is asked about
        final int from = Math.max(0, found.series.length - most);
        final float[] out = new float[found.series.length - from];
        System.arraycopy(found.series, from, out, 0, out.length);
        return out;
    }

    /** The parties' shares as columns, strongest first. */
    @Nullable
    private float[] pollSeries(final int most) {
        final PollsClient.Poll poll = data.poll;
        if (poll == null || poll.shares.size() < 2) {
            return null;
        }
        final int rows = Math.min(most, poll.shares.size());
        final float[] out = new float[rows];
        for (int i = 0; i < rows; i++) {
            out[i] = poll.shares.get(i).percent;
        }
        return out;
    }

    /** One allergen over the days the forecast covers. */
    @Nullable
    private float[] pollenSeries(final String allergen) {
        final PollenClient.Pollen pollen = data.pollen;
        if (pollen == null || PollenClient.indexOf(allergen) < 0) {
            return null;
        }
        final float[] out = new float[PollenClient.DAYS];
        boolean anything = false;
        for (int day = 0; day < out.length; day++) {
            final float value = pollen.day(allergen, day);
            out[day] = Math.max(0f, value);
            anything |= value > 0f;
        }
        return anything ? out : null;
    }

    /**
     * The allergy calendar: what somebody reacts to, down the side, and the days across.
     * <p>
     * A row per allergy that was ticked under Content and a column per day, each cell a bar
     * as tall as the load of that day - which is the one shape that stays readable when the
     * whole thing is two centimetres wide and has been through a quantiser that knows three
     * colours. Words would not: "sehr hoch" in a cell of eleven pixels is a smudge, and the
     * bars can be compared down a column and across a row without being read at all.
     * <p>
     * The heaviest load of a day rather than its average, because that is the question being
     * asked. A day with one bad afternoon is a bad day for somebody with hay fever.
     */
    private void pollenCalendar(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                                final int color) {
        final PollenClient.Pollen pollen = data.pollen;
        if (pollen == null || box.height() < 12f || box.width() < 30f) {
            return;
        }
        final List<String> wanted = ContentSources.allergies();
        final int days = Math.max(1, Math.min(PollenClient.DAYS, e.rows <= 1 ? PollenClient.DAYS
                : e.rows));
        // As many rows as will carry a legible name, and no more. Six allergies squeezed into
        // a quarter panel come out as six grey smears; four of them read, and the two that
        // were dropped are the ones nobody ticked first. The head of the calendar takes a row
        // of its own, which is where the extra one comes from.
        int rows = wanted.size();
        float line = box.height() / (rows + 1f);
        float size = c.sizeForHeight(line * 0.7f, line * 0.92f, OeplCanvas.READABLE);
        while (rows > 1 && size <= 0f) {
            rows--;
            line = box.height() / (rows + 1f);
            size = c.sizeForHeight(line * 0.7f, line * 0.92f, OeplCanvas.READABLE);
        }
        if (size <= 0f) {
            return;
        }
        // The names may not take more than two fifths of a narrow panel: the columns are what
        // the calendar is for, and a tag stood on end has barely a hundred pixels across. The
        // longest name is what decides the size they are all set at - sized one by one, a row
        // called Mugwort came out half the height of the row above it, which reads as a
        // mistake rather than as a long word.
        final float widest = box.width() * 0.42f;
        float nameSize = size;
        while (nameSize > 6f && longestName(c, wanted, rows, nameSize) + nameSize * 0.4f
                > widest) {
            nameSize *= 0.93f;
        }
        final float names = Math.min(longestName(c, wanted, rows, nameSize) + nameSize * 0.4f,
                widest);
        final float cell = (box.width() - names) / days;
        if (cell < 4f) {
            return;
        }

        // The head: which day each column is. Fitted to its own column rather than set at the
        // size of the rows, because three weekdays over three narrow columns otherwise run
        // into one another and read as one word.
        for (int day = 0; day < days; day++) {
            final String what = day < pollen.dayNames.length ? pollen.dayNames[day] : "";
            if (!what.isEmpty()) {
                c.textFitted(what, box.left + names + cell * (day + 0.5f), box.top, size * 0.9f,
                        OeplCanvas.CENTER, color, cell * 0.92f);
            }
        }
        final float gap = Math.max(1f, cell * 0.16f);
        for (int row = 0; row < rows; row++) {
            final String allergen = wanted.get(row);
            final float top = box.top + line * (row + 1f);
            c.textFitted(ContentSources.allergenName(data.context, allergen), box.left,
                    top + (line - c.lineHeight(nameSize)) / 2f, nameSize, OeplCanvas.LEFT,
                    color, names - nameSize * 0.3f);
            for (int day = 0; day < days; day++) {
                final float count = pollen.day(allergen, day);
                final float left = box.left + names + cell * day + gap;
                final float right = box.left + names + cell * (day + 1f) - gap;
                final float bottom = top + line * 0.92f;
                final float room = line * 0.78f;
                final float rule = Math.max(1f, line * 0.08f);
                if (count < 0f) {
                    // Nothing known here, which is not the same as calm air: a short dash at
                    // half height, well clear of the rule a quiet day sits on.
                    final float middle = bottom - room * 0.45f;
                    c.line(left + cell * 0.18f, middle, right - cell * 0.18f, middle, color,
                            rule);
                    continue;
                }
                // Every cell stands on a rule, and the load grows up from it. The rule is what
                // makes a quiet day a quiet day rather than a cell nobody filled in - and it
                // costs a fraction of the ink an outline round each cell did, which on a tag
                // of a hundred pixels was most of what one could see.
                c.fillRect(left, bottom - rule, right - left, rule, color);
                final int band = PollenClient.band(allergen, count);
                if (band > 0) {
                    final float high = room * band / 4f;
                    c.fillRect(left, bottom - rule - high, right - left, high,
                            band >= 3 ? c.accent : color);
                }
            }
        }
    }

    /** How wide the longest of the allergy names is at one size. */
    private float longestName(final OeplCanvas c, final List<String> wanted, final int rows,
                              final float size) {
        float widest = 0f;
        for (int i = 0; i < rows && i < wanted.size(); i++) {
            widest = Math.max(widest,
                    c.measure(ContentSources.allergenName(data.context, wanted.get(i)), size));
        }
        return widest;
    }

    /**
     * A clock face with hands.
     * <p>
     * A panel that is rewritten once an hour cannot carry a second hand and does not want one:
     * what it can do is show the hour the way a wall clock does, which is read from the far
     * side of a room long before a line of figures is.
     */
    private void clock(final OeplCanvas c, final DesignSpec.Element e, final RectF box,
                       final int color) {
        final float r = Math.min(box.width(), box.height()) / 2f;
        if (r < 4f) {
            return;
        }
        final float cx = box.centerX();
        final float cy = box.centerY();
        final float line = Math.max(1f, thickness(c, e));
        final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setColor(color);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(line);
        c.canvas.drawCircle(cx, cy, r - line / 2f, ring);
        for (int hour = 0; hour < 12; hour++) {
            final double angle = Math.toRadians(hour * 30 - 90);
            final float from = r * (hour % 3 == 0 ? 0.74f : 0.86f);
            final float to = r * 0.95f;
            c.line(cx + (float) Math.cos(angle) * from, cy + (float) Math.sin(angle) * from,
                    cx + (float) Math.cos(angle) * to, cy + (float) Math.sin(angle) * to,
                    color, line);
        }
        final Calendar now = Calendar.getInstance();
        final float minutes = now.get(Calendar.MINUTE);
        final float hours = now.get(Calendar.HOUR) + minutes / 60f;
        hand(c, cx, cy, hours * 30f, r * 0.52f, color, line * 1.8f);
        hand(c, cx, cy, minutes * 6f, r * 0.8f, color, line * 1.1f);
        final Paint pin = new Paint(Paint.ANTI_ALIAS_FLAG);
        pin.setColor(color);
        c.canvas.drawCircle(cx, cy, Math.max(1f, line), pin);
    }

    private void hand(final OeplCanvas c, final float cx, final float cy, final float degrees,
                      final float length, final int color, final float width) {
        final double angle = Math.toRadians(degrees - 90);
        c.line(cx, cy, cx + (float) Math.cos(angle) * length,
                cy + (float) Math.sin(angle) * length, color, Math.max(1f, width));
    }

    /**
     * The moon as it stands tonight, from the face the weather cards use.
     * <p>
     * Taken from the forecast when it carries the phase, and worked out from the date when it
     * does not - the moon is the one thing on a panel that needs no service to be right.
     */
    private void moon(final OeplCanvas c, final RectF box, final int color) {
        final int degrees = data.weather != null && data.weather.moonPhase >= 0
                ? data.weather.moonPhase : moonDegreesNow();
        drawIcon(c, OeplIcons.moonFor(degrees), box, color);
    }

    /** The moon's phase in degrees, from a known new moon and the length of a lunation. */
    static int moonDegreesNow() {
        final double daysSinceNewMoon = (System.currentTimeMillis() / 86400000.0) - 10957.0
                + 0.5;
        final double phases = (daysSinceNewMoon - 6.0) / 29.530588853;
        double fraction = phases - Math.floor(phases);
        if (fraction < 0) {
            fraction += 1.0;
        }
        return (int) Math.round(fraction * 360.0) % 360;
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
