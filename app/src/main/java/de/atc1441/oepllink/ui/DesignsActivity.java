package de.atc1441.oepllink.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.design.DesignBrief;
import de.atc1441.oepllink.design.DesignCard;
import de.atc1441.oepllink.design.DesignData;
import de.atc1441.oepllink.design.DesignSpec;
import de.atc1441.oepllink.design.DesignSamples;
import de.atc1441.oepllink.design.DesignJson;
import de.atc1441.oepllink.design.DesignStore;
import de.atc1441.oepllink.oepl.OEPLCardPreview;
import de.atc1441.oepllink.oepl.OEPLPrefs;

/**
 * The designs on this phone.
 * <p>
 * A design is a file, and this screen treats it as one: it can be written here, taken away,
 * handed to something that composes it, and brought back. Each is previewed against the display
 * this screen was opened from, because a design is only ever right or wrong for a particular
 * panel - and that is also the panel the brief is written for.
 */
public class DesignsActivity extends BaseActivity {

    private LinearLayout list;
    private View empty;

    private final ActivityResultLauncher<String[]> open = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::imported);

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_designs);
        setScreenTitle(R.string.nav_designs);

        list = findViewById(R.id.designs_list);
        empty = findViewById(R.id.designs_empty);

        findViewById(R.id.designs_new).setOnClickListener(v -> edit(starter()));
        findViewById(R.id.designs_import).setOnClickListener(v -> {
            try {
                open.launch(new String[]{"*/*"});
            } catch (final Exception e) {
                Notify.toast(getString(R.string.oepl_image_no_picker), 3000, Notify.ERROR);
            }
        });
        findViewById(R.id.designs_paste).setOnClickListener(v -> paste());
        findViewById(R.id.designs_brief).setOnClickListener(v -> shareBrief(null));
    }

    /**
     * Puts the app's own designs back on the shelf.
     * <p>
     * They are written once, the first time a build offers them, and from that moment they
     * belong to whoever has the phone - which is the point, but it also means a shelf that has
     * been cleared out, or an example that has been taken apart to see how it works, stays
     * that way. This is the way back, and it only touches the samples: anything written here
     * keeps its own name and is left alone.
     */
    @Override
    public boolean onCreateOptionsMenu(final android.view.Menu menu) {
        final android.view.MenuItem restore = menu.add(R.string.designs_restore);
        restore.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_NEVER);
        restore.setOnMenuItemClickListener(item -> {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.designs_restore)
                    .setMessage(getString(R.string.designs_restore_confirm,
                            DesignSamples.count()))
                    .setPositiveButton(R.string.action_ok, (d, w) -> {
                        final int count = DesignSamples.installAgain(this);
                        Notify.toast(getString(R.string.designs_restored, count), 3000,
                                Notify.INFO);
                        fill();
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
            return true;
        });
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        fill();
        fetchWhatTheyShow();
    }

    /**
     * Fetches the headlines, prices, polls and pollen that the designs on the shelf draw on,
     * and draws the shelf again when they are in.
     * <p>
     * Unlike the forecast, which is kept in the display's own settings and so survives the app
     * being closed, these live in memory for as long as the app does. Without this the shelf
     * came up with empty news panels until something had been pushed to a tag, which is the
     * wrong way round: the shelf is where somebody decides whether a design is worth pushing.
     */
    private void fetchWhatTheyShow() {
        final List<DesignSpec> designs = DesignStore.all(this);
        if (designs.isEmpty()) {
            return;
        }
        final OeplDisplay display = displayOrFirst();
        final android.content.SharedPreferences prefs = SamplePanel.prefsOf(this, display);
        new Thread(() -> {
            final boolean anything = de.atc1441.oepllink.oepl.OEPLContentSync.freshenFor(
                    designs, prefs, 15000L);
            if (anything) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        fill();
                    }
                });
            }
        }, "oepl-designs-content").start();
    }

    // ------------------------------------------------------------------ the list

    private void fill() {
        list.removeAllViews();
        final List<DesignSpec> designs = DesignStore.all(this);
        empty.setVisibility(designs.isEmpty() ? View.VISIBLE : View.GONE);
        final LayoutInflater inflater = LayoutInflater.from(this);
        for (final DesignSpec design : designs) {
            final View row = inflater.inflate(R.layout.item_design, list, false);
            ((TextView) row.findViewById(R.id.design_name)).setText(
                    design.name.isEmpty() ? getString(R.string.editor_unnamed) : design.name);
            ((TextView) row.findViewById(R.id.design_detail)).setText(
                    detailOf(design));
            final ImageView preview = row.findViewById(R.id.design_preview);
            final Bitmap card = render(design);
            final View frame = row.findViewById(R.id.design_frame);
            if (card != null) {
                PanelImage.show(preview, card);
                PanelImage.shape(frame, card);
            } else {
                frame.setVisibility(View.GONE);
            }
            row.setOnClickListener(v -> edit(design));
            row.findViewById(R.id.design_more).setOnClickListener(
                    v -> more(v, design));
            list.addView(row);
        }
    }

    /** How many elements it has, and which displays are showing it. */
    private String detailOf(final DesignSpec design) {
        // the arrangement the panel underneath actually gets, which is the one being shown
        final StringBuilder out = new StringBuilder(
                getResources().getQuantityString(R.plurals.json_elements,
                        shownSide(design).size(), shownSide(design).size()));
        for (final OeplDisplay display : de.atc1441.oepllink.core.Displays.all()) {
            final String content = OEPLPrefs.contentType(
                    App.getDeviceSpecificSharedPrefs(display.getAddress()));
            if (DesignStore.contentIdOf(design).equals(content)) {
                out.append(" · ").append(getString(R.string.designs_in_use,
                        display.getAliasOrName()));
            }
        }
        return out.toString();
    }

    /** The design drawn against this screen's display, through the quantiser the panel has. */
    @Nullable
    private Bitmap render(final DesignSpec design) {
        final OeplDisplay display = displayOrFirst();
        try {
            final android.content.SharedPreferences prefs = SamplePanel.prefsOf(this, display);
            final int[] panel = OEPLCardPreview.panelSize(prefs);
            return OEPLCardPreview.render(this, display, prefs,
                    new DesignCard(design, new DesignData(this, display, prefs)),
                    panel[0], panel[1], panel[2], null);
        } catch (final Exception e) {
            return null;
        }
    }

    /**
     * The panel these designs are drawn against: the display this screen was opened from, any
     * display at all, or the stand-in while nothing is paired - without it this list had no
     * pictures on it, which is no way to choose a design.
     */
    private OeplDisplay displayOrFirst() {
        final OeplDisplay own = display();
        if (own != null) {
            return own;
        }
        final List<OeplDisplay> all = de.atc1441.oepllink.core.Displays.all();
        return all.isEmpty() ? SamplePanel.display(this) : all.get(0);
    }

    private void more(final View anchor, final DesignSpec design) {
        final PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(R.string.designs_use).setOnMenuItemClickListener(item -> {
            use(design);
            return true;
        });
        menu.getMenu().add(R.string.designs_duplicate).setOnMenuItemClickListener(item -> {
            final DesignSpec copy = design.copy();
            copy.name = design.name + " ·";
            copy.id = DesignSpec.slug(copy.name);
            DesignStore.save(this, copy);
            fill();
            return true;
        });
        menu.getMenu().add(R.string.designs_export).setOnMenuItemClickListener(item -> {
            share(design);
            return true;
        });
        menu.getMenu().add(R.string.designs_brief).setOnMenuItemClickListener(item -> {
            shareBrief(design);
            return true;
        });
        menu.getMenu().add(R.string.designs_delete).setOnMenuItemClickListener(item -> {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.designs_delete_ask, design.name))
                    .setMessage(R.string.designs_delete_body)
                    .setPositiveButton(R.string.designs_delete, (d, w) -> {
                        DesignStore.delete(this, design.id);
                        Notify.toast(getString(R.string.designs_deleted, design.name),
                                2500, Notify.INFO);
                        fill();
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
            return true;
        });
        menu.show();
    }

    // ------------------------------------------------------------------ what can be done

    private void edit(final DesignSpec design) {
        DesignStore.save(this, design);
        final Intent intent = new Intent(this, DesignEditorActivity.class)
                .putExtra(DesignEditorActivity.EXTRA_DESIGN, design.id);
        final OeplDisplay display = displayOrFirst();
        // The stand-in is not handed on: the editor works that out for itself, and an
        // address nothing answers to has no business travelling in an intent.
        if (!SamplePanel.is(display)) {
            intent.putExtra(EXTRA_ADDRESS, display.getAddress());
        }
        startActivity(intent);
    }

    private void use(final DesignSpec design) {
        final OeplDisplay display = displayOrFirst();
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
        // and what it will not be able to draw yet, which is worth a word here rather than a
        // hole on the panel
        DesignNeedsNotice.tell(this, display, DesignStore.contentIdOf(design), design.name);
        fill();
    }

    private void share(final DesignSpec design) {
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                .setType("application/json")
                .putExtra(Intent.EXTRA_SUBJECT, design.name + ".oepldesign.json")
                .putExtra(Intent.EXTRA_TEXT, design.toPrettyJson()),
                getString(R.string.designs_export)));
    }

    /**
     * Hands over everything needed to write a design for this panel. Shared as text rather than
     * as a file, because where it is going is a chat window.
     */
    private void shareBrief(@Nullable final DesignSpec design) {
        final OeplDisplay display = displayOrFirst();
        final DesignData data = DesignData.of(this, display);
        final int[] panel = OEPLCardPreview.panelSize(SamplePanel.prefsOf(this, display));
        data.panelWidth = panel[0];
        data.panelHeight = panel[1];
        data.panelColors = panel[2];
        final String brief = DesignBrief.compose(this, data, design);
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT,
                        getString(R.string.brief_shared, display.getAliasOrName()))
                .putExtra(Intent.EXTRA_TEXT, brief),
                getString(R.string.designs_brief)));
    }

    private void imported(@Nullable final Uri uri) {
        if (uri == null) {
            return;
        }
        final List<DesignSpec> taken = DesignStore.importFrom(this, uri);
        Notify.toast(taken.isEmpty() ? getString(R.string.designs_not_a_design)
                : getString(R.string.designs_imported, taken.size()), 3000,
                taken.isEmpty() ? Notify.WARN : Notify.INFO);
        fill();
    }

    /**
     * Takes a design off the clipboard, and when it will not go in, says why.
     * <p>
     * This is the way most designs arrive: written somewhere else, copied, pasted here. What
     * lands on the clipboard is hardly ever a bare file, so the reading is a forgiving one -
     * and when it still fails, the text goes to the screen where it can be looked at and
     * mended, rather than being refused with "that is not a design".
     */
    private void paste() {
        final ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        final ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            Notify.toast(getString(R.string.designs_nothing_pasted), 2500, Notify.WARN);
            return;
        }
        final CharSequence text = clip.getItemAt(0).coerceToText(this);
        final String raw = text == null ? "" : text.toString();
        final DesignJson.Reading read = DesignJson.read(this, raw);
        if (read.ok()) {
            for (final DesignSpec design : read.designs) {
                DesignStore.save(this, design);
            }
            Notify.toast(getString(R.string.designs_imported, read.designs.size()), 3000,
                    Notify.INFO);
            fill();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.designs_paste)
                .setMessage(DesignJson.summary(this, read))
                .setPositiveButton(R.string.editor_json, (dialog, which) ->
                        jsonScreen.launch(new Intent(this, DesignJsonActivity.class)
                                .putExtra(DesignJsonActivity.EXTRA_JSON, raw)))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** A design mended on the JSON screen lands on the shelf like any other. */
    private final ActivityResultLauncher<Intent> jsonScreen = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                    fill();
                    return;
                }
                final DesignJson.Reading read = DesignJson.read(this,
                        result.getData().getStringExtra(DesignJsonActivity.EXTRA_JSON));
                for (final DesignSpec design : read.designs) {
                    DesignStore.save(this, design);
                }
                if (read.ok()) {
                    Notify.toast(getString(R.string.designs_imported, read.designs.size()),
                            3000, Notify.INFO);
                }
                fill();
            });

    /** The elements of the side the display this screen previews against would use. */
    private java.util.List<DesignSpec.Element> shownSide(final DesignSpec design) {
        final int[] panel = de.atc1441.oepllink.oepl.OEPLCardPreview.panelSize(
                SamplePanel.prefsOf(this, displayOrFirst()));
        return design.forPanel(panel[0], panel[1]);
    }

    /**
     * What a new design starts as: a heading bar and the one figure most of these panels are
     * hung for, laid out both ways round. An empty canvas is a worse starting point than
     * something that already works - and a design with only one side is one that falls apart
     * the first time it lands on a panel the other way up.
     */
    private DesignSpec starter() {
        final DesignSpec design = new DesignSpec();
        design.name = getString(R.string.designs_new);
        design.id = DesignSpec.slug(design.name);

        final DesignSpec.Element bar = new DesignSpec.Element();
        bar.type = DesignSpec.Element.Type.BOX;
        bar.x = 0; bar.y = 0; bar.w = 100; bar.h = 22;
        bar.color = "ink";
        design.elements.add(bar);

        final DesignSpec.Element place = new DesignSpec.Element();
        place.type = DesignSpec.Element.Type.TEXT;
        place.text = "{{weather.place}}";
        place.x = 3; place.y = 2; place.w = 60; place.h = 18;
        place.color = "paper";
        place.valign = "middle";
        place.bold = true;
        design.elements.add(place);

        final DesignSpec.Element clock = new DesignSpec.Element();
        clock.type = DesignSpec.Element.Type.TEXT;
        clock.text = "{{now.time}}";
        clock.x = 60; clock.y = 2; clock.w = 37; clock.h = 18;
        clock.color = "paper";
        clock.align = "right";
        clock.valign = "middle";
        design.elements.add(clock);

        final DesignSpec.Element temperature = new DesignSpec.Element();
        temperature.type = DesignSpec.Element.Type.TEXT;
        temperature.text = "{{weather.temp}}";
        temperature.x = 3; temperature.y = 26; temperature.w = 62; temperature.h = 56;
        temperature.valign = "middle";
        temperature.bold = true;
        design.elements.add(temperature);

        final DesignSpec.Element icon = new DesignSpec.Element();
        icon.type = DesignSpec.Element.Type.WEATHER_ICON;
        icon.x = 66; icon.y = 26; icon.w = 32; icon.h = 50;
        design.elements.add(icon);

        final DesignSpec.Element range = new DesignSpec.Element();
        range.type = DesignSpec.Element.Type.TEXT;
        range.text = "{{weather.min}} / {{weather.max}}";
        range.x = 3; range.y = 84; range.w = 60; range.h = 14;
        range.color = "accent";
        range.valign = "bottom";
        design.elements.add(range);

        // the same six things for a panel the other way round: the figure over the sky
        // rather than beside it, which is the whole of what changes between the two sides
        design.copyAcross(false);
        place(design.portrait.get(0), 0, 0, 100, 14);
        place(design.portrait.get(1), 3, 0, 56, 14).size = 68;
        place(design.portrait.get(2), 61, 0, 36, 14).size = 68;
        place(design.portrait.get(3), 3, 19, 94, 30).align = "center";
        place(design.portrait.get(4), 22, 52, 56, 24);
        place(design.portrait.get(5), 3, 80, 94, 14).align = "center";
        return design;
    }

    /** Puts one element in its box, and hands it back so one more field can be set on it. */
    private static DesignSpec.Element place(final DesignSpec.Element element, final float x,
                                            final float y, final float w, final float h) {
        element.x = x;
        element.y = y;
        element.w = w;
        element.h = h;
        return element;
    }
}
