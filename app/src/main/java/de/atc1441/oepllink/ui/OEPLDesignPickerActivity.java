package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.R;

import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.design.DesignSpec;
import de.atc1441.oepllink.design.DesignStore;
import de.atc1441.oepllink.oepl.OEPLCardPreview;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.service.UpdateScheduler;
import de.atc1441.oepllink.core.Notify;

/**
 * Picks what the display shows by showing it: every design is drawn with this display's own
 * data, at this display's own panel size and colours, and choosing one is a tap on the picture
 * rather than a guess from a list of names.
 * <p>
 * The screen is ordered the way it is used. The design that is on the panel right now comes
 * first, with a pencil beside it, because the commonest reason for opening this screen is to
 * change the thing that is already there. Then the designs on this phone, every one of them a
 * file that can be opened and rearranged - the pencil and the word beside the name say so,
 * which is what tells them apart from the app's own cards further down. Those are drawn in
 * code and can be chosen but not rewritten, so they come last and carry no pencil.
 * <p>
 * The cards are drawn on a background thread and handed to the list one at a time, so the screen
 * fills up as they come in rather than waiting for all of them - a QR code and a week grid take
 * noticeably longer than a clock.
 */
public class OEPLDesignPickerActivity extends BaseActivity {
    private static final Logger LOG = LoggerFactory.getLogger(OEPLDesignPickerActivity.class);

    /** One thing that can go on the panel: an app card, or a design file on this phone. */
    private static final class Entry {
        private final String id;
        private final String name;
        /** The design's own id when this one can be opened in the editor, else null. */
        @Nullable
        private final String designId;

        private Entry(final String id, final String name, @Nullable final String designId) {
            this.id = id;
            this.name = name;
            this.designId = designId;
        }

        private boolean editable() {
            return designId != null;
        }
    }

    /** A line of the screen as it is planned, before anything is drawn: a heading or a card. */
    private static final class Step {
        private final int heading;
        @Nullable
        private final Entry entry;
        /** TRUE in the editable group, FALSE among the app cards, null for what always shows. */
        @Nullable
        private final Boolean group;

        private Step(final int heading, @Nullable final Entry entry,
                     @Nullable final Boolean group) {
            this.heading = heading;
            this.entry = entry;
            this.group = group;
        }
    }

    /** How tall a preview may become, so a tall panel does not fill the screen on its own. */
    private static final float TALLEST_PREVIEW_DP = 300f;

    private OeplDisplay device;
    private LinearLayout list;
    private View progress;
    private volatile boolean stopped;
    /** Set while only the designs that can be edited are wanted. */
    private boolean editableOnly;
    /** Every card by what it sets, so one of them can be redrawn after it was edited. */
    private final Map<String, View> rows = new HashMap<>();
    /** The design just handed to the editor, so the way back can redraw it. */
    @Nullable
    private String edited;

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_oepl_design_picker);
        setScreenTitle(R.string.nav_design);

        device = display();
        if (device == null) {
            finish();
            return;
        }
        setTitle(R.string.pref_oepl_weather_pick_design_title);

        list = findViewById(R.id.oepl_design_list);
        progress = findViewById(R.id.oepl_design_progress);

        final MaterialButtonToggleGroup filter = findViewById(R.id.oepl_design_filter);
        filter.check(R.id.oepl_design_filter_all);
        filter.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) {
                return;
            }
            editableOnly = id == R.id.oepl_design_filter_editable;
            applyFilter();
        });

        final Thread thread = new Thread(this::renderAll, "oepl-design-previews");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        final String design = edited;
        edited = null;
        if (design != null) {
            redraw(design);
        }
    }

    @Override
    protected void onDestroy() {
        stopped = true;
        super.onDestroy();
    }

    private SharedPreferences prefs() {
        return App.getDeviceSpecificSharedPrefs(device.getAddress());
    }

    /** Draws every design with this display's data and posts them to the list as they finish. */
    private void renderAll() {
        final SharedPreferences prefs = prefs();
        final String current = OEPLPrefs.contentType(prefs);
        final Handler handler = new Handler(Looper.getMainLooper());
        final int[] panel = OEPLCardPreview.panelSize(prefs);

        for (final Step step : plan(current)) {
            if (stopped) {
                return;
            }
            if (step.entry == null) {
                handler.post(() -> heading(step.heading, step.group));
                continue;
            }
            final Entry entry = step.entry;
            Bitmap preview = null;
            try {
                preview = OEPLCardPreview.render(this, device, prefs, entry.id, panel[0],
                        panel[1], panel[2], getString(R.string.oepl_design_no_data));
            } catch (final Exception e) {
                LOG.warn("could not draw a preview of {}", entry.id, e);
            }
            final Bitmap drawn = preview;
            handler.post(() -> add(entry, drawn, entry.id.equals(current), step.group));
        }
        handler.post(() -> progress.setVisibility(View.GONE));
    }

    /**
     * The order the screen is built in: what is on the panel, then what can be edited, then
     * the app's own cards.
     * <p>
     * The one in use is drawn first on purpose - it is the slowest thing to wait for and the
     * likeliest thing to be wanted, so it is on screen before the rest has started.
     */
    private List<Step> plan(final String current) {
        final String[] ids = getResources().getStringArray(R.array.oepl_weather_content_values);
        final String[] names = getResources().getStringArray(R.array.oepl_weather_content);

        final List<Entry> own = new ArrayList<>();
        for (final DesignSpec design : DesignStore.all(this)) {
            own.add(new Entry(DesignStore.contentIdOf(design), design.name, design.id));
        }
        final List<Entry> cards = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            cards.add(new Entry(ids[i], i < names.length ? names[i] : ids[i], null));
        }

        Entry onPanel = null;
        for (final Entry entry : own) {
            if (entry.id.equals(current)) {
                onPanel = entry;
            }
        }
        for (final Entry entry : cards) {
            if (entry.id.equals(current)) {
                onPanel = entry;
            }
        }

        final List<Step> plan = new ArrayList<>();
        if (onPanel != null) {
            plan.add(new Step(R.string.oepl_design_now, null, null));
            plan.add(new Step(0, onPanel, null));
        }
        if (!own.isEmpty()) {
            plan.add(new Step(R.string.oepl_design_own, null, Boolean.TRUE));
            for (final Entry entry : own) {
                if (entry != onPanel) {
                    plan.add(new Step(0, entry, Boolean.TRUE));
                }
            }
        }
        plan.add(new Step(R.string.oepl_design_fixed, null, Boolean.FALSE));
        for (final Entry entry : cards) {
            if (entry != onPanel) {
                plan.add(new Step(0, entry, Boolean.FALSE));
            }
        }
        return plan;
    }

    /** A line of text between two groups of cards, so the person's own are not just more. */
    private void heading(final int text, @Nullable final Boolean group) {
        if (isFinishing() || list == null) {
            return;
        }
        final TextView title = new TextView(this);
        title.setText(text);
        title.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        title.setPadding(0, Math.round(getResources().getDisplayMetrics().density * 20f),
                0, 0);
        title.setTag(group);
        list.addView(title);
        show(title, group);
    }

    private void add(final Entry entry, @Nullable final Bitmap preview, final boolean current,
                     @Nullable final Boolean group) {
        if (isFinishing() || list == null) {
            return;
        }
        final View row = LayoutInflater.from(this)
                .inflate(R.layout.oepl_design_row, list, false);
        final TextView label = row.findViewById(R.id.oepl_design_name);
        final TextView mark = row.findViewById(R.id.oepl_design_current);
        final TextView badge = row.findViewById(R.id.oepl_design_badge);
        final MaterialButton edit = row.findViewById(R.id.oepl_design_edit);
        final ImageView image = row.findViewById(R.id.oepl_design_preview);

        label.setText(entry.name);
        mark.setVisibility(current ? View.VISIBLE : View.GONE);
        badge.setVisibility(entry.editable() ? View.VISIBLE : View.GONE);
        edit.setVisibility(entry.editable() ? View.VISIBLE : View.GONE);
        if (entry.editable()) {
            edit.setOnClickListener(v -> openEditor(entry.designId));
        }
        if (preview != null) {
            PanelImage.show(image, preview);
            shape(row, preview);
        } else {
            row.findViewById(R.id.oepl_design_frame).setVisibility(View.GONE);
        }
        if (current) {
            // the one in use is outlined rather than only labelled, so it is found at a glance
            final MaterialCardView card = row.findViewById(R.id.oepl_design_card);
            card.setStrokeWidth(Math.round(getResources().getDisplayMetrics().density * 2f));
            card.setStrokeColor(MaterialColors.getColor(card,
                    androidx.appcompat.R.attr.colorPrimary));
        }
        row.setOnClickListener(v -> choose(entry.id, entry.name));
        row.setTag(group);
        rows.put(entry.id, row);
        list.addView(row);
        show(row, group);
    }

    /** Opens the editor on this design, with this display as the panel it is drawn against. */
    private void openEditor(final String designId) {
        edited = designId;
        startActivity(new Intent(this, DesignEditorActivity.class)
                .putExtra(DesignEditorActivity.EXTRA_DESIGN, designId)
                .putExtra(EXTRA_ADDRESS, device.getAddress()));
    }

    /**
     * Draws one card again after it was edited, and sends it out when it is the one in use.
     * <p>
     * Sending is safe to do every time: a push whose picture has not changed is dropped by its
     * checksum, so coming back from the editor without having changed anything costs nothing,
     * and coming back from having moved something puts it on the panel without a second trip.
     */
    private void redraw(final String designId) {
        final String content = DesignStore.PREFIX + designId;
        final View row = rows.get(content);
        final DesignSpec design = DesignStore.byId(this, designId);
        if (row == null || design == null) {
            return;
        }
        ((TextView) row.findViewById(R.id.oepl_design_name)).setText(design.name);
        final SharedPreferences prefs = prefs();
        final int[] panel = OEPLCardPreview.panelSize(prefs);
        final Handler handler = new Handler(Looper.getMainLooper());
        final Thread thread = new Thread(() -> {
            Bitmap preview = null;
            try {
                preview = OEPLCardPreview.render(this, device, prefs, content, panel[0],
                        panel[1], panel[2], getString(R.string.oepl_design_no_data));
            } catch (final Exception e) {
                LOG.warn("could not draw a preview of {}", content, e);
            }
            final Bitmap drawn = preview;
            handler.post(() -> {
                if (isFinishing() || drawn == null) {
                    return;
                }
                final ImageView image = row.findViewById(R.id.oepl_design_preview);
                row.findViewById(R.id.oepl_design_frame).setVisibility(View.VISIBLE);
                PanelImage.show(image, drawn);
                shape(row, drawn);
            });
        }, "oepl-design-redraw");
        thread.setDaemon(true);
        thread.start();

        if (content.equals(OEPLPrefs.contentType(prefs))) {
            UpdateScheduler.requestUpdateNow(this, device);
        }
    }

    /**
     * Gives the frame around a preview the panel's own shape.
     * <p>
     * The picture used to sit centred in a box as wide as the card, which meant a tall panel
     * was drawn inside a white rectangle far wider than the panel is. On a screen whose one
     * job is to say what the panel will look like, that white is a lie: it reads as part of
     * the picture. The frame is now exactly as large as the panel allows - the width of the
     * card, or less when the panel is tall enough to run into the height limit - so the white
     * is the panel and nothing else, and the shapes of 296x128 and 152x200 differ at a glance.
     */
    private void shape(final View row, final Bitmap panel) {
        final View frame = row.findViewById(R.id.oepl_design_frame);
        final int pw = panel.getWidth();
        final int ph = panel.getHeight();
        if (pw <= 0 || ph <= 0) {
            return;
        }
        frame.post(() -> {
            final ViewGroup parent = (ViewGroup) frame.getParent();
            final ViewGroup.MarginLayoutParams lp =
                    (ViewGroup.MarginLayoutParams) frame.getLayoutParams();
            final int room = parent.getWidth() - parent.getPaddingLeft()
                    - parent.getPaddingRight() - lp.leftMargin - lp.rightMargin;
            if (room <= 0) {
                return;
            }
            final float tallest = TALLEST_PREVIEW_DP
                    * getResources().getDisplayMetrics().density;
            final float scale = Math.min(room / (float) pw, tallest / ph);
            lp.width = Math.max(1, Math.round(pw * scale));
            lp.height = Math.max(1, Math.round(ph * scale));
            frame.setLayoutParams(lp);
        });
    }

    /** Hides or shows one line for the filter at the top. */
    private void show(final View view, @Nullable final Boolean group) {
        view.setVisibility(editableOnly && Boolean.FALSE.equals(group)
                ? View.GONE : View.VISIBLE);
    }

    private void applyFilter() {
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.getChildCount(); i++) {
            final View child = list.getChildAt(i);
            final Object tag = child.getTag();
            show(child, tag instanceof Boolean ? (Boolean) tag : null);
        }
    }

    /** Stores the choice and asks for it to go onto the panel straight away. */
    private void choose(final String id, final String name) {
        prefs().edit().putString(OEPLPrefs.PREF_CONTENT, id).apply();
        // the picture on the panel is now the wrong one, so do not wait for the next timer
        UpdateScheduler.requestUpdateNow(this, device);
        Notify.toast(getString(R.string.oepl_design_chosen, name), 2500, Notify.INFO);
        finish();
    }
}
