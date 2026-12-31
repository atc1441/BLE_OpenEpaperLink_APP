package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.design.DesignBrief;
import de.atc1441.oepllink.design.DesignCard;
import de.atc1441.oepllink.design.DesignData;
import de.atc1441.oepllink.design.DesignSpec;
import de.atc1441.oepllink.design.DesignStore;
import de.atc1441.oepllink.design.DesignVariables;
import de.atc1441.oepllink.oepl.OEPLCardPreview;
import de.atc1441.oepllink.oepl.OEPLPrefs;

/**
 * Writing one design.
 * <p>
 * The preview is the point of the screen: every change is drawn straight away, against the real
 * panel with the real data, through the same quantiser the display uses. Designing for e-paper
 * without that is guessing - a layout that looks balanced on a phone can be unreadable on a
 * three colour panel, and the only way to know is to see it in those three colours.
 */
public class DesignEditorActivity extends BaseActivity {
    public static final String EXTRA_DESIGN = "design";

    private DesignSpec design = new DesignSpec();
    /** Which of the design's two arrangements is on the bench: the tall one, or the wide one. */
    private boolean tall;
    private LinearLayout elements;
    private DesignCanvasView preview;
    private TextInputEditText name;

    @Override
    protected boolean upIsBack() {
        return true;
    }

    @Override
    protected boolean contentIsAColumn() {
        // This one uses the width: lying down the panel is beside its elements, not above
        // them, so holding it to a column would throw away the room that arrangement needs.
        return false;
    }

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_design_editor);

        final DesignSpec stored = DesignStore.byId(this,
                getIntent().getStringExtra(EXTRA_DESIGN));
        if (stored != null) {
            design = stored;
        }
        setTitle(design.name.isEmpty() ? getString(R.string.editor_unnamed) : design.name);
        fetchWhatItShows();

        elements = findViewById(R.id.editor_elements);
        preview = findViewById(R.id.editor_preview);
        preview.setListener(new DesignCanvasView.Listener() {
            @Override
            public void onSelected(final int index) {
                // the list follows the finger, so the row being edited is the box being held
                highlight(index);
            }

            @Override
            public void onChanged(final int index) {
                // the outline moved while the finger was down; now the card itself is redrawn
                drawPreview();
                fillList();
                save();
                // and the row of the element that was just moved is brought into view, so
                // the next thing to do with it - its text, its size, its colour - is in
                // front of the person rather than somewhere further down the page
                revealRow(index);
            }
        });
        name = findViewById(R.id.editor_name);
        name.setText(design.name);
        name.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(final CharSequence s, final int a, final int b,
                                          final int c) {
            }

            @Override
            public void onTextChanged(final CharSequence s, final int a, final int b,
                                      final int c) {
            }

            @Override
            public void afterTextChanged(final Editable s) {
                design.name = s.toString();
            }
        });

        final MaterialSwitch fullBleed = findViewById(R.id.editor_full_bleed);
        fullBleed.setChecked(design.fullBleed);
        fullBleed.setOnCheckedChangeListener((v, checked) -> {
            design.fullBleed = checked;
            refresh();
        });

        // The side the panel in front of us would use, so opening a design shows what that
        // display gets rather than whichever side happens to be first in the file.
        tall = startingSide();
        final MaterialButtonToggleGroup side = findViewById(R.id.editor_side);
        side.check(tall ? R.id.editor_side_tall : R.id.editor_side_wide);
        side.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) {
                return;
            }
            switchTo(id == R.id.editor_side_tall);
        });

        findViewById(R.id.editor_add).setOnClickListener(v -> addElement());
        findViewById(R.id.editor_json).setOnClickListener(v -> editJson());
        findViewById(R.id.editor_use).setOnClickListener(v -> use());
        findViewById(R.id.editor_share).setOnClickListener(v -> share());
        refresh();
    }

    @Override
    protected void onPause() {
        save();
        super.onPause();
    }

    private void save() {
        if (design.name.trim().isEmpty()) {
            design.name = getString(R.string.editor_unnamed);
        }
        DesignStore.save(this, design);
    }

    // ------------------------------------------------------------------ the screen

    private void refresh() {
        drawPreview();
        fillList();
    }

    /**
     * Fetches whatever this design draws on - headlines, prices, polls, pollen - and draws the
     * preview again once it is in.
     * <p>
     * Only the sources this one design names, and only when it names any: somebody editing a
     * weather card should not have the phone go out and download a poll archive. These caches
     * are the app's and live only as long as it does, so without this the preview of a news
     * design was an empty box the first time it was opened after a restart.
     */
    private void fetchWhatItShows() {
        final OeplDisplay panel = displayOrFirst();
        final android.content.SharedPreferences source = SamplePanel.prefsOf(this, panel);
        final DesignSpec shown = design;
        new Thread(() -> {
            if (de.atc1441.oepllink.oepl.OEPLContentSync.freshenFor(
                    java.util.Collections.singletonList(shown), source, 15000L)) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        drawPreview();
                    }
                });
            }
        }, "oepl-editor-content").start();
    }

    /** The arrangement being worked on. */
    private List<DesignSpec.Element> list() {
        return design.side(tall);
    }

    /** The side the display this is being previewed against would ask for. */
    private boolean startingSide() {
        final OeplDisplay display = displayOrFirst();
        final int[] panel = OEPLCardPreview.panelSize(SamplePanel.prefsOf(this, display));
        final boolean panelIsTall = panel[1] > panel[0];
        // and if that side is empty, the one that actually has something in it
        return panelIsTall && design.has(true) || panelIsTall && !design.has(false);
    }

    /**
     * Moves to the other arrangement, offering to start it from the one in hand.
     * <p>
     * Starting from a copy rather than from nothing, because the two sides of a design are the
     * same design: the same bar, the same variables, the same idea, laid out for a panel that
     * is the other way round. Moving six boxes is a minute; typing them again is why nobody
     * would make the second side at all.
     */
    private void switchTo(final boolean wanted) {
        if (wanted == tall) {
            return;
        }
        if (!design.has(wanted) && design.has(!wanted)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(wanted ? R.string.editor_side_tall_empty
                            : R.string.editor_side_wide_empty)
                    .setMessage(R.string.editor_side_copy_body)
                    .setPositiveButton(R.string.editor_side_copy, (d, w) -> {
                        design.copyAcross(!wanted);
                        settle(wanted);
                    })
                    .setNegativeButton(R.string.editor_side_blank, (d, w) -> settle(wanted))
                    .setNeutralButton(android.R.string.cancel, (d, w) ->
                            ((MaterialButtonToggleGroup) findViewById(R.id.editor_side))
                                    .check(tall ? R.id.editor_side_tall
                                            : R.id.editor_side_wide))
                    .setOnCancelListener(d ->
                            ((MaterialButtonToggleGroup) findViewById(R.id.editor_side))
                                    .check(tall ? R.id.editor_side_tall
                                            : R.id.editor_side_wide))
                    .show();
            return;
        }
        settle(wanted);
    }

    private void settle(final boolean wanted) {
        tall = wanted;
        preview.select(-1);
        refresh();
        save();
    }

    /** Marks the row of the element that is being held, without redrawing the card. */
    private void highlight(final int index) {
        for (int i = 0; i < elements.getChildCount(); i++) {
            elements.getChildAt(i).setActivated(i == index);
        }
    }

    /**
     * Scrolls the element that was just moved into view, and no further than it has to.
     * <p>
     * Only when its row is off the screen: a drag that ends with the row already visible
     * leaves the page exactly where it was, because a page that jumps after every small
     * move is worse than one that never moves at all. Nothing is scrolled while the finger
     * is down either - the canvas would slide out from under it mid drag.
     */
    private void revealRow(final int index) {
        if (index < 0 || index >= elements.getChildCount()) {
            return;
        }
        final View row = elements.getChildAt(index);
        final androidx.core.widget.NestedScrollView scroll = findViewById(R.id.editor_scroll);
        if (scroll == null) {
            return;
        }
        row.post(() -> {
            final int pad = Math.round(getResources().getDisplayMetrics().density * 12f);
            final int top = elements.getTop() + row.getTop();
            final int bottom = top + row.getHeight();
            final int seenFrom = scroll.getScrollY();
            final int seenTo = seenFrom + scroll.getHeight();
            if (top >= seenFrom && bottom <= seenTo) {
                return;
            }
            final int to = bottom > seenTo
                    ? bottom - scroll.getHeight() + pad
                    : top - pad;
            scroll.smoothScrollTo(0, Math.max(0, to));
        });
    }

    private void fillList() {
        elements.removeAllViews();
        final LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < list().size(); i++) {
            final int at = i;
            final DesignSpec.Element element = list().get(i);
            final View row = inflater.inflate(R.layout.item_design_element, elements, false);
            ((TextView) row.findViewById(R.id.element_title)).setText(titleOf(element));
            ((TextView) row.findViewById(R.id.element_detail)).setText(detailOf(element));
            row.findViewById(R.id.element_open).setOnClickListener(v -> {
                preview.select(at);
                editElement(at);
            });
            row.setOnClickListener(v -> {
                preview.select(at);
                editElement(at);
            });
            row.setActivated(at == preview.selected());
            row.findViewById(R.id.element_up).setOnClickListener(v -> move(at, -1));
            row.findViewById(R.id.element_down).setOnClickListener(v -> move(at, 1));
            row.findViewById(R.id.element_copy).setOnClickListener(v -> duplicate(at));
            row.findViewById(R.id.element_delete).setOnClickListener(v -> {
                list().remove(at);
                refresh();
            });
            elements.addView(row);
        }
    }

    /**
     * The same element again, just below the one it came from and nudged off it.
     * <p>
     * Most of what a design is made of comes in sets - three days, five rows of readings, two
     * halves of a footer - and every one of them was built by adding an empty element and
     * typing the whole of it again. The copy lands offset rather than exactly on top, because
     * an element that is perfectly behind another one looks like nothing happened.
     */
    private void duplicate(final int at) {
        if (at < 0 || at >= list().size()) {
            return;
        }
        final DesignSpec.Element copy = list().get(at).copy();
        copy.x = Math.min(copy.x + 2f, Math.max(0f, 100f - copy.w));
        copy.y = Math.min(copy.y + 2f, Math.max(0f, 100f - copy.h));
        list().add(at + 1, copy);
        preview.select(at + 1);
        refresh();
        save();
    }

    private void move(final int at, final int by) {
        final int to = at + by;
        if (to < 0 || to >= list().size()) {
            return;
        }
        // The order is the order they are drawn in, so moving one is not cosmetic: a box that
        // sits behind a line of text has to come before it.
        final DesignSpec.Element element = list().remove(at);
        list().add(to, element);
        refresh();
    }

    private void drawPreview() {
        final OeplDisplay display = displayOrFirst();
        final SharedPreferences prefs = SamplePanel.prefsOf(this, display);
        final int[] panel = OEPLCardPreview.panelSize(prefs);
        // The side being worked on decides the shape of the preview, not the display: a tall
        // arrangement has to be seen on a tall panel even while the tag in the room is wide.
        int w = panel[0];
        int h = panel[1];
        if (tall != h > w) {
            final int turned = w;
            w = h;
            h = turned;
        }
        ((TextView) findViewById(R.id.editor_panel)).setText(getString(R.string.editor_panel,
                display.getAliasOrName(), w, h, panel[2]));
        try {
            final DesignData data = new DesignData(this, display, prefs);
            data.panelWidth = w;
            data.panelHeight = h;
            data.panelColors = panel[2];
            final Bitmap card = OEPLCardPreview.render(this, display, prefs,
                    new DesignCard(design, data), w, h, panel[2], null);
            preview.show(design, card, tall);
        } catch (final Exception e) {
            Notify.toast(e.getClass().getSimpleName(), 2500, Notify.WARN);
        }
    }

    /**
     * The panel this design is being drawn against: the display this screen was opened from,
     * any display at all, or - with nothing paired yet - the stand-in, so that the editor
     * works on the day the app is installed rather than only after the first tag arrives.
     */
    private OeplDisplay displayOrFirst() {
        final OeplDisplay own = display();
        if (own != null) {
            return own;
        }
        final List<OeplDisplay> all = de.atc1441.oepllink.core.Displays.all();
        return all.isEmpty() ? SamplePanel.display(this) : all.get(0);
    }

    private String titleOf(final DesignSpec.Element element) {
        return DesignKinds.name(this, element.type);
    }

    private String detailOf(final DesignSpec.Element element) {
        final String where = String.format(Locale.ROOT, "%.0f,%.0f  %.0f×%.0f %%",
                element.x, element.y, element.w, element.h);
        if (!element.text.isEmpty()) {
            return element.text + "   ·   " + where;
        }
        if (!element.icon.isEmpty()) {
            return element.icon + "   ·   " + where;
        }
        if (!element.source.isEmpty()) {
            return element.source + " ×" + element.rows + "   ·   " + where;
        }
        return where;
    }

    // ------------------------------------------------------------------ editing

    /**
     * What may be added, each with the line that says what it is for.
     * <p>
     * A column of bare words - "Fläche", "Linie", "Balken" - is a list somebody has to try
     * their way through. Fourteen kinds is too many for that, so each one says in a line what
     * it draws and where it gets it from, and arrives placed and filled in rather than as an
     * empty box in the corner.
     */
    private void addElement() {
        final String[] types = DesignKinds.all();
        final List<java.util.Map<String, String>> rows = new java.util.ArrayList<>();
        for (final String type : types) {
            final java.util.Map<String, String> row = new java.util.HashMap<>();
            row.put("name", DesignKinds.name(this, type));
            row.put("about", DesignKinds.about(this, type));
            rows.add(row);
        }
        final android.widget.SimpleAdapter adapter = new android.widget.SimpleAdapter(this,
                rows, android.R.layout.simple_list_item_2,
                new String[]{"name", "about"},
                new int[]{android.R.id.text1, android.R.id.text2});
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.editor_kind)
                .setAdapter(adapter, (dialog, which) -> {
                    final DesignSpec.Element element = DesignKinds.starter(types[which]);
                    list().add(element);
                    refresh();
                    editElement(list().size() - 1);
                })
                .show();
    }

    private void editElement(final int at) {
        if (at < 0 || at >= list().size()) {
            return;
        }
        preview.select(at);
        highlight(at);
        DesignElementSheet.show(this, list().get(at), displayOrFirst(),
                new DesignElementSheet.Done() {
                    @Override
                    public void changed() {
                        refresh();
                        save();
                    }

                    @Override
                    public void nudged() {
                        // The outline follows the slider on the instant, because drawing a
                        // rectangle costs nothing. The card behind it is a whole render -
                        // weather, calendar, clock, then the quantiser - so it comes a moment
                        // later and only once the dialling has paused.
                        preview.invalidate();
                        liveDraw();
                    }
                });
    }

    /**
     * Redraws the card a breath after the last step of a slider.
     * <p>
     * Sixty renders a second while a thumb runs along a slider would stutter on exactly the
     * panels that matter most, the large ones. A tenth of a second after the thumb stops is
     * soon enough to feel immediate and long enough that a run of thirty steps is one render
     * rather than thirty.
     */
    private void liveDraw() {
        preview.removeCallbacks(redraw);
        preview.postDelayed(redraw, 110L);
    }

    private final Runnable redraw = this::drawPreview;

    /**
     * The design as JSON, to read, to change by hand, or to replace with one that arrived from
     * somewhere else. This is the other half of the handoff: the brief goes out of the app as
     * text, and what comes back comes in here.
     */
    private void editJson() {
        jsonScreen.launch(new Intent(this, DesignJsonActivity.class)
                .putExtra(DesignJsonActivity.EXTRA_JSON, design.toPrettyJson()));
    }

    /**
     * What comes back from the JSON screen. It only ever hands back something that reads, so
     * there is nothing to check here beyond keeping the design's own identity: however
     * thoroughly it was rewritten, it is still the design this editor was opened on.
     */
    private final androidx.activity.result.ActivityResultLauncher<Intent> jsonScreen =
            registerForActivityResult(
                    new androidx.activity.result.contract.ActivityResultContracts
                            .StartActivityForResult(), result -> {
                        if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                            return;
                        }
                        final de.atc1441.oepllink.design.DesignJson.Reading read =
                                de.atc1441.oepllink.design.DesignJson.read(this,
                                        result.getData().getStringExtra(
                                                DesignJsonActivity.EXTRA_JSON));
                        if (!read.ok()) {
                            return;
                        }
                        final String id = design.id;
                        design = read.designs.get(0);
                        design.id = id;
                        name.setText(design.name);
                        refresh();
                    });

    private void use() {
        save();
        final OeplDisplay display = displayOrFirst();
        // The stand-in is a drawing board, not a display: there is nothing to send to.
        if (SamplePanel.is(display)) {
            Notify.toast(getString(R.string.designs_no_display), 3000, Notify.WARN);
            return;
        }
        App.getDeviceSpecificSharedPrefs(display.getAddress()).edit()
                .putString(OEPLPrefs.PREF_CONTENT, DesignStore.contentIdOf(design))
                .apply();
        de.atc1441.oepllink.ble.TagSession.settingChanged(getApplicationContext(), display,
                OEPLPrefs.PREF_CONTENT);
        Notify.toast(getString(R.string.designs_used, design.name), 2500, Notify.INFO);
        DesignNeedsNotice.tell(this, display, DesignStore.contentIdOf(design), design.name);
    }

    private void share() {
        save();
        final OeplDisplay display = displayOrFirst();
        final String[] choices = {getString(R.string.designs_export),
                getString(R.string.designs_brief)};
        new MaterialAlertDialogBuilder(this)
                .setItems(choices, (dialog, which) -> {
                    if (which == 0) {
                        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                                .setType("application/json")
                                .putExtra(Intent.EXTRA_SUBJECT,
                                        design.name + ".oepldesign.json")
                                .putExtra(Intent.EXTRA_TEXT, design.toPrettyJson()),
                                getString(R.string.designs_export)));
                    } else {
                        final SharedPreferences prefs = SamplePanel.prefsOf(this, display);
                        final int[] panel = OEPLCardPreview.panelSize(prefs);
                        final DesignData data = new DesignData(this, display, prefs);
                        data.panelWidth = panel[0];
                        data.panelHeight = panel[1];
                        data.panelColors = panel[2];
                        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_SUBJECT, getString(
                                        R.string.brief_shared, display.getAliasOrName()))
                                .putExtra(Intent.EXTRA_TEXT,
                                        DesignBrief.compose(this, data, design)),
                                getString(R.string.designs_brief)));
                    }
                })
                .show();
    }
}
