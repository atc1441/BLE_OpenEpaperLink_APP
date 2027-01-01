package de.atc1441.oepllink.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import de.atc1441.oepllink.ble.LinkManager;
import de.atc1441.oepllink.ble.TagSession;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.R;

import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.HomeAssistantClient;
import de.atc1441.oepllink.oepl.OEPLContentSync;
import de.atc1441.oepllink.net.ApTransport;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLProtocol;
import de.atc1441.oepllink.oepl.OEPLQuietHours;
import de.atc1441.oepllink.oepl.OEPLStatusStore;
import de.atc1441.oepllink.oepl.OEPLTagTypes;
import de.atc1441.oepllink.oepl.Silence;
import de.atc1441.oepllink.service.UpdateScheduler;
import de.atc1441.oepllink.oepl.OpenMeteoClient;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.Permissions;

/**
 * Everything known about one weather display, on one screen.
 * <p>
 * A display like this is reachable for a few seconds at a time, so the usual "connected" dot
 * says almost nothing. What is worth knowing is how loud it was last heard, what its panel
 * actually is, how much data the last picture took and how long that lasted, how often it was
 * missed, and what it is showing right now - including a preview of the exact card it was
 * handed. All of that is collected while the radio is up and read back here.
 */
public class DisplayInfoActivity extends BaseActivity {

    private OeplDisplay device;
    private LinearLayout sections;
    private ImageView preview;
    private TextView previewNote;

    private final BroadcastReceiver deviceChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            final OeplDisplay updated = Displays.byAddress(
                    intent.getStringExtra(OeplDisplay.EXTRA_ADDRESS));
            if (updated != null && updated.getAddress().equals(device.getAddress())) {
                device = updated;
            }
            fill();
        }
    };

    /**
     * Fills the row of tiles under the picture: everything this display can be taken to, where
     * a person is already looking.
     * <p>
     * These are the same places the side menu lists, and they stay there - but a menu behind an
     * edge is a poor home for the things somebody came to the page to do. A display served over
     * an access point gets fewer of them, because the ones that are missing talk Bluetooth and
     * would only fail.
     */
    private void buildTiles() {
        final LinearLayout host = findViewById(R.id.oepl_info_tiles);
        if (host == null || device == null) {
            return;
        }
        host.removeAllViews();
        final boolean overTheAir = !ApTransport.isAccessPoint(device.getAddress());
        final java.util.List<int[]> tiles = new java.util.ArrayList<>();
        final java.util.List<Class<?>> targets = new java.util.ArrayList<>();
        tiles.add(new int[]{R.string.nav_design, R.drawable.ic_design});
        targets.add(OEPLDesignPickerActivity.class);
        tiles.add(new int[]{R.string.nav_picture, R.drawable.ic_image});
        targets.add(OEPLImageActivity.class);
        tiles.add(new int[]{R.string.nav_settings, R.drawable.ic_settings});
        targets.add(DisplaySettingsActivity.class);
        if (overTheAir) {
            tiles.add(new int[]{R.string.nav_tools, R.drawable.ic_tools});
            targets.add(OEPLToolsActivity.class);
            tiles.add(new int[]{R.string.nav_blink, R.drawable.ic_led});
            targets.add(OEPLBlinkActivity.class);
            tiles.add(new int[]{R.string.nav_firmware, R.drawable.ic_firmware});
            targets.add(OEPLFirmwareActivity.class);
        }
        tiles.add(new int[]{R.string.nav_log, R.drawable.ic_log});
        targets.add(OEPLLogActivity.class);

        final int perRow = 4;
        final LayoutInflater inflater = LayoutInflater.from(this);
        LinearLayout row = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
                host.addView(row);
            }
            final View tile = inflater.inflate(R.layout.item_display_tile, row, false);
            final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tile.setLayoutParams(params);
            ((ImageView) tile.findViewById(R.id.tile_icon)).setImageResource(tiles.get(i)[1]);
            ((TextView) tile.findViewById(R.id.tile_label)).setText(tiles.get(i)[0]);
            final Class<?> target = targets.get(i);
            tile.setOnClickListener(v -> open(target, device.getAddress()));
            row.addView(tile);
        }
        // The last row is padded with empty space so four tiles and six tiles are the same
        // width apiece, instead of the last row stretching to fill.
        final int missing = (perRow - tiles.size() % perRow) % perRow;
        for (int i = 0; i < missing && row != null; i++) {
            final View filler = new View(this);
            filler.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            row.addView(filler);
        }
    }

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_oepl_weather_info);

        device = display();
        if (device == null) {
            finish();
            return;
        }
        setTitle(device.getAliasOrName());

        buildTiles();
        sections = findViewById(R.id.oepl_info_sections);
        preview = findViewById(R.id.oepl_info_preview);
        previewNote = findViewById(R.id.oepl_info_preview_note);

        findViewById(R.id.oepl_info_update_now).setOnClickListener(v -> {
            UpdateScheduler.requestUpdateNow(this, device);
            Notify.toast(getString(R.string.oepl_info_queued), 2000, Notify.INFO);
        });
        findViewById(R.id.oepl_info_force).setOnClickListener(v -> {
            // forgetting the checksum is what makes the next push go out even if nothing changed
            prefs().edit().putLong(OEPLPrefs.LAST_IMAGE_CRC, 0L).apply();
            // every source, not only the weather: a forced redraw is asked for when something
            // on screen looks wrong, and the headlines or the picture are as likely to be it
            OEPLContentSync.invalidateAll(device.getAddress());
            UpdateScheduler.requestUpdateNow(this, device);
            Notify.toast(getString(R.string.oepl_info_queued), 2000, Notify.INFO);
        });
        findViewById(R.id.oepl_info_pick_design).setOnClickListener(v -> {
            final Intent intent = new Intent(this, OEPLDesignPickerActivity.class);
            intent.putExtra(EXTRA_ADDRESS, device.getAddress());
            startActivity(intent);
        });
        // Only there when the picture on the panel is one that can be opened: an app card is
        // drawn in code, and a button offering to edit it would be a lie.
        findViewById(R.id.oepl_info_edit_design).setOnClickListener(v -> toTheDesigner());
        // And the picture itself goes to the same place. Somebody looking at the card and
        // thinking it should say something else is already pointing at it; making them read
        // down the page for a button named "edit the design" is making them look away from
        // the thing they are working on.
        findViewById(R.id.oepl_info_preview_frame).setOnClickListener(v -> toTheDesigner());
        findViewById(R.id.oepl_info_log).setOnClickListener(v -> {
            final Intent intent = new Intent(this, OEPLLogActivity.class);
            intent.putExtra(EXTRA_ADDRESS, device.getAddress());
            startActivity(intent);
        });
        findViewById(R.id.oepl_info_read_config).setOnClickListener(v -> {
            if (!device.isInitialized()) {
                Notify.toast(getString(R.string.oepl_info_not_connected), 2500, Notify.WARN);
                return;
            }
            TagSession.settingChanged(this, device, OEPLPrefs.PREF_READ_CONFIG);
        });
        findViewById(R.id.oepl_info_reset_stats).setOnClickListener(v -> {
            OEPLStatusStore.resetCounters(device.getAddress());
            fill();
        });
        // Only offered while it would actually change something. Without the exemption, Android
        // is free to hold the update alarm back for as long as it likes, which is the single
        // biggest reason a display sits there with yesterday's weather on it.
        findViewById(R.id.oepl_info_battery_exempt).setOnClickListener(v ->
                Permissions.askToIgnoreBatteryOptimisation(this));
    }

    /**
     * Into the designer with whatever is on the panel.
     * <p>
     * A written design opens in the editor at the design itself. An app card cannot be
     * edited - it is drawn in code - so the tap leads to the shelf of designs instead, which
     * is the nearest thing to what was asked for: something to put on this panel that can
     * then be changed.
     */
    private void toTheDesigner() {
        final de.atc1441.oepllink.design.DesignSpec design =
                de.atc1441.oepllink.design.DesignStore.forContent(this,
                        OEPLPrefs.contentType(prefs()));
        final Intent intent = design != null
                ? new Intent(this, DesignEditorActivity.class)
                        .putExtra(DesignEditorActivity.EXTRA_DESIGN, design.id)
                : new Intent(this, OEPLDesignPickerActivity.class);
        intent.putExtra(EXTRA_ADDRESS, device.getAddress());
        startActivity(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        LocalBroadcastManager.getInstance(this).registerReceiver(deviceChanged,
                new IntentFilter(OeplDisplay.ACTION_CHANGED));
        fill();
    }

    @Override
    protected void onPause() {
        super.onPause();
        LocalBroadcastManager.getInstance(this).unregisterReceiver(deviceChanged);
    }

    private SharedPreferences prefs() {
        return App.getDeviceSpecificSharedPrefs(device.getAddress());
    }

    private void fill() {
        if (sections == null) {
            return;
        }
        sections.removeAllViews();
        final SharedPreferences p = prefs();

        final boolean written = de.atc1441.oepllink.design.DesignStore.forContent(this,
                OEPLPrefs.contentType(p)) != null;
        final View editDesign = findViewById(R.id.oepl_info_edit_design);
        if (editDesign != null) {
            editDesign.setVisibility(written ? View.VISIBLE : View.GONE);
        }
        final TextView tap = findViewById(R.id.oepl_info_preview_tap);
        if (tap != null) {
            tap.setText(written ? R.string.oepl_info_preview_tap_edit
                    : R.string.oepl_info_preview_tap_pick);
        }

        showPreview();
        connection(p);
        schedule(p);
        panel(p);
        lastTransfer(p);
        counters(p);
        contentSection(p);
    }

    private void showPreview() {
        final View frame = findViewById(R.id.oepl_info_preview_frame);
        // The line about tapping belongs to the picture; with no picture there is nothing to
        // tap and the line would be an instruction to do the impossible.
        final View tap = findViewById(R.id.oepl_info_preview_tap);
        final File file = OEPLStatusStore.previewFile(this, device.getAddress());
        if (!file.exists()) {
            frame.setVisibility(View.GONE);
            tap.setVisibility(View.GONE);
            previewNote.setText(R.string.oepl_info_no_preview);
            return;
        }
        final Bitmap bitmap = OEPLStatusStore.readPreview(this, device.getAddress());
        if (bitmap == null) {
            frame.setVisibility(View.GONE);
            tap.setVisibility(View.GONE);
            previewNote.setText(R.string.oepl_info_no_preview);
            return;
        }
        frame.setVisibility(View.VISIBLE);
        tap.setVisibility(View.VISIBLE);
        preview.setVisibility(View.VISIBLE);
        PanelImage.show(preview, bitmap);
        PanelImage.shape(frame, bitmap);
        previewNote.setText(getString(R.string.oepl_info_preview_note,
                bitmap.getWidth() + "x" + bitmap.getHeight(),
                ago(file.lastModified())));
    }

    private int rotationDegrees() {
        final SharedPreferences p = prefs();
        final int configured = OEPLPrefs.rotation(p);
        if (configured >= 0) {
            return configured;
        }
        final OEPLTagTypes.TagType type = tagType(p);
        return type != null ? type.rotationDegrees() : 0;
    }

    @Nullable
    private OEPLTagTypes.TagType tagType(final SharedPreferences p) {
        final int hardware = p.getInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, -1);
        return hardware >= 0 ? OEPLTagTypes.byHardwareType(hardware) : null;
    }

    /**
     * How long this display has been quiet, once that has gone past the point of being normal.
     * <p>
     * Left out entirely while everything is in order: a display is out of reach almost all of
     * the time, so a line reporting a silence of twenty minutes on every screen would teach
     * the reader to skip exactly the line that matters on the day it turns red.
     */
    private void quietRow(final SharedPreferences p) {
        final Silence.Level level = Silence.of(p);
        if (!level.worthMarking()) {
            return;
        }
        row(getString(R.string.oepl_info_quiet_for), Ago.span(this, Silence.quietFor(p)),
                Silence.colour(level));
    }

    /**
     * What the link is doing, in words. A display is out of reach almost all of the time and
     * that is the healthy state, so this says "not connected" without any alarm about it - the
     * lines under it are the ones that say whether anything is wrong.
     */
    private String stateInWords() {
        if (device.isBusy()) {
            return device.getBusyTask();
        }
        if (LinkManager.isConnected(device.getAddress())) {
            return getString(R.string.oepl_info_state_connected);
        }
        if (LinkManager.sessionOf(device.getAddress()) != null) {
            return getString(R.string.list_connecting);
        }
        return getString(R.string.oepl_info_state_idle);
    }

    // ----------------------------------------------------------------- the sections

    private void connection(final SharedPreferences p) {
        if (ApTransport.isAccessPoint(device.getAddress())) {
            // None of what follows exists for this display. The phone has no radio link to it,
            // has never heard it and never will; what is worth knowing instead is which access
            // point holds that link, and what it last said about the display.
            accessPoint(p);
            return;
        }
        header(R.string.oepl_info_section_radio);
        row(getString(R.string.oepl_info_state), stateInWords());
        quietRow(p);
        final long seen = p.getLong(OEPLPrefs.LAST_SEEN_MILLIS, 0L);
        row(getString(R.string.oepl_info_last_seen), seen > 0 ? ago(seen) : dash());
        // Kept apart from the line above, which counts being talked to as being seen. This one
        // is the display speaking up on its own, which is what says it is still on the wall
        // with a battery in it - and it is the moment the device list shows.
        final long advert = p.getLong(OEPLStatusStore.LAST_ADVERT_MILLIS, 0L);
        if (advert > 0) {
            final int counter = p.getInt(OEPLStatusStore.LAST_COUNTER, -1);
            row(getString(R.string.oepl_info_last_advert),
                    ago(advert) + (counter >= 0 ? ", #" + counter : ""));
        }

        final int rssi = p.getInt(OEPLStatusStore.LAST_RSSI, 0);
        if (rssi != 0) {
            row(getString(R.string.oepl_info_signal), rssi + " dBm " + signalWords(rssi));
        }
        final long scan = p.getLong(OEPLStatusStore.LAST_SCAN_MILLIS, 0L);
        if (scan > 0) {
            final boolean found = p.getBoolean(OEPLStatusStore.LAST_SCAN_FOUND, false);
            final long took = p.getLong(OEPLStatusStore.LAST_SCAN_DURATION, 0L);
            row(getString(R.string.oepl_info_last_scan), ago(scan) + ", "
                    + getString(found ? R.string.oepl_info_scan_found
                    : R.string.oepl_info_scan_missed)
                    + " (" + took / 1000 + " s)");
        }
        final int battery = p.getInt(OEPLPrefs.LAST_BATTERY_MV, -1);
        if (battery > 0) {
            row(getString(R.string.oepl_info_battery), String.format(Locale.ROOT,
                    "%.2f V (%d %%)", battery / 1000f, OEPLPrefs.batteryPercent(battery)));
        }
        final int temperature = p.getInt(OEPLPrefs.LAST_PANEL_TEMPERATURE, -100);
        if (temperature > -100) {
            row(getString(R.string.oepl_info_temperature), temperature + " °C");
        }
        row(getString(R.string.oepl_info_adv_interval),
                p.getString(OEPLPrefs.PREF_ADV_INTERVAL, dash()) + " ms");
        final long connected = p.getLong(OEPLStatusStore.LAST_CONNECT_MILLIS, 0L);
        if (connected > 0) {
            row(getString(R.string.oepl_info_last_connect), ago(connected));
        }
    }

    /**
     * How the display is being kept up to date, which is the part that is hardest to see from the
     * outside: when the next attempt is armed, what set the last one off, whether the Bluetooth
     * controller is listening on our behalf, and whether Android's battery optimisation is
     * allowed to sit on all of it.
     */
    /** Where this display lives when it is not on the other end of a radio link of ours. */
    private void accessPoint(final SharedPreferences p) {
        header(R.string.pref_app_ap);
        final String base = ApTransport.client().base();
        row(getString(R.string.oepl_info_ap_url), base.isEmpty() ? dash() : base);
        row(getString(R.string.oepl_info_ap_mac), ApTransport.macOf(device.getAddress()));
        row(getString(R.string.oepl_info_state), getString(R.string.ap_transport));
        quietRow(p);
    }

    private void schedule(final SharedPreferences p) {
        header(R.string.oepl_info_schedule);

        final int interval = OEPLPrefs.updateIntervalMinutes(p);
        row(getString(R.string.oepl_info_interval), interval + " min");
        row(getString(R.string.oepl_info_catch_up), OEPLPrefs.catchUpMinutes(p) + " min");
        final String quiet = OEPLQuietHours.describe(p);
        if (!quiet.isEmpty()) {
            row(getString(R.string.oepl_info_quiet), quiet);
        }

        final long due = p.getLong(OEPLStatusStore.NEXT_DUE_MILLIS, 0L);
        if (due > 0) {
            final boolean overdue = due < System.currentTimeMillis();
            row(getString(R.string.oepl_info_next_due), when(due)
                    + (overdue ? " (" + getString(R.string.oepl_info_overdue) + ")" : ""));
        } else {
            row(getString(R.string.oepl_info_next_due), dash());
        }

        final String trigger = p.getString(OEPLStatusStore.LAST_TRIGGER, "");
        final long triggeredAt = p.getLong(OEPLStatusStore.LAST_TRIGGER_MILLIS, 0L);
        if (!trigger.isEmpty()) {
            row(getString(R.string.oepl_info_last_trigger), trigger
                    + (triggeredAt > 0 ? ", " + ago(triggeredAt) : ""));
        }

        row(getString(R.string.oepl_info_attempts),
                String.valueOf(p.getInt(OEPLStatusStore.COUNT_ATTEMPTS, 0)));
        final int inARow = p.getInt(OEPLStatusStore.CONSECUTIVE_FAILURES, 0);
        if (inARow > 0) {
            row(getString(R.string.oepl_info_consecutive_failures), String.valueOf(inARow));
        }

        if (!ApTransport.isAccessPoint(device.getAddress())) {
            row(getString(R.string.oepl_info_background_listening),
                    getString(p.getBoolean(OEPLStatusStore.OPPORTUNISTIC, false)
                            ? R.string.yes : R.string.no));
        }

        final boolean exempt = Permissions.ignoresBatteryOptimisation(this);
        row(getString(R.string.oepl_info_battery_optimisation),
                getString(exempt ? R.string.oepl_info_battery_optimisation_off
                        : R.string.oepl_info_battery_optimisation_on));
        final View exemptButton = findViewById(R.id.oepl_info_battery_exempt);
        if (exemptButton != null) {
            exemptButton.setVisibility(exempt ? View.GONE : View.VISIBLE);
        }
    }

    private void panel(final SharedPreferences p) {
        header(R.string.oepl_info_section_panel);
        final OEPLTagTypes.TagType type = tagType(p);
        final int hardware = p.getInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, -1);
        row(getString(R.string.oepl_info_model), type != null
                ? type.name + " (0x" + Integer.toHexString(hardware).toUpperCase(Locale.ROOT) + ")"
                : (hardware >= 0 ? "0x" + Integer.toHexString(hardware) : dash()));
        if (type != null) {
            row(getString(R.string.oepl_info_panel_size), type.width + " x " + type.height);
            row(getString(R.string.oepl_info_colors), String.valueOf(type.colorCount));
        }
        final int width = p.getInt(OEPLPrefs.PANEL_WIDTH, -1);
        final int height = p.getInt(OEPLPrefs.PANEL_HEIGHT, -1);
        if (width > 0 && height > 0) {
            // one byte per eight pixels, per colour plane - said in whichever language the
            // rest of the page is in, which this line was not
            row(getString(R.string.oepl_info_buffer), width + " x " + height + " ("
                    + getString(R.string.oepl_info_buffer_plane, width * height / 8) + ")");
        }
        row(getString(R.string.oepl_info_rotation),
                ApTransport.isAccessPoint(device.getAddress())
                        // the turn into the panel's buffer is the access point's to make, out
                        // of the same tag type; this app hands it the picture the right way up
                        ? getString(R.string.oepl_info_rotation_by_ap)
                        : rotationDegrees() + "\u00b0");
        shownAndWoke(p);
        final int firmware = p.getInt(OEPLPrefs.DETECTED_FIRMWARE, -1);
        if (firmware > 0) {
            final String built = p.getString(OEPLStatusStore.FIRMWARE_BUILT, "");
            row(getString(R.string.oepl_info_firmware), firmware
                    + (built.isEmpty() ? "" : " (" + built + ")"));
        }
        // How long ago it last started, which is the other half of a restart being detected:
        // an uptime of a few minutes on a display that has hung there for weeks says what
        // happened to the picture.
        final long started = p.getLong(OEPLStatusStore.STARTED_MILLIS, 0L);
        if (started > 0) {
            row(getString(R.string.oepl_info_started), ago(started));
        }
        final int settings = p.getInt(OEPLStatusStore.SETTINGS_VERSION, -1);
        if (settings > 0) {
            row(getString(R.string.oepl_info_settings_version), String.valueOf(settings));
        }
        final String summary = p.getString(OEPLStatusStore.CONFIG_SUMMARY, null);
        if (summary != null && !summary.isEmpty()) {
            row(getString(R.string.oepl_info_reported), summary);
        }
        row(getString(R.string.oepl_info_address), device.getAddress());
    }

    /**
     * What the display last said about its own panel: whether the picture on it is the one that
     * was sent to it, and why it last woke. Both are left out for a display whose firmware does
     * not report them, rather than shown as a dash - there is a difference between a display
     * that says nothing and a display with nothing to say.
     */
    private void shownAndWoke(final SharedPreferences p) {
        if (p.contains(OEPLStatusStore.SHOWN_IMAGE_IS_OURS)) {
            final boolean ours = p.getBoolean(OEPLStatusStore.SHOWN_IMAGE_IS_OURS, false);
            final long version = p.getLong(OEPLStatusStore.SHOWN_IMAGE_VERSION, 0L);
            row(getString(R.string.oepl_info_shows), ours
                    ? getString(R.string.oepl_info_shows_ours)
                    : (version == 0 ? getString(R.string.oepl_info_shows_own)
                    : getString(R.string.oepl_info_shows_other)));
        }
        final int woke = p.getInt(OEPLStatusStore.LAST_WAKE_REASON, -1);
        if (woke >= 0) {
            final long at = p.getLong(OEPLStatusStore.LAST_WAKE_MILLIS, 0L);
            row(getString(R.string.oepl_info_woke),
                    wokeText(woke) + (at > 0 ? ", " + ago(at) : ""));
        }
    }

    /** The wake-up reason in the reader's language; see {@code OEPLProtocol.WOKE_*}. */
    private String wokeText(final int reason) {
        switch (reason) {
            case OEPLProtocol.WOKE_NOTHING_PENDING:
                return getString(R.string.oepl_woke_nothing);
            case OEPLProtocol.WOKE_BOOT:
                return getString(R.string.oepl_woke_restart);
            case OEPLProtocol.WOKE_GPIO:
                return getString(R.string.oepl_woke_gpio);
            case OEPLProtocol.WOKE_NFC:
                return getString(R.string.oepl_woke_nfc);
            case OEPLProtocol.WOKE_BUTTON_1:
            case OEPLProtocol.WOKE_BUTTON_2:
            case OEPLProtocol.WOKE_BUTTON_3:
                return getString(R.string.oepl_woke_button,
                        reason - OEPLProtocol.WOKE_BUTTON_1 + 1);
            case OEPLProtocol.WOKE_FAILED_FIRMWARE:
                return getString(R.string.oepl_woke_failed_firmware);
            case OEPLProtocol.WOKE_FIRST_BOOT:
                return getString(R.string.oepl_woke_first_start);
            case OEPLProtocol.WOKE_NETWORK_SCAN:
                return getString(R.string.oepl_woke_network_scan);
            case OEPLProtocol.WOKE_WATCHDOG:
                return getString(R.string.oepl_woke_watchdog);
            default:
                return String.valueOf(reason);
        }
    }

    private void lastTransfer(final SharedPreferences p) {
        header(R.string.oepl_info_section_transfer);
        final String result = p.getString(OEPLStatusStore.LAST_RESULT, null);
        final long at = p.getLong(OEPLStatusStore.LAST_RESULT_MILLIS, 0L);
        row(getString(R.string.oepl_info_result), result == null ? dash()
                : TransferResult.inWords(this, result) + (at > 0 ? ", " + ago(at) : ""));

        final int raw = p.getInt(OEPLStatusStore.LAST_BYTES_RAW, 0);
        final int sent = p.getInt(OEPLStatusStore.LAST_BYTES_SENT, 0);
        if (sent > 0) {
            final String ratio = raw > 0
                    ? String.format(Locale.getDefault(), " (%.0f %%)", 100f * sent / raw) : "";
            row(getString(R.string.oepl_info_bytes), (raw > 0 ? raw + " → " : "")
                    + sent + " B" + ratio);
        }
        final long duration = p.getLong(OEPLStatusStore.LAST_DURATION_MILLIS, 0L);
        if (duration > 0) {
            row(getString(R.string.oepl_info_duration),
                    String.format(Locale.ROOT, "%.1f s", duration / 1000f));
        }
        final long lastUpdate = p.getLong(OEPLPrefs.LAST_UPDATE_MILLIS, 0L);
        if (lastUpdate > 0) {
            row(getString(R.string.oepl_info_last_picture), ago(lastUpdate));
        }
        final int interval = OEPLPrefs.updateIntervalMinutes(p);
        row(getString(R.string.oepl_info_interval), interval + " min");
        if (lastUpdate > 0) {
            row(getString(R.string.oepl_info_next_attempt),
                    when(lastUpdate + interval * 60_000L));
        }
    }

    private void counters(final SharedPreferences p) {
        header(R.string.oepl_info_section_counters);
        row(getString(R.string.oepl_info_count_transfers),
                String.valueOf(p.getInt(OEPLStatusStore.COUNT_TRANSFERS, 0)));
        row(getString(R.string.oepl_info_count_unchanged),
                String.valueOf(p.getInt(OEPLStatusStore.COUNT_UNCHANGED, 0)));
        row(getString(R.string.oepl_info_count_failures),
                String.valueOf(p.getInt(OEPLStatusStore.COUNT_FAILURES, 0)));
        final int scans = p.getInt(OEPLStatusStore.COUNT_SCANS, 0);
        final int misses = p.getInt(OEPLStatusStore.COUNT_SCAN_MISSES, 0);
        row(getString(R.string.oepl_info_count_scans), scans + " / " + misses
                + (scans > 0 ? " (" + getString(R.string.oepl_info_reached,
                Math.round(100f * (scans - misses) / scans)) + ")" : ""));
    }

    private void contentSection(final SharedPreferences p) {
        header(R.string.oepl_info_section_content);
        row(getString(R.string.oepl_info_card), contentLabel(OEPLPrefs.contentType(p)));
        final String tag = OEPLPrefs.nameTag(device);
        if (tag != null) {
            // only while the mode is on: a row saying "off" on every display would be noise
            row(getString(R.string.oepl_info_name_tag), tag);
        }
        row(getString(R.string.oepl_info_frame), OEPLPrefs.frame(p).name());
        row(getString(R.string.oepl_info_weather_source), "Open-Meteo");
        final String place = OEPLPrefs.weatherLocation(p);
        row(getString(R.string.oepl_info_place), place.isEmpty() ? dash() : place);

        final de.atc1441.oepllink.oepl.card
                .OeplWeather weather = OpenMeteoClient.cachedOepl();
        if (weather != null && weather.hasData()) {
            final long fetched = OpenMeteoClient.cachedAtMillis();
            row(getString(R.string.oepl_info_weather_age),
                    ago(fetched > 0 ? fetched : weather.fetchedAt));
            final String error = OpenMeteoClient.lastError();
            if (!error.isEmpty()) {
                row(getString(R.string.oepl_info_weather_source_state), error);
            }
            row(getString(R.string.oepl_info_weather_now), String.format(Locale.ROOT,
                    "%.1f °C, %s", weather.current.temperature,
                    weather.days.isEmpty() ? ""
                            : Math.round(weather.days.get(0).minTemperature) + " / "
                            + Math.round(weather.days.get(0).maxTemperature) + " °C"));
        } else {
            row(getString(R.string.oepl_info_weather_age), dash());
        }
        homeAssistant(p);
    }

    /**
     * Whether the house is being read at all, and what went wrong if it is not. A token that
     * was mistyped fails silently on the panel - the card simply has fewer values on it - so
     * this is the one place that says so.
     */
    private void homeAssistant(final SharedPreferences p) {
        if (!HomeAssistantClient.configured(OEPLPrefs.homeAssistantUrl(p),
                OEPLPrefs.homeAssistantToken(p), OEPLPrefs.homeAssistantEntities(p))) {
            return;
        }
        final int count = HomeAssistantClient.cached().size();
        final long fetched = HomeAssistantClient.cachedAtMillis();
        row(getString(R.string.oepl_info_home_assistant), count > 0 && fetched > 0
                ? getString(R.string.oepl_info_ha_entities, count, ago(fetched))
                : dash());
        final String error = HomeAssistantClient.lastError();
        if (!error.isEmpty()) {
            row(getString(R.string.oepl_info_weather_source_state), error);
        }
    }

    /** Maps the stored content id back onto the label the settings list shows. */
    private String contentLabel(final String id) {
        // a written design is named by its own name; the id on its own ("design_werte") is
        // what the file is called, not what the person called it
        final de.atc1441.oepllink.design.DesignSpec design =
                de.atc1441.oepllink.design.DesignStore.forContent(this, id);
        if (design != null) {
            return getString(R.string.oepl_info_card_design, design.name);
        }
        final String[] values = getResources().getStringArray(R.array.oepl_weather_content_values);
        final String[] labels = getResources().getStringArray(R.array.oepl_weather_content);
        for (int i = 0; i < values.length && i < labels.length; i++) {
            if (values[i].equals(id)) {
                return labels[i];
            }
        }
        return id;
    }

    private String signalWords(final int rssi) {
        if (rssi >= -60) {
            return getString(R.string.oepl_info_signal_strong);
        }
        if (rssi >= -80) {
            return getString(R.string.oepl_info_signal_fair);
        }
        return getString(R.string.oepl_info_signal_weak);
    }

    // ----------------------------------------------------------------- small helpers

    private void header(final int titleRes) {
        final TextView view = (TextView) LayoutInflater.from(this)
                .inflate(R.layout.item_oepl_info_header, (ViewGroup) sections, false);
        view.setText(titleRes);
        sections.addView(view);
    }

    private void row(final String label, final String value) {
        row(label, value, 0);
    }

    /**
     * The same line with its value in one of the marks. Used for the one figure on this screen
     * that is a verdict rather than a reading: how long the display has been quiet.
     */
    private void row(final String label, final String value, final int colourRes) {
        final View view = LayoutInflater.from(this)
                .inflate(R.layout.item_oepl_info_row, (ViewGroup) sections, false);
        ((TextView) view.findViewById(R.id.oepl_info_row_label)).setText(label);
        final TextView text = view.findViewById(R.id.oepl_info_row_value);
        text.setText(value);
        if (colourRes != 0) {
            text.setTextColor(androidx.core.content.ContextCompat.getColor(this, colourRes));
        }
        sections.addView(view);
    }

    private String dash() {
        return "-";
    }

    private String when(final long millis) {
        return new SimpleDateFormat("EE HH:mm", Locale.getDefault()).format(new Date(millis));
    }

    /** "vor 3 min", because an absolute time says little about a display checked hourly. */
    private String ago(final long millis) {
        final long seconds = Math.max(0, (System.currentTimeMillis() - millis) / 1000);
        if (seconds < 90) {
            return getString(R.string.oepl_info_ago_seconds, seconds);
        }
        if (seconds < 5400) {
            return getString(R.string.oepl_info_ago_minutes, seconds / 60);
        }
        if (seconds < 172800) {
            return getString(R.string.oepl_info_ago_hours, seconds / 3600);
        }
        return new SimpleDateFormat("dd.MM. HH:mm", Locale.getDefault()).format(new Date(millis));
    }
}
