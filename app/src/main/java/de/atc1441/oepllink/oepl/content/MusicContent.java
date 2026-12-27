package de.atc1441.oepllink.oepl.content;


import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.core.MusicInfo;

/** Whatever the phone is playing. */
public class MusicContent implements CardContent {
    @Nullable
    private final MusicInfo spec;
    private final boolean playing;

    /** The title bar wording, in the app's language rather than in the card's. */
    private final String heading;

    public MusicContent(@Nullable final MusicInfo spec, final boolean playing,
                        final String heading) {
        this.spec = spec;
        this.playing = playing;
        this.heading = heading;
    }

    @Nullable
    @Override
    public String title() {
        return heading;
    }

    @Override
    public boolean hasData() {
        return spec != null && (spec.getTrack() != null || spec.getArtist() != null);
    }

    @Override
    public void draw(final Canvas canvas, final CardStyle style, final RectF area) {
        if (spec == null) {
            return;
        }
        final float pad = Math.max(2f, area.width() * 0.04f);
        final float left = area.left + pad;
        final float width = area.width() - pad * 2;

        // a title is sized by the room it has in both directions, otherwise a tall narrow
        // panel shows one huge letter and an ellipsis
        final Paint track = style.paint(style.ink, true,
                Math.min(area.height() * 0.30f, width * 0.17f));
        final Paint artist = style.paint(style.accent, true,
                Math.min(area.height() * 0.21f, width * 0.13f));
        final Paint album = style.paint(style.ink, false,
                Math.min(area.height() * 0.17f, width * 0.11f));

        float y = area.top + area.height() * 0.34f;
        style.drawEllipsised(canvas, spec.getTrack(), left, y, width, track);
        y += area.height() * 0.27f;
        style.drawEllipsised(canvas, spec.getArtist(), left, y, width, artist);
        if (spec.getAlbum() != null && area.height() > 60) {
            y += area.height() * 0.22f;
            style.drawEllipsised(canvas, spec.getAlbum(), left, y, width, album);
        }
    }
}
