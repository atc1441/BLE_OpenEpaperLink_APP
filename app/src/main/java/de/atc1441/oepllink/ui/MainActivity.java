package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.ble.LinkManager;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.AppPrefs;
import de.atc1441.oepllink.core.DisplayOrder;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.Permissions;
import de.atc1441.oepllink.net.ApTransport;
import de.atc1441.oepllink.net.AppUpdates;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLStatusStore;
import de.atc1441.oepllink.oepl.OEPLTagTypes;
import de.atc1441.oepllink.service.OeplService;
import de.atc1441.oepllink.service.UpdateCheck;
import de.atc1441.oepllink.service.UpdateScheduler;

/**
 * The displays the app looks after, newest first - the screen the app opens on.
 * <p>
 * Each one shows the picture it was last given, because that is what somebody checking on a
 * panel actually wants to compare against the wall, and the two figures that say whether it is
 * still alive: when it was last heard of its own accord, and what its cell is down to.
 */
public class MainActivity extends BaseActivity {

    private RecyclerView list;
    private View empty;
    private SwipeRefreshLayout refresh;
    private final Adapter adapter = new Adapter();

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_displays);
        setTitle(R.string.app_name);

        list = findViewById(R.id.displays_list);
        empty = findViewById(R.id.displays_empty);
        refresh = findViewById(R.id.displays_refresh);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        dragging.attachToRecyclerView(list);

        findViewById(R.id.displays_empty_add).setOnClickListener(v ->
                startActivity(new Intent(this, PairActivity.class)));
        refresh.setOnRefreshListener(() -> {
            for (final OeplDisplay display : Displays.all()) {
                UpdateScheduler.requestUpdateNow(this, display);
            }
            refresh.postDelayed(() -> refresh.setRefreshing(false), 1200);
        });

        // The permissions are asked for here rather than at the first scan: without them the app
        // can neither hear a display nor keep its own notification, and a person who has just
        // installed it is the one moment where asking is not an interruption.
        if (!Permissions.hasNotifications(this)) {
            Permissions.askForNotifications(this);
        }
        OeplService.start(this);
        UpdateCheck.schedule(this);
    }

    /**
     * Asks about a newer build when the last answer has gone stale, which is what opening the
     * app counts as. The job does the same every few hours; this is for the person who opens
     * the app after a week and would otherwise wait for the next slot.
     */
    private void lookForANewerBuild() {
        // What is already known is said at once, without asking anybody: the answer may have
        // come in hours ago, while the app was shut.
        final AppUpdates.Release known = AppUpdates.pending(this);
        if (known != null && !AppUpdates.quietAbout(known.version)) {
            tellAboutIt(known);
            return;
        }
        if (!AppUpdates.worthAsking()) {
            return;
        }
        new Thread(() -> {
            final AppUpdates.Release release = UpdateCheck.look(getApplicationContext(), false);
            if (release == null || AppUpdates.quietAbout(release.version)) {
                return;
            }
            runOnUiThread(() -> tellAboutIt(release));
        }, "update-check").start();
    }

    private void tellAboutIt(final AppUpdates.Release release) {
        runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                UpdateUi.offer(this, release);
        });
    }



    @Override
    public boolean onCreateOptionsMenu(final Menu menu) {
        final MenuItem sort = menu.add(R.string.sort_title);
        sort.setIcon(R.drawable.ic_sort);
        sort.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        sort.setOnMenuItemClickListener(item -> {
            askForOrder();
            return true;
        });
        return true;
    }

    /**
     * Asks how the list should run. The modes sit in one dialog with the favourites switch
     * under them, because the two belong together: the sorting decides the body of the list and
     * the switch decides whether anything is lifted out of it.
     */
    private void askForOrder() {
        final String[] keys = {DisplayOrder.MANUAL, DisplayOrder.NAME, DisplayOrder.UPDATED,
                DisplayOrder.HEARD, DisplayOrder.SIGNAL, DisplayOrder.BATTERY};
        final String[] labels = {getString(R.string.sort_manual), getString(R.string.sort_name),
                getString(R.string.sort_updated), getString(R.string.sort_heard),
                getString(R.string.sort_signal), getString(R.string.sort_battery)};
        int checked = 0;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(AppPrefs.displayOrder())) {
                checked = i;
            }
        }
        final android.widget.CheckBox favourites = new android.widget.CheckBox(this);
        favourites.setText(R.string.sort_favourites_first);
        favourites.setChecked(AppPrefs.favouritesFirst());
        final int pad = Math.round(getResources().getDisplayMetrics().density * 20);
        final FrameLayoutWithPadding wrapper = new FrameLayoutWithPadding(this, pad);
        wrapper.addView(favourites);
        final int[] choice = {checked};
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.sort_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> choice[0] = which)
                .setView(wrapper)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    AppPrefs.setDisplayOrder(keys[choice[0]]);
                    AppPrefs.setFavouritesFirst(favourites.isChecked());
                    adapter.reload();
                    buildMenu();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /**
     * Dragging a card to another place, which only means anything in the manual order: in every
     * other one the list would spring back as soon as it was drawn again, so the handle is not
     * offered there at all.
     */
    private final ItemTouchHelper dragging = new ItemTouchHelper(
            new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
                @Override
                public boolean isLongPressDragEnabled() {
                    return adapter.draggable();
                }

                @Override
                public boolean onMove(@NonNull final RecyclerView view,
                        @NonNull final RecyclerView.ViewHolder held,
                        @NonNull final RecyclerView.ViewHolder target) {
                    adapter.swap(held.getBindingAdapterPosition(),
                            target.getBindingAdapterPosition());
                    return true;
                }

                @Override
                public void clearView(@NonNull final RecyclerView view,
                        @NonNull final RecyclerView.ViewHolder held) {
                    super.clearView(view, held);
                    // Written down once the finger lifts rather than on every step, so a drag
                    // across the whole list is one write instead of a dozen.
                    final int position = held.getBindingAdapterPosition();
                    final OeplDisplay moved = adapter.at(position);
                    if (moved != null) {
                        Displays.move(MainActivity.this, moved.getAddress(), position);
                        buildMenu();
                    }
                }

                @Override
                public void onSwiped(@NonNull final RecyclerView.ViewHolder held,
                        final int direction) {
                    // nothing is swiped away here; removing a display asks first
                }
            });

    @Override
    protected void onResume() {
        super.onResume();
        adapter.reload();
        updateEmptyState();
        lookForANewerBuild();
    }

    @Override
    protected void onDisplaysChanged() {
        adapter.reload();
        updateEmptyState();
    }

    private void updateEmptyState() {
        final boolean nothing = Displays.count() == 0;
        empty.setVisibility(nothing ? View.VISIBLE : View.GONE);
        refresh.setVisibility(nothing ? View.GONE : View.VISIBLE);
    }

    // ------------------------------------------------------------------ the list

    private class Adapter extends RecyclerView.Adapter<Holder> {
        private final List<OeplDisplay> items = new ArrayList<>(DisplayOrder.sorted(null));

        void reload() {
            items.clear();
            items.addAll(DisplayOrder.sorted(MainActivity.this));
            notifyDataSetChanged();
        }

        /** Whether a card may be dragged, which only the manual order allows. */
        boolean draggable() {
            return DisplayOrder.MANUAL.equals(AppPrefs.displayOrder());
        }

        /** Carries a drag one step, so the list follows the finger. */
        void swap(final int from, final int to) {
            if (from < 0 || to < 0 || from >= items.size() || to >= items.size()) {
                return;
            }
            items.add(to, items.remove(from));
            notifyItemMoved(from, to);
        }

        OeplDisplay at(final int position) {
            return position >= 0 && position < items.size() ? items.get(position) : null;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull final ViewGroup parent, final int type) {
            return new Holder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_display_card, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull final Holder holder, final int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private class Holder extends RecyclerView.ViewHolder {
        private final TextView name;
        private final TextView panel;
        private final TextView state;
        private final TextView detail;
        private final ImageView preview;
        private final LinearProgressIndicator progress;
        private final LinearProgressIndicator battery;
        private final View dot;
        private final View star;
        private final View frame;

        Holder(final View view) {
            super(view);
            name = view.findViewById(R.id.card_name);
            panel = view.findViewById(R.id.card_panel);
            state = view.findViewById(R.id.card_state);
            detail = view.findViewById(R.id.card_detail);
            preview = view.findViewById(R.id.card_preview);
            progress = view.findViewById(R.id.card_progress);
            frame = view.findViewById(R.id.card_frame);
            battery = view.findViewById(R.id.card_battery);
            // Material draws a short mark at the far end of the track to say where full is.
            // On a bar this thin it reads as a speck of dirt beside the line, not as a scale.
            battery.setTrackStopIndicatorSize(0);
            dot = view.findViewById(R.id.card_dot);
            star = view.findViewById(R.id.card_star);
        }

        void bind(final OeplDisplay display) {
            final SharedPreferences prefs =
                    App.getDeviceSpecificSharedPrefs(display.getAddress());
            name.setText(display.getAliasOrName());
            star.setVisibility(display.isFavourite() ? View.VISIBLE : View.GONE);
            panel.setText(panelLine(prefs, display));

            final boolean busy = display.isBusy();
            final boolean connecting = LinkManager.sessionOf(display.getAddress()) != null
                    && !LinkManager.isConnected(display.getAddress());
            progress.setVisibility(busy || connecting ? View.VISIBLE : View.GONE);
            if (busy) {
                state.setText(R.string.list_sending);
            } else if (connecting) {
                state.setText(R.string.list_connecting);
            } else {
                final long updated = prefs.getLong(OEPLPrefs.LAST_UPDATE_MILLIS, 0L);
                state.setText(updated > 0
                        ? getString(R.string.list_updated, Ago.of(MainActivity.this, updated))
                        : getString(R.string.list_never_updated));
            }
            detail.setText(detailLine(prefs, display));
            health(prefs, display, busy || connecting);

            final Bitmap bitmap = OEPLStatusStore.readPreview(MainActivity.this,
                    display.getAddress());
            if (bitmap != null) {
                preview.setImageBitmap(bitmap);
                shapeFrame(bitmap.getWidth(), bitmap.getHeight());
            } else {
                preview.setImageResource(R.drawable.ic_display);
                final int[] panel = panelSize(prefs);
                shapeFrame(panel[0], panel[1]);
            }

            itemView.setOnClickListener(v ->
                    open(DisplayInfoActivity.class, display.getAddress()));
            itemView.findViewById(R.id.card_update).setOnClickListener(v -> {
                UpdateScheduler.requestUpdateNow(MainActivity.this, display);
                Notify.toast(getString(R.string.oepl_info_queued), 2000, Notify.INFO);
            });
            itemView.findViewById(R.id.card_settings).setOnClickListener(v ->
                    open(DisplaySettingsActivity.class, display.getAddress()));
            itemView.findViewById(R.id.card_more).setOnClickListener(v -> more(v, display));
        }

        /** Whether a model name already spells out the panel it is, in any of the usual ways. */
        private boolean saysItsSize(final String name, final int width, final int height) {
            if (name == null) {
                return false;
            }
            final String flat = name.replace(" ", "").toLowerCase(Locale.ROOT);
            return flat.contains(width + "x" + height) || flat.contains(height + "x" + width);
        }

        /**
         * Gives the little frame the panel's own proportions.
         * <p>
         * It used to be one fixed box for every display, and a picture of a nine inch panel
         * then sat in it next to a picture of a price label at the same size and the same
         * shape. Which is the long thin one and which the big one is the first thing to know
         * about a list of panels, and it was the one thing the pictures did not say. Now the
         * frame is as large as it may be on its longer side and in proportion on the other,
         * so the shapes differ before the contents are read at all.
         */
        private void shapeFrame(final int width, final int height) {
            if (width <= 0 || height <= 0) {
                return;
            }
            final float density = getResources().getDisplayMetrics().density;
            final float mostWide = 120f * density;
            final float mostHigh = 96f * density;
            final float scale = Math.min(mostWide / width, mostHigh / height);
            final android.view.ViewGroup.LayoutParams params = frame.getLayoutParams();
            params.width = Math.max(Math.round(24 * density), Math.round(width * scale));
            params.height = Math.max(Math.round(24 * density), Math.round(height * scale));
            frame.setLayoutParams(params);
        }

        /**
         * The panel this display has, in the orientation its card is read in. Only wanted
         * before the first picture exists; after that the picture itself says.
         */
        private int[] panelSize(final SharedPreferences prefs) {
            final int hardware = prefs.getInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, -1);
            final OEPLTagTypes.TagType type = hardware >= 0
                    ? OEPLTagTypes.byHardwareType(hardware) : null;
            if (type != null) {
                return new int[]{type.width, type.height};
            }
            final int width = prefs.getInt(OEPLPrefs.PANEL_WIDTH, -1);
            final int height = prefs.getInt(OEPLPrefs.PANEL_HEIGHT, -1);
            return width > 0 && height > 0 ? new int[]{width, height} : new int[]{4, 3};
        }

        /**
         * The mark in front of the name and the line under it: whether this panel is still
         * being kept up, and how much is left in its cell.
         * <p>
         * Both say in a glance what the two lines of text above them say in words, and a list
         * of panels is a thing people glance at. The mark goes by the one thing that matters -
         * whether the last attempts got through - rather than by the hour, because a panel
         * that only updates once a day is not in trouble for being a day old.
         */
        private void health(final SharedPreferences prefs, final OeplDisplay display,
                            final boolean working) {
            final int failures = prefs.getInt(OEPLStatusStore.CONSECUTIVE_FAILURES, 0);
            final long updated = prefs.getLong(OEPLPrefs.LAST_UPDATE_MILLIS, 0L);
            final int mark;
            if (working) {
                mark = R.color.mark_working;
            } else if (failures >= 3) {
                mark = R.color.mark_failing;
            } else if (failures > 0 || updated == 0L) {
                mark = R.color.mark_watch;
            } else {
                mark = R.color.mark_fine;
            }
            dot.getBackground().setTint(
                    androidx.core.content.ContextCompat.getColor(MainActivity.this, mark));

            final int millivolts = prefs.getInt(OEPLPrefs.LAST_BATTERY_MV, -1);
            if (millivolts <= 0) {
                // never asked, or asked and not answered - a bar at nothing would read as an
                // empty cell, which is a different thing from an unknown one
                battery.setVisibility(View.GONE);
                return;
            }
            final int percent = OEPLPrefs.batteryPercent(millivolts);
            battery.setVisibility(View.VISIBLE);
            battery.setProgressCompat(Math.max(1, percent), false);
            battery.setIndicatorColor(androidx.core.content.ContextCompat.getColor(
                    MainActivity.this,
                    percent <= 15 ? R.color.mark_failing : R.color.mark_working));
        }

        /** What the panel is, as far as anything knows: its model, its size and its colours. */
        private String panelLine(final SharedPreferences prefs, final OeplDisplay display) {
            final int hardware = prefs.getInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, -1);
            final OEPLTagTypes.TagType type = hardware >= 0
                    ? OEPLTagTypes.byHardwareType(hardware) : null;
            final int width = prefs.getInt(OEPLPrefs.PANEL_WIDTH, -1);
            final int height = prefs.getInt(OEPLPrefs.PANEL_HEIGHT, -1);
            final StringBuilder line = new StringBuilder();
            if (type != null) {
                line.append(type.name);
            } else if (width > 0) {
                line.append(width).append(" x ").append(height);
            } else {
                line.append(display.getAddress());
            }
            // Some model names carry the resolution already - "GFSK10 2.13\" BWR 212x104" -
            // and writing it again after them gave "212x104 . 212 x 104", cut off at the
            // edge of the card.
            final int shownWidth = width > 0 ? width : (type != null ? type.width : -1);
            final int shownHeight = width > 0 ? height : (type != null ? type.height : -1);
            if (type != null && shownWidth > 0 && !saysItsSize(type.name, shownWidth, shownHeight)) {
                line.append(" \u00b7 ").append(shownWidth).append(" x ").append(shownHeight);
            }
            return line.toString();
        }

        /** When it last spoke up, and what its cell was at then. */
        private String detailLine(final SharedPreferences prefs, final OeplDisplay display) {
            final StringBuilder line = new StringBuilder();
            if (ApTransport.isAccessPoint(display.getAddress())) {
                // "not heard yet" would be true of this display for ever: the phone has no
                // radio link to it and never will. What it is worth saying instead is how it
                // is reached at all.
                return getString(R.string.ap_transport);
            }
            final long heard = prefs.getLong(OEPLStatusStore.LAST_ADVERT_MILLIS, 0L);
            line.append(heard > 0
                    ? getString(R.string.list_heard, Ago.of(MainActivity.this, heard))
                    : getString(R.string.list_never_heard));
            // The cell used to be written out here as well, in volts and per cent. The bar
            // under this line now says it, and saying it twice pushed the line onto a second
            // row on every card. The volts are still a tap away, on the display's own page.
            final int rssi = prefs.getInt(OEPLStatusStore.LAST_RSSI, 0);
            if (rssi != 0) {
                line.append(" · ").append(rssi).append(" dBm");
            }
            return line.toString();
        }

        private void more(final View anchor, final OeplDisplay display) {
            final androidx.appcompat.widget.PopupMenu menu =
                    new androidx.appcompat.widget.PopupMenu(MainActivity.this, anchor);
            menu.getMenu().add(R.string.nav_overview).setOnMenuItemClickListener(item -> {
                open(DisplayInfoActivity.class, display.getAddress());
                return true;
            });
            menu.getMenu().add(R.string.nav_design).setOnMenuItemClickListener(item -> {
                open(OEPLDesignPickerActivity.class, display.getAddress());
                return true;
            });
            menu.getMenu().add(R.string.nav_firmware).setOnMenuItemClickListener(item -> {
                open(OEPLFirmwareActivity.class, display.getAddress());
                return true;
            });
            menu.getMenu().add(display.isFavourite()
                            ? R.string.action_unfavourite : R.string.action_favourite)
                    .setOnMenuItemClickListener(item -> {
                        display.setFavourite(!display.isFavourite());
                        Displays.save(MainActivity.this);
                        adapter.reload();
                        buildMenu();
                        return true;
                    });
            menu.getMenu().add(R.string.action_rename).setOnMenuItemClickListener(item -> {
                rename(display);
                return true;
            });
            menu.getMenu().add(R.string.remove_confirm).setOnMenuItemClickListener(item -> {
                confirmRemoval(display);
                return true;
            });
            menu.show();
        }

        private void rename(final OeplDisplay display) {
            final android.widget.EditText field = new android.widget.EditText(MainActivity.this);
            field.setSingleLine(true);
            // The plain name, not the shown one: the bracket that tells two same-named
            // displays apart is the app saying something, and typing it into an alias would
            // make it part of the name itself.
            field.setText(display.getPlainName());
            final int pad = Math.round(getResources().getDisplayMetrics().density * 20);
            final FrameLayoutWithPadding wrapper =
                    new FrameLayoutWithPadding(MainActivity.this, pad);
            wrapper.addView(field);
            new MaterialAlertDialogBuilder(MainActivity.this)
                    .setTitle(R.string.rename_title)
                    .setView(wrapper)
                    .setPositiveButton(R.string.action_save, (dialog, which) -> {
                        display.setAlias(field.getText().toString());
                        Displays.save(MainActivity.this);
                        adapter.reload();
                        buildMenu();
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
        }

        private void confirmRemoval(final OeplDisplay display) {
            new MaterialAlertDialogBuilder(MainActivity.this)
                    .setTitle(getString(R.string.remove_title, display.getAliasOrName()))
                    .setMessage(R.string.remove_body)
                    .setPositiveButton(R.string.remove_confirm, (dialog, which) -> {
                        UpdateScheduler.cancel(MainActivity.this, display.getAddress());
                        LinkManager.disconnect(display.getAddress());
                        Displays.remove(MainActivity.this, display.getAddress());
                        adapter.reload();
                        updateEmptyState();
                        buildMenu();
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
        }
    }

    /** A dialog's text field needs margins of its own; this is the whole of that. */
    private static class FrameLayoutWithPadding extends android.widget.FrameLayout {
        FrameLayoutWithPadding(final android.content.Context context, final int pad) {
            super(context);
            setPadding(pad, pad / 2, pad, 0);
        }
    }
}
