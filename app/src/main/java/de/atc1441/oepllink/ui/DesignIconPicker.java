package de.atc1441.oepllink.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.oepl.card.OeplCanvas;
import de.atc1441.oepllink.oepl.card.OeplGlyphs;
import de.atc1441.oepllink.oepl.card.OeplIcons;

/**
 * Picking a symbol by looking at it.
 * <p>
 * The names of the symbols are not the symbols: "plug", "bolt" and "dot" tell somebody laying
 * out a panel almost nothing, and a list of thirty such words is a guessing game played one
 * round at a time - choose, close the sheet, look at the preview, start again. Every symbol is
 * drawn here by the same code that will draw it on the panel, at the size and in the two
 * colours the panel has, so what is picked is what appears.
 */
final class DesignIconPicker {

    interface Chosen {
        void pick(String name);
    }

    private DesignIconPicker() {
    }

    /** Every symbol a design may name: the drawn shapes first, then the weather face. */
    static List<String> names() {
        final List<String> names = new ArrayList<>();
        for (final OeplGlyphs.Glyph glyph : OeplGlyphs.Glyph.values()) {
            names.add(glyph.name().toLowerCase(Locale.ROOT));
        }
        for (final String named : OeplIcons.NAMED) {
            names.add(named);
        }
        return names;
    }

    static void show(final Context context, final Chosen chosen) {
        final float density = context.getResources().getDisplayMetrics().density;
        final int cell = Math.round(density * 76f);
        final int picture = Math.round(density * 44f);
        final int columns = Math.max(3, Math.min(6, Math.round(
                context.getResources().getConfiguration().screenWidthDp / 86f)));

        final GridLayout grid = new GridLayout(context);
        grid.setColumnCount(columns);
        final int pad = Math.round(density * 10f);
        grid.setPadding(pad, pad, pad, pad);

        final List<String> names = names();
        final androidx.appcompat.app.AlertDialog[] open = new androidx.appcompat.app.AlertDialog[1];
        for (final String name : names) {
            final LinearLayout item = new LinearLayout(context);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(0, pad / 2, 0, pad / 2);
            item.setClickable(true);
            item.setBackgroundResource(R.drawable.design_element_row);

            final ImageView image = new ImageView(context);
            image.setImageBitmap(drawn(name, picture));
            image.setBackgroundColor(Color.WHITE);
            item.addView(image, new LinearLayout.LayoutParams(picture, picture));

            final TextView label = new TextView(context);
            label.setText(name);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            label.setTextSize(10f);
            label.setMaxLines(1);
            label.setPadding(0, Math.round(density * 3f), 0, 0);
            item.addView(label);

            final GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = cell;
            params.height = GridLayout.LayoutParams.WRAP_CONTENT;
            grid.addView(item, params);
            item.setOnClickListener(v -> {
                chosen.pick(name);
                if (open[0] != null) {
                    open[0].dismiss();
                }
            });
        }

        final ScrollView scroll = new ScrollView(context);
        scroll.addView(grid);
        open[0] = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.editor_field_icon)
                .setView(scroll)
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** One symbol drawn the way the panel will draw it: hard pixels, ink on paper. */
    static Bitmap drawn(final String name, final int size) {
        final Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.WHITE);
        final OeplCanvas c = new OeplCanvas(canvas, size, size, Color.BLACK, Color.WHITE,
                Color.RED);
        final OeplGlyphs.Glyph shape = shapeNamed(name);
        final float room = size * 0.78f;
        if (shape != null) {
            OeplGlyphs.draw(c, shape, size / 2f, size / 2f, room, Color.BLACK);
            return bitmap;
        }
        final String fromTheFace = OeplIcons.named(name);
        if (fromTheFace != null) {
            c.iconFitted(fromTheFace, size / 2f, size / 2f, room, room, Color.BLACK);
        }
        return bitmap;
    }

    private static OeplGlyphs.Glyph shapeNamed(final String name) {
        try {
            return OeplGlyphs.Glyph.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }
}
