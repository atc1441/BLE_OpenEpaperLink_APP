package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.net.ApClient;
import de.atc1441.oepllink.net.ApTransport;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLStatusStore;
import de.atc1441.oepllink.oepl.OEPLTagTypes;
import de.atc1441.oepllink.service.UpdateScheduler;

/**
 * The displays an OpenEPaperLink access point looks after, and adding them to this app.
 * <p>
 * A display added here is reached over the network for good: the phone never opens a Bluetooth
 * link to it, which is the point - it can be on another floor, or in a shop, as long as the
 * access point can hear it and the phone can reach the access point.
 */
public class ApActivity extends BaseActivity {

    private final List<ApClient.Tag> tags = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Adapter adapter;
    private TextView state;
    private LinearProgressIndicator progress;
    private MaterialButton settings;

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ap);
        setScreenTitle(R.string.ap_add_title);
        showBackArrow(true);

        state = findViewById(R.id.ap_state);
        progress = findViewById(R.id.ap_progress);
        settings = findViewById(R.id.ap_settings);
        settings.setOnClickListener(v ->
                startActivity(new Intent(this, AppSettingsActivity.class)));

        final RecyclerView list = findViewById(R.id.ap_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new Adapter();
        list.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        final ApClient client = ApTransport.client();
        if (!client.configured()) {
            progress.setVisibility(View.GONE);
            settings.setVisibility(View.VISIBLE);
            state.setText(R.string.ap_none);
            return;
        }
        settings.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        state.setText(R.string.ap_checking);
        final Thread thread = new Thread(() -> {
            final ApClient.Info info = client.info();
            final List<ApClient.Tag> found = info == null
                    ? new ArrayList<>() : client.tags();
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                progress.setVisibility(View.GONE);
                if (info == null) {
                    settings.setVisibility(View.VISIBLE);
                    state.setText(getString(R.string.ap_unreachable, client.base()));
                    return;
                }
                state.setText(getString(R.string.ap_found,
                        info.alias.isEmpty() ? client.base() : info.alias,
                        info.version, found.size()));
                tags.clear();
                tags.addAll(found);
                // The access point does the listening for these displays, and it writes down
                // when it last heard each of them. For a display we serve over the network
                // that figure is the only sign of life there is, so it is kept: without it a
                // panel reached this way could go flat without the list ever saying so.
                for (final ApClient.Tag tag : found) {
                    final String address = ApTransport.addressOf(tag.mac);
                    if (tag.lastSeen > 0 && Displays.byAddress(address) != null) {
                        OEPLStatusStore.recordHeardAt(address, tag.lastSeen * 1000L);
                    }
                }
                adapter.notifyDataSetChanged();
                if (found.isEmpty()) {
                    state.append("\n" + getString(R.string.ap_no_tags));
                }
            });
        }, "oepl-ap-list");
        thread.setDaemon(true);
        thread.start();
    }

    /** Puts a tag the access point knows into our own list, to be served over the network. */
    private void add(final ApClient.Tag tag) {
        final String address = ApTransport.addressOf(tag.mac);
        if (Displays.byAddress(address) != null) {
            Notify.toast(getString(R.string.ap_already), 2000, Notify.INFO);
            return;
        }
        final OeplDisplay display = Displays.add(this, address, tag.label());
        // The hardware type is what decides the size everything is drawn at, and the access
        // point has already told us, so there is nothing to ask the display for.
        if (tag.hardwareType >= 0) {
            App.getDeviceSpecificSharedPrefs(address).edit()
                    .putInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, tag.hardwareType)
                    .apply();
        }
        OEPLPrefs.seedPlace(address);
        // and a design off the shelf, so the panel starts out showing something of its own
        final de.atc1441.oepllink.design.DesignSpec first =
                de.atc1441.oepllink.design.FirstDesign.give(this, address);
        UpdateScheduler.reschedule(this, display);
        UpdateScheduler.requestUpdateNow(this, display);
        Notify.toast(getString(R.string.ap_added, display.getAliasOrName())
                + (first == null ? "" : " - " + getString(R.string.needs_random, first.name)),
                3000, Notify.INFO);
        buildMenu();
        adapter.notifyDataSetChanged();
    }

    private String describe(final ApClient.Tag tag) {
        String type = String.format(Locale.ROOT, "0x%02X", tag.hardwareType);
        final OEPLTagTypes.TagType known = OEPLTagTypes.byHardwareType(tag.hardwareType);
        if (known != null) {
            type = known.name;
        }
        final String battery = tag.batteryMillivolts > 0
                ? String.format(Locale.getDefault(), "%.2f V", tag.batteryMillivolts / 1000f)
                : "-";
        return getString(R.string.ap_tag_line, type, battery,
                tag.lastSeen > 0 ? Ago.of(this, tag.lastSeen * 1000L) : "-");
    }

    private final class Adapter extends RecyclerView.Adapter<Row> {
        @NonNull
        @Override
        public Row onCreateViewHolder(@NonNull final ViewGroup parent, final int viewType) {
            return new Row(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_ap_row, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull final Row holder, final int position) {
            final ApClient.Tag tag = tags.get(position);
            holder.name.setText(tag.label());
            holder.detail.setText(describe(tag));
            // The address, but only when the name is not already the address: most tags on an
            // access point have no alias, and the row then read its own name twice.
            holder.battery.setText(tag.label().equals(tag.mac) ? "" : tag.mac);
            holder.battery.setVisibility(
                    tag.label().equals(tag.mac) ? View.GONE : View.VISIBLE);
            final boolean known =
                    Displays.byAddress(ApTransport.addressOf(tag.mac)) != null;
            holder.add.setEnabled(!known);
            holder.add.setText(known ? R.string.pair_in_list : R.string.ap_add_button);
            holder.add.setOnClickListener(v -> add(tag));
        }

        @Override
        public int getItemCount() {
            return tags.size();
        }
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView detail;
        final TextView battery;
        final MaterialButton add;

        Row(final View view) {
            super(view);
            name = view.findViewById(R.id.ap_name);
            detail = view.findViewById(R.id.ap_detail);
            battery = view.findViewById(R.id.ap_battery);
            add = view.findViewById(R.id.ap_add);
        }
    }
}
