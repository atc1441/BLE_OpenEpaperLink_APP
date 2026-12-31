package de.atc1441.oepllink.ui;

import android.os.Bundle;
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

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.ble.TagScanner;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.Permissions;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLTagTypes;
import de.atc1441.oepllink.service.UpdateScheduler;

/**
 * Finds displays and adds them.
 * <p>
 * Everything shown here comes out of the advertisement, so nothing is connected to while looking:
 * the model, the firmware and the cell voltage are all broadcast, and a connection would cost the
 * tag more battery than the whole of adding it. A tag that is asleep is not heard, which is why
 * the screen keeps listening for as long as it is open rather than scanning once.
 */
public class PairActivity extends BaseActivity implements TagScanner.Listener {

    private TagScanner scanner;
    private TextView state;
    private LinearProgressIndicator progress;
    private MaterialButton grant;
    private final Adapter adapter = new Adapter();

    @Override
    protected boolean upIsBack() {
        return true;
    }

    @Override
    protected void onCreate(@Nullable final Bundle savedState) {
        super.onCreate(savedState);
        setContentView(R.layout.activity_pair);
        setTitle(R.string.pair_title);

        state = findViewById(R.id.pair_state);
        progress = findViewById(R.id.pair_progress);
        grant = findViewById(R.id.pair_grant);
        final RecyclerView list = findViewById(R.id.pair_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        grant.setOnClickListener(v -> Permissions.askForBluetooth(this));
        scanner = new TagScanner(this, this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        beginListening();
    }

    @Override
    protected void onPause() {
        scanner.stop();
        super.onPause();
    }

    private void beginListening() {
        if (!Permissions.hasBluetooth(this)) {
            grant.setVisibility(View.VISIBLE);
            progress.setVisibility(View.GONE);
            state.setText(R.string.pair_needs_permission);
            Permissions.askForBluetooth(this);
            return;
        }
        grant.setVisibility(View.GONE);
        if (!scanner.bluetoothReady()) {
            progress.setVisibility(View.GONE);
            state.setText(R.string.pair_needs_bluetooth);
            return;
        }
        progress.setVisibility(View.VISIBLE);
        state.setText(R.string.pair_scanning);
        scanner.start();
        adapter.replace(scanner.results());
    }

    @Override
    public void onRequestPermissionsResult(final int code, @NonNull final String[] permissions,
                                           @NonNull final int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == Permissions.REQUEST_BLUETOOTH) {
            beginListening();
        }
    }

    @Override
    public void onFound(final List<TagScanner.Found> all) {
        adapter.replace(all);
        state.setText(all.isEmpty() ? getString(R.string.pair_none)
                : getString(R.string.pair_scanning));
    }

    @Override
    public void onFailed(final int errorCode) {
        progress.setVisibility(View.GONE);
        state.setText(getString(R.string.pair_stopped) + " (" + errorCode + ")");
    }

    /** Puts a display into the list and starts looking after it straight away. */
    private void add(final TagScanner.Found tag) {
        if (Displays.byAddress(tag.address) != null) {
            Notify.toast(getString(R.string.pair_already, label(tag)), 2500, Notify.INFO);
            return;
        }
        final OeplDisplay display = Displays.add(this, tag.address,
                tag.name != null ? tag.name : tag.address);
        // what the advertisement already told us, so the first card is drawn for the right panel
        if (tag.advertisement != null) {
            OEPLPrefs.storeFromAdvertisement(tag.address, tag.advertisement);
        }
        // and the town the last display was given, which is almost always this one's as well
        OEPLPrefs.seedPlace(tag.address);
        // what it shows until somebody picks something: one of the designs, drawn at random
        final de.atc1441.oepllink.design.DesignSpec first =
                de.atc1441.oepllink.design.FirstDesign.give(this, tag.address);
        // it was heard a second ago - that is how it got into this list at all
        de.atc1441.oepllink.oepl.OEPLStatusStore.recordHeard(tag.address);
        UpdateScheduler.reschedule(this, display);
        UpdateScheduler.requestUpdateNow(this, display);
        Notify.toast(getString(R.string.pair_added, display.getAliasOrName())
                + (first == null ? "" : " - " + getString(R.string.needs_random, first.name)),
                3000, Notify.INFO);
        buildMenu();
        adapter.notifyDataSetChanged();
    }

    private String label(final TagScanner.Found tag) {
        if (tag.name != null && !tag.name.isEmpty()) {
            return tag.name;
        }
        if (tag.advertisement != null && tag.advertisement.hardwareType >= 0) {
            final OEPLTagTypes.TagType type =
                    OEPLTagTypes.byHardwareType(tag.advertisement.hardwareType);
            if (type != null) {
                return type.name;
            }
        }
        return tag.address;
    }

    private class Adapter extends RecyclerView.Adapter<Row> {
        private final List<TagScanner.Found> items = new ArrayList<>();

        void replace(final List<TagScanner.Found> all) {
            items.clear();
            items.addAll(all);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Row onCreateViewHolder(@NonNull final ViewGroup parent, final int type) {
            return new Row(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_pair_row, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull final Row row, final int position) {
            row.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private class Row extends RecyclerView.ViewHolder {
        private final TextView name;
        private final TextView detail;
        private final TextView signal;
        private final MaterialButton add;

        Row(final View view) {
            super(view);
            name = view.findViewById(R.id.pair_name);
            detail = view.findViewById(R.id.pair_detail);
            signal = view.findViewById(R.id.pair_signal);
            add = view.findViewById(R.id.pair_add);
        }

        void bind(final TagScanner.Found tag) {
            name.setText(label(tag));
            detail.setText(tag.address);
            if (tag.advertisement != null) {
                final OEPLTagTypes.TagType type = tag.advertisement.hardwareType >= 0
                        ? OEPLTagTypes.byHardwareType(tag.advertisement.hardwareType) : null;
                signal.setText(getString(R.string.pair_details,
                        tag.advertisement.firmwareVersion,
                        tag.advertisement.batteryMillivolts,
                        type != null ? type.name + ", " + type.width + "x" + type.height
                                : getString(R.string.pair_rssi, tag.rssi)));
            } else {
                signal.setText(getString(R.string.pair_rssi, tag.rssi));
            }
            final boolean known = Displays.byAddress(tag.address) != null;
            add.setEnabled(!known);
            add.setText(known ? R.string.pair_added_short : R.string.pair_add);
            add.setOnClickListener(v -> add(tag));
        }
    }
}
