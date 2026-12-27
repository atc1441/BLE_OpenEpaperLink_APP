package de.atc1441.oepllink.oepl.content;


import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import androidx.annotation.Nullable;

import java.util.List;

/** Free text the user typed into the device settings, one line per line. */
public class TextContent implements CardContent {
    private final String heading;
    private final List<String> lines;

    public TextContent(@Nullable final String heading, final List<String> lines) {
        this.heading = heading;
        this.lines = lines;
    }

    @Nullable
    @Override
    public String title() {
        return heading == null || heading.trim().isEmpty() ? null : heading.trim();
    }

    @Override
    public boolean hasData() {
        return !lines.isEmpty();
    }

    @Override
    public void draw(final Canvas canvas, final CardStyle style, final RectF area) {
        if (lines.isEmpty()) {
            return;
        }
        final float pad = Math.max(2f, area.width() * 0.03f);
        final float lineH = area.height() / lines.size();
        final Paint paint = style.paint(style.ink, lines.size() <= 2, lineH * 0.72f);

        // one size for every line, so the block reads as a block - but no smaller than a panel
        // can still be read from across the room; what does not fit then is cut instead
        final float floor = Math.max(9f, Math.min(lineH * 0.5f, area.height() * 0.08f));
        for (final String line : lines) {
            style.fitNoSmallerThan(paint, line, area.width() - pad * 2, floor);
        }
        for (int i = 0; i < lines.size(); i++) {
            final String line = lines.get(i);
            // a line starting with ! is drawn in the accent colour
            final boolean highlight = line.startsWith("!");
            final String text = highlight ? line.substring(1).trim() : line;
            final Paint p = highlight ? style.paint(style.accent, true, paint.getTextSize()) : paint;
            style.drawEllipsised(canvas, text, area.left + pad,
                    Math.min(area.top + lineH * (i + 0.78f), style.baselineAbove(area.bottom, p)),
                    area.width() - pad * 2, p);
        }
    }
}
