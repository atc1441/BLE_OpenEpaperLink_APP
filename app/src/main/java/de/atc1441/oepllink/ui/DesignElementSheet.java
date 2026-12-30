package de.atc1441.oepllink.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.LabelFormatter;
import com.google.android.material.slider.Slider;

import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.design.DesignData;
import de.atc1441.oepllink.design.DesignSpec;
import de.atc1441.oepllink.design.DesignVariables;

/**
 * Editing one element of a design.
 * <p>
 * It is a sheet from the bottom rather than a dialog in the middle, and that is the whole idea
 * of it: the panel stays in view above while the element is being worked on, so every change is
 * seen on the card at the moment it is made. An element edited in a box that covers the design
 * is edited blind, and on e-paper - where the type is set to whatever its box allows - blind is
 * exactly what nobody can afford.
 * <p>
 * Figures are dialled, not typed. A position in percent is a thing to feel for: a few taps on a
 * plus button with the box sliding across the panel beats typing 37 and finding out it should
 * have been 34, and every step gives a small knock under the finger so the hand knows where it
 * is without the eye leaving the picture. The figure itself is still a button: tapping it types
 * the number, for the one case in twenty where somebody already knows it.
 * <p>
 * Built in code rather than from a layout because what an element has depends on what it is: a
 * line has a thickness and no text, a list has a source and no size. A single form showing every
 * field with most of them greyed out is the kind of screen people give up on.
 */
final class DesignElementSheet {

    private DesignElementSheet() {
    }

    interface Done {
        /** Something settled that the element list and the stored design need to know. */
        void changed();

        /**
         * A figure is being dialled right now: the card may follow, nothing is written down.
         * Called for every step of a slider and every letter typed, so it has to be cheap.
         */
        void nudged();
    }

    static void show(final BaseActivity activity, final DesignSpec.Element element,
                     @Nullable final OeplDisplay display, final Done done) {
        final Context context = activity;
        // What it looked like when the sheet opened. Everything in here is live, so this is
        // the way back: not a Cancel button that pretends nothing happened, but one that puts
        // the element back the way it was.
        final DesignSpec.Element before = element.copy();

        final LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        final int pad = dp(context, 18);
        form.setPadding(pad, 0, pad, dp(context, 20));

        final String type = element.type;
        final boolean isText = DesignSpec.Element.Type.TEXT.equals(type);
        final boolean isQr = DesignSpec.Element.Type.QR.equals(type);
        final boolean isShape = DesignSpec.Element.Type.BOX.equals(type)
                || DesignSpec.Element.Type.LINE.equals(type)
                || DesignSpec.Element.Type.CIRCLE.equals(type)
                || DesignSpec.Element.Type.CHART.equals(type)
                || DesignSpec.Element.Type.CLOCK.equals(type)
                || DesignSpec.Element.Type.PROGRESS.equals(type);
        final boolean isProgress = DesignSpec.Element.Type.PROGRESS.equals(type);
        final boolean isChart = DesignSpec.Element.Type.CHART.equals(type);
        final boolean isList = DesignSpec.Element.Type.LIST.equals(type);
        final boolean isIcon = DesignSpec.Element.Type.ICON.equals(type);
        final boolean isPollen = DesignSpec.Element.Type.POLLEN.equals(type);

        // ---------------------------------------------------------- what it says
        if (isText || isQr || isProgress || isIcon || isList || isChart) {
            heading(form, context, R.string.editor_group_content);
        }
        if (isText || isQr || isProgress) {
            final EditText text = field(form, context,
                    isProgress ? R.string.editor_field_value : R.string.editor_field_text,
                    element.text,
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            text.addTextChangedListener(new Watcher(written -> {
                element.text = written;
                done.nudged();
            }));
            if (display != null) {
                final MaterialButton variables = outlined(context, R.string.editor_variables);
                form.addView(variables);
                variables.setOnClickListener(v -> pickVariable(activity, display, name ->
                        text.getText().insert(Math.max(0, text.getSelectionStart()),
                                "{{" + name + "}}")));
            }
        }
        if (isIcon) {
            icon(form, context, element, done);
        }
        if (isList) {
            choice(form, context, R.string.editor_field_source,
                    new String[]{"calendar", "notifications", "readings", "forecast",
                            "news", "markets", "markets.change", "polls", "pollen"},
                    new String[]{"calendar", "notes", "values", "forecast",
                            "news", "prices", "prices %", "poll", "pollen"},
                    element.source.isEmpty() ? "calendar" : element.source, picked -> {
                        element.source = picked;
                        done.changed();
                    });
        }
        if (isChart) {
            choice(form, context, R.string.editor_field_series,
                    new String[]{"hours.temp", "hours.rain", "days.max", "days.min", "days.rain",
                            "market.1", "market.2", "market.3", "polls"},
                    new String[]{"h \u00b0", "h mm", "d max", "d min", "d mm",
                            "price 1", "price 2", "price 3", "poll"},
                    element.source.isEmpty() ? "hours.temp" : element.source, picked -> {
                        element.source = picked;
                        done.changed();
                    });
        }
        if (isList || isChart || isPollen) {
            // the allergy calendar counts days rather than rows: its rows are whatever was
            // ticked under Content, and there are only four days of forecast to show
            dial(form, context,
                    isChart ? R.string.editor_field_points
                            : isPollen ? R.string.editor_field_days
                            : R.string.editor_field_rows,
                    element.rows, 1, isPollen ? 4 : 16,
                    value -> String.valueOf(Math.round(value)),
                    value -> {
                        element.rows = Math.round(value);
                        done.nudged();
                    });
        }

        // ---------------------------------------------------------- where it sits
        heading(form, context, R.string.editor_group_place);
        dial(form, context, R.string.editor_field_x, element.x, 0, 100,
                DesignElementSheet::percent, value -> {
                    element.x = value;
                    done.nudged();
                });
        dial(form, context, R.string.editor_field_y, element.y, 0, 100,
                DesignElementSheet::percent, value -> {
                    element.y = value;
                    done.nudged();
                });
        final Dial width = dial(form, context, R.string.editor_field_w, element.w, 1, 100,
                DesignElementSheet::percent, value -> {
                    element.w = value;
                    done.nudged();
                });
        final Dial height = dial(form, context, R.string.editor_field_h, element.h, 1, 100,
                DesignElementSheet::percent, value -> {
                    element.h = value;
                    done.nudged();
                });
        placing(form, context, element, width, height, done);

        // ---------------------------------------------------------- how it looks
        heading(form, context, R.string.editor_group_look);
        if (isText) {
            dial(form, context, R.string.editor_field_size, element.size, 0, 100,
                    value -> value < 0.5f
                            ? context.getString(R.string.editor_size_auto) : percent(value),
                    value -> {
                        element.size = value;
                        done.nudged();
                    });
            toggle(form, context, R.string.editor_field_bold, element.bold, on -> {
                element.bold = on;
                done.changed();
            });
            toggle(form, context, R.string.editor_field_wrap, element.wrap, on -> {
                element.wrap = on;
                done.changed();
            });
            choice(form, context, R.string.editor_field_align,
                    new String[]{"left", "center", "right"},
                    new String[]{"\u25c0", "\u25c6", "\u25b6"}, element.align, picked -> {
                        element.align = picked;
                        done.changed();
                    });
            choice(form, context, R.string.editor_field_valign,
                    new String[]{"top", "middle", "bottom"},
                    new String[]{"\u25b2", "\u25c6", "\u25bc"}, element.valign, picked -> {
                        element.valign = picked;
                        done.changed();
                    });
        }
        choice(form, context, R.string.editor_field_color,
                new String[]{"ink", "accent", "paper"},
                new String[]{"ink", "accent", "paper"}, element.color, picked -> {
                    element.color = picked;
                    done.changed();
                });
        if (isShape) {
            toggle(form, context, R.string.editor_field_fill, element.fill, on -> {
                element.fill = on;
                done.changed();
            });
            // Dialled in tenths of a percent and stepped in whole numbers: a slider that steps
            // in fractions is a slider arguing with its own arithmetic.
            dial(form, context, R.string.editor_field_stroke, element.stroke * 10f, 1, 50,
                    value -> String.format(Locale.ROOT, "%.1f %%", value / 10f),
                    value -> {
                        element.stroke = value / 10f;
                        done.nudged();
                    });
        }
        if (DesignSpec.Element.Type.IMAGE.equals(type)) {
            choice(form, context, R.string.editor_field_fit,
                    new String[]{"contain", "cover"},
                    new String[]{"contain", "cover"}, element.fit, picked -> {
                        element.fit = picked;
                        done.changed();
                    });
        }

        // ---------------------------------------------------------- the sheet itself
        final NestedScrollView scroll = new NestedScrollView(context);
        scroll.addView(form);
        final LinearLayout whole = new LinearLayout(context);
        whole.setOrientation(LinearLayout.VERTICAL);

        final BottomSheetDialog sheet = new BottomSheetDialog(context);
        final MaterialButton back = outlined(context, R.string.editor_reset);
        back.setOnClickListener(v -> {
            element.take(before);
            done.changed();
            sheet.dismiss();
        });
        final LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wide.setMargins(0, dp(context, 20), 0, dp(context, 8));
        form.addView(back, wide);

        final View bar = header(context, element.type, sheet);
        whole.addView(bar);
        // The list of dials scrolls inside the sheet, which is not a detail of layout but the
        // whole reason the sheet works: a scrolling view that can actually scroll hands a
        // straight up and down drag to the page, and a slider only takes the ones that run
        // along it. Left to size itself to its contents the view cannot scroll at all, and
        // then every attempt to reach the bottom of the form lands on whichever slider is
        // under the finger and moves it.
        whole.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        // The column has to be told to fill the sheet, or it sizes itself to its contents
        // again and the scrolling view inside it goes back to being unable to scroll.
        whole.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        sheet.setContentView(whole);
        // It opens at a height that leaves the panel above it on screen, and no higher: the
        // whole point of a sheet here is that the design can still be seen over its top edge.
        // It can be pulled up by hand for a long form, and what is behind it is barely dimmed
        // for the same reason - a card behind a grey veil cannot be judged.
        final View host = (View) whole.getParent();
        if (host != null) {
            // The sheet is given a height rather than left to take what it likes, and that
            // one decision is what makes the rest of it work. At a fixed height the list
            // inside it genuinely scrolls, so a drag that runs up and down belongs to the
            // list and only a drag that runs along a slider belongs to the slider - with a
            // sheet that sizes itself to its contents, every attempt to reach the bottom of
            // the form lands on whichever slider is under the finger and moves it. It also
            // means the sheet never grows over the panel: the design stays in sight from
            // the moment the element is opened to the moment it is let go.
            final android.util.TypedValue share = new android.util.TypedValue();
            context.getResources().getValue(R.dimen.editor_sheet_share, share, true);
            final int roomy = Math.round(
                    context.getResources().getDisplayMetrics().heightPixels * share.getFloat());
            host.getLayoutParams().height = roomy;
            final BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(host);
            behavior.setPeekHeight(roomy, false);
            behavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
            // A short form - a line has four figures and a colour - should not open as a
            // tall sheet with nothing in the lower half of it. Once it has been laid out we
            // know how much of it there is, and the sheet is cut down to that.
            whole.post(() -> {
                final int wants = bar.getHeight() + form.getHeight() + dp(context, 12);
                if (wants > dp(context, 160) && wants < roomy) {
                    host.getLayoutParams().height = wants;
                    host.requestLayout();
                    behavior.setPeekHeight(wants, false);
                }
            });
        }
        if (sheet.getWindow() != null) {
            sheet.getWindow().setDimAmount(0.16f);
        }
        // Whatever was dialled is kept when the sheet goes, however it goes: the Done button,
        // the back gesture, a tap outside. There is no way out of here that loses work.
        sheet.setOnDismissListener(d -> done.changed());
        sheet.show();
    }

    /** The bar across the top: what is being edited, and the way out. */
    private static View header(final Context context, final String type,
                               final BottomSheetDialog sheet) {
        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 18), dp(context, 14), dp(context, 12), dp(context, 6));
        final TextView title = new TextView(context);
        title.setText(DesignKinds.name(context, type));
        title.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_TitleLarge);
        row.addView(title, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final MaterialButton done = new MaterialButton(context);
        done.setText(R.string.editor_done);
        done.setOnClickListener(v -> sheet.dismiss());
        row.addView(done);
        return row;
    }

    /**
     * The three placements worth a button of their own.
     * <p>
     * Centring something by hand means dialling until the two gaps look equal, which is a
     * minute of work for an answer that is arithmetic: a box 40 wide is centred at 30 and
     * nowhere else. Filling the panel is the same kind of answer. Everything else is left to
     * the fingers, where it belongs.
     */
    private static void placing(final LinearLayout form, final Context context,
                                final DesignSpec.Element element, final Dial width,
                                final Dial height, final Done done) {
        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(context, 10), 0, 0);
        final int[] labels = {R.string.editor_place_centre_x, R.string.editor_place_centre_y,
                R.string.editor_place_fill};
        for (int i = 0; i < labels.length; i++) {
            final MaterialButton button = outlined(context, labels[i]);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            button.setInsetTop(0);
            button.setInsetBottom(0);
            final LinearLayout.LayoutParams part = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            part.setMarginStart(i == 0 ? 0 : dp(context, 6));
            row.addView(button, part);
            final int which = i;
            button.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (which == 0) {
                    element.x = Math.max(0f, Math.round((100f - element.w) / 2f));
                } else if (which == 1) {
                    element.y = Math.max(0f, Math.round((100f - element.h) / 2f));
                } else {
                    element.x = 0f;
                    element.y = 0f;
                    element.w = 100f;
                    element.h = 100f;
                    width.set(100f);
                    height.set(100f);
                }
                done.changed();
            });
        }
        form.addView(row);
    }

    // ------------------------------------------------------------------ the dial

    /** A figure that is dialled: a slider between two buttons, with the reading above it. */
    private static final class Dial {
        private final Slider slider;

        Dial(final Slider slider) {
            this.slider = slider;
        }

        void set(final float value) {
            slider.setValue(snap(value, slider.getValueFrom(), slider.getValueTo()));
        }
    }

    private interface Reading {
        String of(float value);
    }

    private interface Dialled {
        void to(float value);
    }

    /**
     * One figure, dialled.
     * <p>
     * The slider is for finding a value, the two buttons for the last step onto it - a thumb
     * cannot reliably hit 37 of 100 on a slider, and held down the buttons run, so the long
     * way round is not long. The reading above is a button as well: tapping it types the
     * figure out.
     */
    private static Dial dial(final LinearLayout form, final Context context, final int label,
                             final float value, final float least, final float most,
                             final Reading reading, final Dialled dialled) {
        final LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(context, 12), 0, 0);
        final TextView caption = new TextView(context);
        caption.setText(label);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        top.addView(caption, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final TextView shown = new TextView(context);
        shown.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        shown.setPadding(dp(context, 12), dp(context, 5), dp(context, 12), dp(context, 5));
        shown.setBackgroundResource(R.drawable.design_element_row);
        shown.setText(reading.of(value));
        top.addView(shown);
        form.addView(top);

        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        final Slider slider = new Slider(context);
        slider.setValueFrom(least);
        slider.setValueTo(most);
        slider.setStepSize(1f);
        slider.setValue(snap(value, least, most));
        slider.setLabelBehavior(LabelFormatter.LABEL_GONE);
        // A hundred steps drawn as a hundred dots is a dotted line, not a scale. The reading
        // above the slider says where it stands; the track only has to show how far along
        // that is.
        slider.setTickVisibilityMode(
                com.google.android.material.slider.TickVisibilityMode.TICK_VISIBILITY_HIDDEN);
        // and no mark at the far end either: on a track this short it reads as a speck of
        // dirt beside the line rather than as "this is where full is"
        slider.setTrackStopIndicatorSize(0);
        slider.addOnChangeListener((which, now, fromUser) -> {
            shown.setText(reading.of(now));
            dialled.to(now);
            // A knock for every step, which is what lets a slider be steered while the eye
            // is on the panel rather than on the slider.
            which.performHapticFeedback(tick());
        });

        final MaterialButton less = step(context, "\u2212", R.string.editor_less);
        final MaterialButton more = step(context, "+", R.string.editor_more);
        row.addView(less, sized(context));
        row.addView(slider, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(more, sized(context));
        form.addView(row);

        final Dial dial = new Dial(slider);
        repeat(less, () -> dial.set(slider.getValue() - 1f));
        repeat(more, () -> dial.set(slider.getValue() + 1f));
        shown.setOnClickListener(v -> exactly(context, label, slider, least, most));
        return dial;
    }

    private static MaterialButton step(final Context context, final String sign,
                                       final int describes) {
        final MaterialButton button = new MaterialButton(context, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(sign);
        button.setContentDescription(context.getString(describes));
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setPadding(0, 0, 0, 0);
        button.setCornerRadius(dp(context, 12));
        return button;
    }

    /**
     * The size of a step button: a finger's worth and no more.
     * <p>
     * Left to itself a Material button is a lozenge as wide as its content wants and as tall
     * as a button in a dialog, which beside a slider comes out as two large circles with a
     * short piece of track between them. The slider is the instrument here; the buttons are
     * the fine adjustment, and they should look like it.
     */
    private static LinearLayout.LayoutParams sized(final Context context) {
        return new LinearLayout.LayoutParams(dp(context, 52), dp(context, 44));
    }

    /**
     * A button that goes on while it is held, so a hundred steps are one press rather than a
     * hundred taps.
     */
    private static void repeat(final View button, final Runnable step) {
        final Handler handler = new Handler(Looper.getMainLooper());
        final Runnable[] again = new Runnable[1];
        again[0] = () -> {
            step.run();
            handler.postDelayed(again[0], 55);
        };
        button.setOnClickListener(v -> step.run());
        button.setOnLongClickListener(v -> {
            again[0].run();
            return true;
        });
        button.setOnTouchListener((v, event) -> {
            final int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                handler.removeCallbacks(again[0]);
            }
            return false;
        });
    }

    /** The figure typed out, for the one time in twenty that somebody knows it exactly. */
    private static void exactly(final Context context, final int label, final Slider slider,
                                final float least, final float most) {
        final EditText field = new EditText(context);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        field.setText(String.format(Locale.ROOT, "%.0f", slider.getValue()));
        field.setSelectAllOnFocus(true);
        final int pad = dp(context, 20);
        final android.widget.FrameLayout wrapper = new android.widget.FrameLayout(context);
        wrapper.setPadding(pad, pad / 2, pad, 0);
        wrapper.addView(field);
        new MaterialAlertDialogBuilder(context)
                .setTitle(label)
                .setView(wrapper)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    try {
                        slider.setValue(snap(Float.parseFloat(
                                field.getText().toString().trim().replace(',', '.')),
                                least, most));
                    } catch (final Exception ignored) {
                        // left as it was; a figure that does not read is not a figure
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** On a whole step and inside the ends, which is the only thing a slider will accept. */
    private static float snap(final float value, final float least, final float most) {
        return Math.max(least, Math.min(most, Math.round(value)));
    }

    private static String percent(final float value) {
        return String.format(Locale.ROOT, "%.0f %%", value);
    }

    /** The lightest knock the phone has for one step of a dial. */
    private static int tick() {
        return android.os.Build.VERSION.SDK_INT >= 34
                ? HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                : HapticFeedbackConstants.CLOCK_TICK;
    }

    // ------------------------------------------------------------------ the other fields

    /** The symbol, its name and a picture of it, which "plug" and "bolt" otherwise are not. */
    private static void icon(final LinearLayout form, final Context context,
                             final DesignSpec.Element element, final Done done) {
        final EditText name = field(form, context, R.string.editor_field_icon, element.icon,
                InputType.TYPE_CLASS_TEXT);
        final android.widget.ImageView shown = new android.widget.ImageView(context);
        final int size = dp(context, 44);
        shown.setBackgroundColor(android.graphics.Color.WHITE);
        shown.setImageBitmap(DesignIconPicker.drawn(element.icon, size));
        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(shown, new LinearLayout.LayoutParams(size, size));
        final MaterialButton pick = outlined(context, R.string.editor_icon_pick);
        final LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        wide.setMarginStart(dp(context, 10));
        row.addView(pick, wide);
        form.addView(row);
        name.addTextChangedListener(new Watcher(written -> {
            shown.setImageBitmap(DesignIconPicker.drawn(written, size));
            element.icon = written.trim();
            done.nudged();
        }));
        pick.setOnClickListener(v -> DesignIconPicker.show(context, picked -> {
            name.setText(picked);
            pick.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }));
    }

    /**
     * The whole catalogue to pick a name from: grouped, with what each one says right now.
     * <p>
     * A hundred names in one flat column is a wall. They fall into groups on their own - the
     * clock, the forecast, this display, the phone - so the groups are headed and the live
     * value stands beside each name: picking "weather.h3.temp" is a different decision when
     * the column says it reads 7° than when it says nothing at all.
     */
    private static void pickVariable(final BaseActivity activity, final OeplDisplay display,
                                     final Chosen chosen) {
        final DesignData data = DesignData.of(activity, display);
        final List<DesignVariables.Variable> all = DesignVariables.catalogue(data);
        final Context context = activity;
        final LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        final int pad = dp(context, 18);
        column.setPadding(pad, dp(context, 4), pad, 0);

        final androidx.appcompat.app.AlertDialog[] open =
                new androidx.appcompat.app.AlertDialog[1];
        String group = "";
        for (final DesignVariables.Variable variable : all) {
            final String mine = variable.name.contains(".")
                    ? variable.name.substring(0, variable.name.indexOf('.')) : variable.name;
            if (!mine.equals(group)) {
                group = mine;
                final TextView heading = new TextView(context);
                heading.setText(groupName(context, mine));
                heading.setTextAppearance(
                        com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
                heading.setPadding(0, dp(context, 14), 0, dp(context, 2));
                column.addView(heading);
            }
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setClickable(true);
            row.setBackgroundResource(R.drawable.design_element_row);
            row.setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8));
            final TextView name = new TextView(context);
            name.setText(variable.name);
            row.addView(name);
            final TextView says = new TextView(context);
            says.setText(variable.example.isEmpty()
                    ? context.getString(R.string.editor_variable_empty)
                    : variable.example);
            says.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            says.setTextColor(com.google.android.material.color.MaterialColors.getColor(says,
                    androidx.appcompat.R.attr.colorPrimary));
            row.addView(says);
            column.addView(row);
            final String picked = variable.name;
            row.setOnClickListener(v -> {
                chosen.pick(picked);
                if (open[0] != null) {
                    open[0].dismiss();
                }
            });
        }
        final ScrollView scroll = new ScrollView(context);
        scroll.addView(column);
        open[0] = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.editor_variables)
                .setView(scroll)
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** What a group of variables is called, so the headings are words and not prefixes. */
    private static String groupName(final Context context, final String prefix) {
        switch (prefix) {
            case "now": return context.getString(R.string.editor_group_now);
            case "weather": return context.getString(R.string.editor_group_weather);
            case "display": return context.getString(R.string.editor_group_display);
            case "phone": return context.getString(R.string.editor_group_phone);
            case "app": return context.getString(R.string.editor_group_app);
            case "event": return context.getString(R.string.editor_group_event);
            case "note": return context.getString(R.string.editor_group_note);
            case "reading": return context.getString(R.string.editor_group_reading);
            default: return context.getString(R.string.editor_group_other);
        }
    }

    private interface Chosen {
        void pick(String name);
    }

    // ------------------------------------------------------------------ small builders

    private static void heading(final LinearLayout form, final Context context, final int label) {
        final TextView heading = new TextView(context);
        heading.setText(label);
        heading.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        heading.setPadding(0, dp(context, 18), 0, 0);
        form.addView(heading);
    }

    private static MaterialButton outlined(final Context context, final int label) {
        final MaterialButton button = new MaterialButton(context, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label);
        return button;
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

    private interface Switched {
        void to(boolean on);
    }

    private static void toggle(final LinearLayout form, final Context context, final int label,
                               final boolean on, final Switched switched) {
        final MaterialSwitch toggle = new MaterialSwitch(context);
        toggle.setText(label);
        toggle.setChecked(on);
        toggle.setPadding(0, dp(context, 12), 0, 0);
        form.addView(toggle);
        toggle.setOnCheckedChangeListener((v, checked) -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            switched.to(checked);
        });
    }

    private interface Picked {
        void to(String value);
    }

    /** A row of buttons where exactly one is on, which is clearer than a dropdown of three. */
    private static void choice(final LinearLayout form, final Context context, final int label,
                               final String[] values, final String[] labels,
                               final String current, final Picked picked) {
        final TextView caption = new TextView(context);
        caption.setText(label);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        caption.setPadding(0, dp(context, 12), 0, 0);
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
        form.addView(group, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        group.addOnButtonCheckedListener((which, id, checked) -> {
            if (!checked) {
                return;
            }
            for (int i = 0; i < ids.length; i++) {
                if (ids[i] == id) {
                    which.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    picked.to(values[i]);
                    return;
                }
            }
        });
    }

    private interface Written {
        void now(String text);
    }

    /** A text watcher with only the one method anybody ever wants. */
    private static final class Watcher implements TextWatcher {
        private final Written written;

        Watcher(final Written written) {
            this.written = written;
        }

        @Override
        public void beforeTextChanged(final CharSequence s, final int a, final int b,
                                      final int c) {
        }

        @Override
        public void onTextChanged(final CharSequence s, final int a, final int b, final int c) {
        }

        @Override
        public void afterTextChanged(final Editable s) {
            written.now(s.toString());
        }
    }

    private static int dp(final Context context, final int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }
}
