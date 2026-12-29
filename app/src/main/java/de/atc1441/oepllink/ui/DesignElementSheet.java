package de.atc1441.oepllink.ui;

import android.content.Context;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.design.DesignData;
import de.atc1441.oepllink.design.DesignSpec;
import de.atc1441.oepllink.design.DesignVariables;
import de.atc1441.oepllink.oepl.card.OeplGlyphs;

/**
 * Editing one element of a design.
 * <p>
 * Built in code rather than from a layout because what an element has depends on what it is: a
 * line has a thickness and no text, a list has a source and no size. A single form showing every
 * field with most of them greyed out is the kind of screen people give up on.
 */
final class DesignElementSheet {

    private DesignElementSheet() {
    }

    interface Done {
        void changed();
    }

    static void show(final BaseActivity activity, final DesignSpec.Element element,
                     @Nullable final OeplDisplay display, final Done done) {
        final Context context = activity;
        final LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        final int pad = dp(context, 18);
        form.setPadding(pad, dp(context, 6), pad, 0);

        final String type = element.type;
        final boolean isText = DesignSpec.Element.Type.TEXT.equals(type);
        final boolean isQr = DesignSpec.Element.Type.QR.equals(type);
        final boolean isShape = DesignSpec.Element.Type.BOX.equals(type)
                || DesignSpec.Element.Type.LINE.equals(type);

        final EditText text = isText || isQr
                ? field(form, context, R.string.editor_field_text, element.text,
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE) : null;
        if (text != null && display != null) {
            final MaterialButton variables = new MaterialButton(context, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            variables.setText(R.string.editor_variables);
            form.addView(variables);
            variables.setOnClickListener(v -> pickVariable(activity, display, name ->
                    text.getText().insert(Math.max(0, text.getSelectionStart()),
                            "{{" + name + "}}")));
        }

        // Where the box is and how large it is: four short numbers that go in pairs. On a
        // screen lying down each pair shares a line, which is the difference between a
        // dialog somebody scrolls through and one they can see.
        final boolean twoColumns = context.getResources().getBoolean(R.bool.form_two_columns);
        final EditText x;
        final EditText y;
        final EditText w;
        final EditText h;
        if (twoColumns) {
            final EditText[] place = pair(form, context,
                    R.string.editor_field_x, number(element.x),
                    R.string.editor_field_y, number(element.y));
            x = place[0];
            y = place[1];
            final EditText[] size2 = pair(form, context,
                    R.string.editor_field_w, number(element.w),
                    R.string.editor_field_h, number(element.h));
            w = size2[0];
            h = size2[1];
        } else {
            x = field(form, context, R.string.editor_field_x, number(element.x));
            y = field(form, context, R.string.editor_field_y, number(element.y));
            w = field(form, context, R.string.editor_field_w, number(element.w));
            h = field(form, context, R.string.editor_field_h, number(element.h));
        }

        final EditText size = isText
                ? field(form, context, R.string.editor_field_size, number(element.size)) : null;
        final EditText stroke = isShape
                ? field(form, context, R.string.editor_field_stroke, number(element.stroke))
                : null;
        final EditText rows = DesignSpec.Element.Type.LIST.equals(type)
                ? field(form, context, R.string.editor_field_rows,
                        String.valueOf(element.rows)) : null;

        final MaterialSwitch bold = isText
                ? toggle(form, context, R.string.editor_field_bold, element.bold) : null;
        final MaterialSwitch wrap = isText
                ? toggle(form, context, R.string.editor_field_wrap, element.wrap) : null;
        final MaterialSwitch fill = isShape
                ? toggle(form, context, R.string.editor_field_fill, element.fill) : null;

        final Choice align = isText
                ? choice(form, context, R.string.editor_field_align,
                        new String[]{"left", "center", "right"},
                        new String[]{"◀", "◆", "▶"}, element.align) : null;
        final Choice valign = isText
                ? choice(form, context, R.string.editor_field_valign,
                        new String[]{"top", "middle", "bottom"},
                        new String[]{"▲", "◆", "▼"}, element.valign) : null;
        final Choice color = choice(form, context, R.string.editor_field_color,
                new String[]{"ink", "accent", "paper"},
                new String[]{"ink", "accent", "paper"}, element.color);
        final Choice fit = DesignSpec.Element.Type.IMAGE.equals(type)
                ? choice(form, context, R.string.editor_field_fit,
                        new String[]{"contain", "cover"},
                        new String[]{"contain", "cover"}, element.fit) : null;
        final Choice source = DesignSpec.Element.Type.LIST.equals(type)
                ? choice(form, context, R.string.editor_field_source,
                        new String[]{"calendar", "notifications", "readings", "forecast"},
                        new String[]{"calendar", "notes", "values", "forecast"},
                        element.source.isEmpty() ? "calendar" : element.source) : null;

        final EditText icon = DesignSpec.Element.Type.ICON.equals(type)
                ? field(form, context, R.string.editor_field_icon, element.icon) : null;
        if (icon != null) {
            final MaterialButton pick = new MaterialButton(context, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            pick.setText(R.string.editor_field_icon);
            form.addView(pick);
            final String[] names = new String[OeplGlyphs.Glyph.values().length];
            for (int i = 0; i < names.length; i++) {
                names[i] = OeplGlyphs.Glyph.values()[i].name().toLowerCase(Locale.ROOT);
            }
            pick.setOnClickListener(v -> new MaterialAlertDialogBuilder(context)
                    .setItems(names, (d, which) -> icon.setText(names[which]))
                    .show());
        }

        final ScrollView scroll = new ScrollView(context);
        scroll.addView(form);

        new MaterialAlertDialogBuilder(context)
                .setTitle(titleOf(context, type))
                .setView(scroll)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    if (text != null) {
                        element.text = text.getText().toString();
                    }
                    element.x = parse(x, element.x);
                    element.y = parse(y, element.y);
                    element.w = parse(w, element.w);
                    element.h = parse(h, element.h);
                    if (size != null) {
                        element.size = parse(size, element.size);
                    }
                    if (stroke != null) {
                        element.stroke = parse(stroke, element.stroke);
                    }
                    if (rows != null) {
                        element.rows = (int) parse(rows, element.rows);
                    }
                    if (bold != null) {
                        element.bold = bold.isChecked();
                    }
                    if (wrap != null) {
                        element.wrap = wrap.isChecked();
                    }
                    if (fill != null) {
                        element.fill = fill.isChecked();
                    }
                    if (align != null) {
                        element.align = align.value();
                    }
                    if (valign != null) {
                        element.valign = valign.value();
                    }
                    element.color = color.value();
                    if (fit != null) {
                        element.fit = fit.value();
                    }
                    if (source != null) {
                        element.source = source.value();
                    }
                    if (icon != null) {
                        element.icon = icon.getText().toString().trim();
                    }
                    done.changed();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** The whole catalogue, with what each name says right now, to pick one from. */
    private static void pickVariable(final BaseActivity activity, final OeplDisplay display,
                                     final Chosen chosen) {
        final DesignData data = DesignData.of(activity, display);
        final List<DesignVariables.Variable> all = DesignVariables.catalogue(data);
        final List<String> labels = new ArrayList<>(all.size());
        for (final DesignVariables.Variable v : all) {
            labels.add(v.example.isEmpty() ? v.name : v.name + "   ·   " + v.example);
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.editor_variables)
                .setItems(labels.toArray(new String[0]),
                        (dialog, which) -> chosen.pick(all.get(which).name))
                .show();
    }

    private interface Chosen {
        void pick(String name);
    }

    // ------------------------------------------------------------------ small builders

    private static String titleOf(final Context context, final String type) {
        switch (type) {
            case DesignSpec.Element.Type.TEXT: return context.getString(R.string.editor_text);
            case DesignSpec.Element.Type.BOX: return context.getString(R.string.editor_box);
            case DesignSpec.Element.Type.LINE: return context.getString(R.string.editor_line);
            case DesignSpec.Element.Type.ICON: return context.getString(R.string.editor_icon);
            case DesignSpec.Element.Type.WEATHER_ICON:
                return context.getString(R.string.editor_weather_icon);
            case DesignSpec.Element.Type.IMAGE: return context.getString(R.string.editor_image);
            case DesignSpec.Element.Type.QR: return context.getString(R.string.editor_qr);
            case DesignSpec.Element.Type.LIST: return context.getString(R.string.editor_list);
            case DesignSpec.Element.Type.BARS: return context.getString(R.string.editor_bars);
            default: return type;
        }
    }

    /** Two short fields on one line, each with its caption above it. */
    private static EditText[] pair(final LinearLayout form, final Context context,
                                   final int leftLabel, final String leftValue,
                                   final int rightLabel, final String rightValue) {
        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        final LinearLayout left = column(context, row, 0);
        final LinearLayout right = column(context, row, dp(context, 12));
        return new EditText[]{
                field(left, context, leftLabel, leftValue),
                field(right, context, rightLabel, rightValue)};
    }

    private static LinearLayout column(final Context context, final LinearLayout row,
                                       final int gap) {
        final LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        params.setMarginStart(gap);
        row.addView(column, params);
        return column;
    }

    private static EditText field(final LinearLayout form, final Context context,
                                  final int label, final String value) {
        return field(form, context, label, value,
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                        | InputType.TYPE_NUMBER_FLAG_SIGNED);
    }

    private static EditText field(final LinearLayout form, final Context context,
                                  final int label, final String value, final int inputType) {
        final TextView caption = new TextView(context);
        caption.setText(label);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        caption.setPadding(0, dp(context, 10), 0, 0);
        form.addView(caption);
        final EditText field = new EditText(context);
        field.setInputType(inputType);
        field.setText(value);
        field.setGravity(Gravity.TOP | Gravity.START);
        form.addView(field);
        return field;
    }

    private static MaterialSwitch toggle(final LinearLayout form, final Context context,
                                         final int label, final boolean on) {
        final MaterialSwitch toggle = new MaterialSwitch(context);
        toggle.setText(label);
        toggle.setChecked(on);
        toggle.setPadding(0, dp(context, 10), 0, 0);
        form.addView(toggle);
        return toggle;
    }

    /** A row of buttons where exactly one is on, which is clearer than a dropdown of three. */
    private static Choice choice(final LinearLayout form, final Context context, final int label,
                                 final String[] values, final String[] labels,
                                 final String current) {
        final TextView caption = new TextView(context);
        caption.setText(label);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        caption.setPadding(0, dp(context, 10), 0, 0);
        form.addView(caption);
        final MaterialButtonToggleGroup group = new MaterialButtonToggleGroup(context);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        final int[] ids = new int[values.length];
        for (int i = 0; i < values.length; i++) {
            final MaterialButton button = new MaterialButton(context, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            button.setText(labels[i]);
            button.setId(View.generateViewId());
            ids[i] = button.getId();
            group.addView(button, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (values[i].equals(current)) {
                group.check(button.getId());
            }
        }
        form.addView(group);
        return new Choice(group, ids, values, current);
    }

    private static final class Choice {
        private final MaterialButtonToggleGroup group;
        private final int[] ids;
        private final String[] values;
        private final String fallback;

        Choice(final MaterialButtonToggleGroup group, final int[] ids, final String[] values,
               final String fallback) {
            this.group = group;
            this.ids = ids;
            this.values = values;
            this.fallback = fallback;
        }

        String value() {
            final int checked = group.getCheckedButtonId();
            for (int i = 0; i < ids.length; i++) {
                if (ids[i] == checked) {
                    return values[i];
                }
            }
            return fallback;
        }
    }

    private static String number(final float value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private static float parse(final EditText field, final float fallback) {
        try {
            return Float.parseFloat(field.getText().toString().trim().replace(',', '.'));
        } catch (final Exception e) {
            return fallback;
        }
    }

    private static int dp(final Context context, final int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }
}
