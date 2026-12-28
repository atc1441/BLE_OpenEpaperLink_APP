package de.atc1441.oepllink.ui;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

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
 * The cards are drawn on a background thread and handed to the list one at a time, so the screen
 * fills up as they come in rather than waiting for all of them - a QR code and a week grid take
 * noticeably longer than a clock.
 */
public class OEPLDesignPickerActivity extends BaseActivity {
    private static final Logger LOG = LoggerFactory.getLogger(OEPLDesignPickerActivity.class);

    private OeplDisplay device;
    private LinearLayout list;
    private View progress;
    private volatile boolean stopped;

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

        final Thread thread = new Thread(this::renderAll, "oepl-design-previews");
        thread.setDaemon(true);
        thread.start();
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
        final String[] ids = getResources().getStringArray(R.array.oepl_weather_content_values);
        final String[] names = getResources().getStringArray(R.array.oepl_weather_content);
        final String current = OEPLPrefs.contentType(prefs);
        final Handler handler = new Handler(Looper.getMainLooper());

        final int[] panel = OEPLCardPreview.panelSize(prefs);

        // The app's own cards first, then the designs on this phone. They used to be missing
        // here altogether: a design could only be put on a display from the Designs screen,
        // while this - the screen called "Design" on the display's own page - showed forty
        // cards and not one of the person's own.
        final List<String> everyId = new ArrayList<>();
        final List<String> everyName = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            everyId.add(ids[i]);
            everyName.add(i < names.length ? names[i] : ids[i]);
        }
        final int own = everyId.size();
        for (final DesignSpec design : DesignStore.all(this)) {
            everyId.add(DesignStore.contentIdOf(design));
            everyName.add(design.name);
        }

        for (int i = 0; i < everyId.size() && !stopped; i++) {
            final String id = everyId.get(i);
            final String name = everyName.get(i);
            final boolean heads = i == own;
            Bitmap preview = null;
            try {
                preview = OEPLCardPreview.render(this, device, prefs, id, panel[0], panel[1],
                        panel[2], getString(R.string.oepl_design_no_data));
            } catch (final Exception e) {
                LOG.warn("could not draw a preview of {}", id, e);
            }
            final Bitmap drawn = preview;
            handler.post(() -> {
                if (heads) {
                    heading(R.string.oepl_design_own);
                }
                add(id, name, drawn, id.equals(current));
            });
        }
        handler.post(() -> progress.setVisibility(View.GONE));
    }

    /** A line of text between two groups of cards, so the person's own are not just more. */
    private void heading(final int text) {
        if (isFinishing() || list == null) {
            return;
        }
        final TextView title = new TextView(this);
        title.setText(text);
        title.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        title.setPadding(0, Math.round(getResources().getDisplayMetrics().density * 20f),
                0, 0);
        list.addView(title);
    }

    private void add(final String id, final String name, @Nullable final Bitmap preview,
                     final boolean current) {
        if (isFinishing() || list == null) {
            return;
        }
        final View row = LayoutInflater.from(this)
                .inflate(R.layout.oepl_design_row, list, false);
        final TextView label = row.findViewById(R.id.oepl_design_name);
        final TextView mark = row.findViewById(R.id.oepl_design_current);
        final ImageView image = row.findViewById(R.id.oepl_design_preview);

        label.setText(name);
        mark.setVisibility(current ? View.VISIBLE : View.GONE);
        if (preview != null) {
            PanelImage.show(image, preview);
        } else {
            image.setVisibility(View.GONE);
        }
        row.setOnClickListener(v -> choose(id, name));
        list.addView(row);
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
