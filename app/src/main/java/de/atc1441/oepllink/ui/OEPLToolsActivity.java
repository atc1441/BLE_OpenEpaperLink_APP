package de.atc1441.oepllink.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.OEPLActions;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLStatusStore;
import de.atc1441.oepllink.oepl.OEPLTagTypes;

/**
 * The hardware behind one display: what it is, what it last reported about itself, and the
 * three things it can be told to do once.
 * <p>
 * Firmware used to be on this screen as well - a file chooser, a way into the rollout, and a
 * button to drop a note that would not go through. All three exist on the display's own
 * Firmware-Update entry and at the foot of the menu, so carrying them here a third time only
 * put the longest and least reversible job in the app next to a button that blinks a light.
 * They are gone, and what is left is the screen the name promises.
 * <p>
 * The commands are kept away from the settings list on purpose: a settings screen is a place
 * where every line can be tried out and undone, and sending a display to sleep cannot be.
 */
public class OEPLToolsActivity extends BaseActivity {

    /** Shown where the display has never reported a reading. */
    private static final String DASH = "-";

    /** The colours the firmware can make, in the order the swatches are laid out. */
    private static final String[] COLOR_VALUES = {"red", "green", "blue", "yellow", "white"};

    /**
     * What each of them looks like on screen.
     * <p>
     * These are the LED as the eye sees it, not the panel palette: a tag's red leg is a plain
     * bright red, and a swatch mixed from the app's own ink would be a swatch of the wrong
     * thing. White gets a ring of its own in {@link #swatch}, or it would be invisible on a
     * light ground.
     */
    private static final int[] COLOR_SHOWN = {
            0xFFE23B32, 0xFF2FA84F, 0xFF2D6FE0, 0xFFE8B21C, 0xFFFFFFFF};

    private OeplDisplay device;
    private LinearLayout swatches;

    private final BroadcastReceiver deviceChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            final OeplDisplay updated = Displays.byAddress(
                    intent.getStringExtra(OeplDisplay.EXTRA_ADDRESS));
            if (updated == null || device == null
                    || !updated.getAddress().equals(device.getAddress())) {
                return;
            }
            device = updated;
            // a connection can have carried the command out, or brought new readings back
            show();
        }
    };

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_oepl_tools);

        device = display();
        if (device == null) {
            finish();
            return;
        }
        setScreenTitle(R.string.nav_tools);

        swatches = findViewById(R.id.oepl_tools_swatches);
        buildSwatches();

        findViewById(R.id.oepl_tools_pattern).setOnClickListener(v ->
                open(OEPLBlinkActivity.class, device.getAddress()));
        findViewById(R.id.oepl_tools_blink).setOnClickListener(v -> ask(OEPLActions.BLINK));
        findViewById(R.id.oepl_tools_reboot).setOnClickListener(v -> ask(OEPLActions.REBOOT));
        findViewById(R.id.oepl_tools_sleep).setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.oepl_tools_sleep)
                .setMessage(R.string.oepl_tools_sleep_confirm)
                .setPositiveButton(R.string.oepl_tools_sleep_go, (d, w) -> ask(OEPLActions.SLEEP))
                .setNegativeButton(android.R.string.cancel, null)
                .show());

        show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        LocalBroadcastManager.getInstance(this).registerReceiver(deviceChanged,
                new IntentFilter(OeplDisplay.ACTION_CHANGED));
        show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        LocalBroadcastManager.getInstance(this).unregisterReceiver(deviceChanged);
    }

    private SharedPreferences prefs() {
        return App.getDeviceSpecificSharedPrefs(device.getAddress());
    }

    // --------------------------------------------------------------- what is on the screen

    /** Everything that can have moved since the screen was last looked at. */
    private void show() {
        final SharedPreferences p = prefs();
        identity(p);
        readings(p);
        waiting(p);
        colourNote(p);
        markSwatches(p);
    }

    /**
     * The top of the card: what model this is, what its panel is, and which address it answers
     * on. All three come out of the advertisement, so they are known without a connection.
     */
    private void identity(final SharedPreferences p) {
        final int hardware = p.getInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, -1);
        final OEPLTagTypes.TagType type =
                hardware >= 0 ? OEPLTagTypes.byHardwareType(hardware) : null;
        final TextView model = findViewById(R.id.oepl_tools_model);
        model.setText(type != null ? type.name : getString(R.string.oepl_tools_model_unknown));

        final StringBuilder panel = new StringBuilder();
        final int width = p.getInt(OEPLPrefs.PANEL_WIDTH, -1);
        final int height = p.getInt(OEPLPrefs.PANEL_HEIGHT, -1);
        if (width > 0 && height > 0) {
            panel.append(width).append(" × ").append(height);
        }
        if (type != null) {
            append(panel, getResources().getQuantityString(
                    R.plurals.oepl_tools_colours, type.colorCount, type.colorCount));
        }
        final int firmware = p.getInt(OEPLPrefs.DETECTED_FIRMWARE, -1);
        if (firmware > 0) {
            append(panel, getString(R.string.oepl_tools_firmware_version, firmware));
        }
        final TextView panelLine = findViewById(R.id.oepl_tools_panel);
        panelLine.setText(panel.length() > 0 ? panel.toString() : DASH);

        final TextView address = findViewById(R.id.oepl_tools_address);
        address.setText(device.getAddress());
    }

    private static void append(final StringBuilder to, final String what) {
        if (to.length() > 0) {
            to.append(" · ");
        }
        to.append(what);
    }

    /**
     * The three figures, and the battery bar under them.
     * <p>
     * A reading the display has never sent shows a dash rather than a zero: on a screen full of
     * numbers, a nought reads as a measurement, and "no battery" is not what an unanswered
     * display means.
     */
    private void readings(final SharedPreferences p) {
        final int millivolts = p.getInt(OEPLPrefs.LAST_BATTERY_MV, -1);
        final int percent = millivolts > 0 ? OEPLPrefs.batteryPercent(millivolts) : -1;
        stat(R.id.oepl_tools_stat_battery, R.drawable.ic_battery,
                percent >= 0 ? percent + " %" : DASH,
                millivolts > 0
                        ? String.format(Locale.ROOT, "%.2f V", millivolts / 1000f)
                        : getString(R.string.oepl_tools_stat_battery));

        final int temperature = p.getInt(OEPLPrefs.LAST_PANEL_TEMPERATURE, -100);
        stat(R.id.oepl_tools_stat_panel, R.drawable.ic_temperature,
                temperature > -100 ? temperature + " °C" : DASH,
                getString(R.string.oepl_tools_stat_panel));

        final int rssi = p.getInt(OEPLStatusStore.LAST_RSSI, 0);
        stat(R.id.oepl_tools_stat_signal, R.drawable.ic_signal,
                rssi != 0 ? rssi + " dBm" : DASH,
                getString(R.string.oepl_tools_stat_signal));

        final LinearProgressIndicator bar = findViewById(R.id.oepl_tools_battery_bar);
        // Material draws a short mark at the far end of the track to say where full is. On a
        // bar this thin it reads as a speck of dirt beside the line, not as a scale.
        bar.setTrackStopIndicatorSize(0);
        bar.setProgressCompat(Math.max(0, percent), false);
        // A bar drawn at nought looks like an empty battery rather than like no reading, so
        // where there is nothing to show there is no bar either.
        bar.setVisibility(percent >= 0 ? View.VISIBLE : View.GONE);

        final long advert = p.getLong(OEPLStatusStore.LAST_ADVERT_MILLIS, 0L);
        final TextView heard = findViewById(R.id.oepl_tools_heard);
        heard.setText(advert > 0
                ? getString(R.string.oepl_tools_heard, Ago.of(this, advert))
                : getString(R.string.oepl_tools_never_heard));
    }

    private void stat(final int view, @DrawableRes final int icon, final String value,
                      final String label) {
        final View column = findViewById(view);
        ((ImageView) column.findViewById(R.id.stat_icon)).setImageResource(icon);
        ((TextView) column.findViewById(R.id.stat_value)).setText(value);
        ((TextView) column.findViewById(R.id.stat_label)).setText(label);
    }

    /**
     * Says that the display still owes an answer, and for what.
     * <p>
     * Pressing one of these buttons is normally followed by nothing visible: the display is
     * asleep, the command is written down, and the panel answers in a few seconds or in an
     * hour. The toast that says so is gone in two seconds and the screen then looks exactly as
     * it did before it was pressed - which is indistinguishable from the press not having
     * worked. This line stays until the display has done it.
     */
    private void waiting(final SharedPreferences p) {
        final List<String> pending = OEPLActions.waiting(p);
        final View pill = findViewById(R.id.oepl_tools_waiting);
        if (pending.isEmpty()) {
            pill.setVisibility(View.GONE);
            return;
        }
        final StringBuilder names = new StringBuilder();
        for (final String action : pending) {
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(getString(nameOf(action)));
        }
        ((TextView) findViewById(R.id.oepl_tools_waiting_text))
                .setText(getString(R.string.oepl_tools_waiting, names.toString()));
        pill.setVisibility(View.VISIBLE);
    }

    private static int nameOf(final String action) {
        switch (action) {
            case OEPLActions.REBOOT:
                return R.string.oepl_tools_reboot;
            case OEPLActions.SLEEP:
                return R.string.oepl_tools_sleep;
            default:
                return R.string.oepl_tools_blink;
        }
    }

    // ------------------------------------------------------------------------ the colours

    /**
     * One disc per colour, chosen with a finger rather than through a dialog.
     * <p>
     * This is the setting that is changed most often and matters least: a shelf of identical
     * panels is told apart by giving each one a blink of its own, and that is decided standing
     * in front of the shelf. A list behind a dialog made it three taps and hid which colour was
     * set behind a word; five discs make it one tap and show it.
     */
    private void buildSwatches() {
        final int size = Math.round(getResources().getDisplayMetrics().density * 44);
        final int gap = Math.round(getResources().getDisplayMetrics().density * 10);
        for (int i = 0; i < COLOR_VALUES.length; i++) {
            final ImageView disc = new ImageView(this);
            final LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(size, size);
            params.setMarginEnd(i == COLOR_VALUES.length - 1 ? 0 : gap);
            disc.setLayoutParams(params);
            disc.setContentDescription(getResources()
                    .getStringArray(R.array.oepl_weather_led_colors)[i]);
            final String value = COLOR_VALUES[i];
            disc.setOnClickListener(v -> {
                prefs().edit().putString(OEPLPrefs.PREF_LED_COLOR, value).apply();
                markSwatches(prefs());
            });
            swatches.addView(disc);
        }
    }

    /** Draws the discs again, with the ring around whichever one is set. */
    private void markSwatches(final SharedPreferences p) {
        final String set = p.getString(OEPLPrefs.PREF_LED_COLOR, "red");
        for (int i = 0; i < swatches.getChildCount() && i < COLOR_VALUES.length; i++) {
            final ImageView disc = (ImageView) swatches.getChildAt(i);
            disc.setImageDrawable(swatch(COLOR_SHOWN[i], COLOR_VALUES[i].equals(set)));
        }
    }

    /**
     * A disc of one colour, ringed when it is the one in use.
     * <p>
     * Two layers rather than a thicker border on one: a stroke is drawn inside the shape it
     * belongs to, so a ring done that way eats into the colour and the chosen swatch ends up
     * visibly smaller than the four beside it. Here the ring is a shape of its own at full
     * size and the colour sits inset within it, which keeps all five discs the same and leaves
     * a gap between colour and ring - what makes it read as a selection rather than as a
     * border this one swatch happens to have.
     * <p>
     * The colour carries a hairline of its own as well, and that is there for white alone:
     * without it, white on a pale ground is a hole.
     */
    private Drawable swatch(@ColorInt final int colour, final boolean chosen) {
        final float density = getResources().getDisplayMetrics().density;
        final int inset = Math.round(density * 5f);

        final GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.TRANSPARENT);
        if (chosen) {
            ring.setStroke(Math.round(density * 2.5f), MaterialColors.getColor(
                    this, androidx.appcompat.R.attr.colorPrimary, Color.BLACK));
        }

        final GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(colour);
        disc.setStroke(Math.round(density), MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY));

        final LayerDrawable both = new LayerDrawable(new Drawable[]{ring, disc});
        both.setLayerInset(1, inset, inset, inset, inset);
        return both;
    }

    /**
     * Warns where the colour above is not what the display will blink.
     * <p>
     * A pattern shaped by hand in the blink editor is stored whole, and it carries its own
     * colour in every group. From then on the swatch is a setting that does nothing, and a
     * setting that does nothing without saying so is worse than no setting at all.
     */
    private void colourNote(final SharedPreferences p) {
        final boolean shaped = !p.getString(OEPLPrefs.PREF_LED_PATTERN, "").isEmpty();
        findViewById(R.id.oepl_tools_color_note)
                .setVisibility(shaped ? View.VISIBLE : View.GONE);
        for (int i = 0; i < swatches.getChildCount(); i++) {
            swatches.getChildAt(i).setAlpha(shaped ? 0.4f : 1f);
            swatches.getChildAt(i).setEnabled(!shaped);
        }
    }

    // ----------------------------------------------------------------------- the commands

    /** Hands the action over and says whether it happened or was written down for later. */
    private void ask(final String action) {
        final boolean now = OEPLActions.request(this, device, action);
        Notify.toast(getString(now ? R.string.oepl_tools_sent : R.string.oepl_tools_queued),
                2500, Notify.INFO);
        show();
    }
}
