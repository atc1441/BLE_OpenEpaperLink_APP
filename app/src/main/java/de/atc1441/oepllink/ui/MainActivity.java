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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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
import de.atc1441.oepllink.oepl.Silence;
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

    /**
     * Set on the intent behind the "there is a newer build" notification, so that tapping it
     * lands on the offer to fetch the file rather than on a release page in a browser.
     * <p>
     * Somebody who taps that notification has already decided to deal with it; sending them to
     * GitHub makes them find the right file themselves and then repeat the decision in the app.
     */
    public static final String EXTRA_SHOW_UPDATE = "de.atc1441.oepllink.SHOW_UPDATE";

    private RecyclerView list;
    private View empty;
    private SwipeRefreshLayout refresh;
    private final Adapter adapter = new Adapter();

    /**
     * The displays ticked for one of the things that is done to several at once, or null when
     * the list is in its ordinary state.
     * <p>
     * Kept as addresses rather than as the display objects, because the list behind them is
     * rebuilt from scratch on every change - a connection coming up, a panel answering - and a
     * tick that was held against an object would be lost at the next redraw.
     */
    @Nullable
    private Set<String> picked;

    @Override
    protected boolean contentIsAColumn() {
        // The list of displays uses the width instead: lying down it stands in two columns,
        // which is four cards in front of you rather than one and a half.
        return false;
    }

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_displays);
        setTitle(R.string.app_name);

        list = findViewById(R.id.displays_list);
        empty = findViewById(R.id.displays_empty);
        refresh = findViewById(R.id.displays_refresh);
        // One column upright, two lying down: the number comes from the resources, so it
        // follows the screen rather than a guess made here.
        final int columns = getResources().getInteger(R.integer.display_columns);
        list.setLayoutManager(columns > 1
                ? new androidx.recyclerview.widget.GridLayoutManager(this, columns)
                : new LinearLayoutManager(this));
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
        if (updateWasTapped()) {
            return;
        }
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

    /**
     * Deals with an opening that came from the update notification: the offer goes up straight
     * away, whatever the app had decided to keep quiet about. A tap on that notification is the
     * plainest way there is of asking to be shown it.
     *
     * @return whether it was such an opening and has been dealt with here
     */
    private boolean updateWasTapped() {
        final Intent intent = getIntent();
        if (intent == null || !intent.getBooleanExtra(EXTRA_SHOW_UPDATE, false)) {
            return false;
        }
        // Once: coming back to this screen later must not put the dialog up again.
        intent.removeExtra(EXTRA_SHOW_UPDATE);
        Notify.removeNotification(UpdateCheck.NOTIFICATION_ID, this);
        AppUpdates.askAgain();
        final AppUpdates.Release release = AppUpdates.pending(this);
        if (release == null) {
            // Installed in the meantime, or the answer has been forgotten; either way there is
            // nothing left to offer, and the ordinary check can have its turn.
            return false;
        }
        tellAboutIt(release);
        return true;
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
        if (picked != null) {
            final MenuItem all = menu.add(everythingIsPicked()
                    ? R.string.action_select_none : R.string.action_select_all);
            all.setIcon(R.drawable.ic_check);
            all.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            all.setOnMenuItemClickListener(item -> {
                if (everythingIsPicked()) {
                    picked.clear();
                } else {
                    for (final OeplDisplay display : Displays.all()) {
                        picked.add(display.getAddress());
                    }
                }
                pickingChanged();
                return true;
            });

            final MenuItem remove = menu.add(R.string.remove_confirm);
            remove.setIcon(R.drawable.ic_delete);
            remove.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            remove.setEnabled(!picked.isEmpty());
            remove.setOnMenuItemClickListener(item -> {
                confirmRemovingPicked();
                return true;
            });
            return true;
        }

        final MenuItem select = menu.add(R.string.action_select);
        select.setIcon(R.drawable.ic_check);
        select.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        select.setEnabled(Displays.count() > 0);
        select.setOnMenuItemClickListener(item -> {
            startPicking(null);
            return true;
        });

        final MenuItem sort = menu.add(R.string.sort_title);
        sort.setIcon(R.drawable.ic_sort);
        sort.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        sort.setOnMenuItemClickListener(item -> {
            askForOrder();
            return true;
        });
        return true;
    }

    // ------------------------------------------------------- picking several out at once

    /**
     * Turns the list into a list of ticks.
     * <p>
     * Removing displays one at a time means a menu, an entry and a dialog for each, which is
     * three taps and a read for every panel - fine for one, tiresome for the half dozen that
     * come off the wall together when a shelf is cleared. Here they are ticked and go in one
     * go, with one question asked once.
     *
     * @param first the display the mode was started from, ticked straight away, or null when
     *              it was started from the toolbar and nothing is ticked yet
     */
    private void startPicking(@Nullable final String first) {
        picked = new LinkedHashSet<>();
        if (first != null) {
            picked.add(first);
        }
        pickingChanged();
    }

    private void stopPicking() {
        picked = null;
        pickingChanged();
    }

    private void togglePick(final String address) {
        if (picked == null) {
            return;
        }
        if (!picked.remove(address)) {
            picked.add(address);
        }
        pickingChanged();
    }

    private boolean everythingIsPicked() {
        return picked != null && !picked.isEmpty() && picked.size() >= Displays.count();
    }

    /** Puts the whole screen in step with whatever is ticked. */
    private void pickingChanged() {
        if (picked == null) {
            setTitle(R.string.app_name);
        } else {
            setTitle(getResources().getQuantityString(
                    R.plurals.selected_count, picked.size(), picked.size()));
        }
        // Pulling the list down fetches every display; while panels are being ticked that is
        // both unwanted and in the way of the gesture.
        refresh.setEnabled(picked == null);
        showBackArrow(picked != null);
        invalidateOptionsMenu();
        adapter.notifyDataSetChanged();
    }

    /**
     * Asks once for all of them, and names a few.
     * <p>
     * The dialog for a single display says which one it is about, and that is the whole of the
     * safety in it. Ticking six and being asked about "6 displays" would throw that away, so
     * the names are in the question - up to a point, after which the rest is counted rather
     * than listed, because a dialog nobody can read to the end is no safer than one that says
     * nothing.
     */
    private void confirmRemovingPicked() {
        if (picked == null || picked.isEmpty()) {
            return;
        }
        final List<String> going = new ArrayList<>(picked);
        new MaterialAlertDialogBuilder(this)
                .setTitle(getResources().getQuantityString(
                        R.plurals.remove_many_title, going.size(), going.size()))
                .setMessage(getString(R.string.remove_many_body, namesOf(going),
                        getString(R.string.remove_body)))
                .setPositiveButton(R.string.remove_confirm, (dialog, which) -> {
                    for (final String address : going) {
                        UpdateScheduler.cancel(MainActivity.this, address);
                        LinkManager.disconnect(address);
                        Displays.remove(MainActivity.this, address);
                    }
                    Notify.toast(getResources().getQuantityString(
                            R.plurals.remove_many_done, going.size(), going.size()),
                            3000, Notify.INFO);
                    stopPicking();
                    adapter.reload();
                    updateEmptyState();
                    buildMenu();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** The picked displays by name, the tail of a long list counted rather than spelled out. */
    private String namesOf(final List<String> addresses) {
        final int most = 6;
        final StringBuilder names = new StringBuilder();
        for (int i = 0; i < addresses.size() && i < most; i++) {
            final OeplDisplay display = Displays.byAddress(addresses.get(i));
            if (display == null) {
                continue;
            }
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(display.getAliasOrName());
        }
        final int rest = addresses.size() - most;
        if (rest > 0) {
            names.append(' ').append(getResources().getQuantityString(
                    R.plurals.remove_many_rest, rest, rest));
        }
        return names.toString();
    }

    @Override
    public void onBackPressed() {
        if (picked != null) {
            stopPicking();
            return;
        }
        super.onBackPressed();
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
                public int getMovementFlags(@NonNull final RecyclerView view,
                        @NonNull final RecyclerView.ViewHolder held) {
                    // In two columns a card's neighbour is as often beside it as under it,
                    // and a drag that may only go up and down cannot reach it.
                    final boolean grid = view.getLayoutManager()
                            instanceof androidx.recyclerview.widget.GridLayoutManager;
                    final int drag = grid
                            ? ItemTouchHelper.UP | ItemTouchHelper.DOWN
                                    | ItemTouchHelper.START | ItemTouchHelper.END
                            : ItemTouchHelper.UP | ItemTouchHelper.DOWN;
                    return makeMovementFlags(drag, 0);
                }

                @Override
                public boolean isLongPressDragEnabled() {
                    // In the manual order a long press is how a card is picked up and moved,
                    // and that stays. Everywhere else it has nothing to do, so it is what
                    // starts the ticking - and while ticking is on, nothing drags.
                    return picked == null && adapter.draggable();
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
    protected void onNewIntent(final Intent intent) {
        super.onNewIntent(intent);
        // The screen is already open - which is the usual case for a notification tap - so the
        // new intent has to replace the one the activity was started with, or nothing below
        // would ever see it.
        setIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        adapter.reload();
        updateEmptyState();
        lookForANewerBuild();
    }

    @Override
    protected void onDisplaysChanged() {
        if (picked != null) {
            // A display can go while it is ticked - removed from another screen, or the last
            // one of them removed here - and a tick on something that no longer exists would
            // keep the count wrong and the remove button live.
            final Set<String> alive = new LinkedHashSet<>();
            for (final String address : picked) {
                if (Displays.byAddress(address) != null) {
                    alive.add(address);
                }
            }
            picked = alive;
            if (Displays.count() == 0) {
                picked = null;
            }
            pickingChanged();
        }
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
        private final android.widget.CheckBox check;
        private final View actions;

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
            check = view.findViewById(R.id.card_check);
            actions = view.findViewById(R.id.card_actions);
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
            // How long it has been since anything was heard of this display, which is the one
            // thing a list of panels cannot show by itself: a card that went stale last week
            // looks exactly like one that was drawn ten minutes ago.
            final Silence.Level quiet = busy || connecting
                    ? Silence.Level.FINE : Silence.of(prefs);
            detail.setText(detailLine(prefs, display, quiet));
            detail.setTextColor(quiet.worthMarking()
                    ? androidx.core.content.ContextCompat.getColor(MainActivity.this,
                            Silence.colour(quiet))
                    : com.google.android.material.color.MaterialColors.getColor(detail,
                            android.R.attr.textColorSecondary));
            health(prefs, display, busy || connecting, quiet);

            final Bitmap bitmap = OEPLStatusStore.readPreview(MainActivity.this,
                    display.getAddress());
            if (bitmap != null) {
                PanelImage.show(preview, bitmap);
                shapeFrame(bitmap.getWidth(), bitmap.getHeight());
            } else {
                preview.setImageResource(R.drawable.ic_display);
                final int[] panel = panelSize(prefs);
                shapeFrame(panel[0], panel[1]);
            }

            final boolean picking = picked != null;
            final boolean ticked = picking && picked.contains(display.getAddress());
            check.setVisibility(picking ? View.VISIBLE : View.GONE);
            check.setChecked(ticked);
            dot.setVisibility(picking ? View.GONE : View.VISIBLE);
            // The row of buttons under a card acts on that one display, which is not what the
            // screen is for while several are being ticked; left there it would be three live
            // buttons on a card whose whole surface means "tick me".
            actions.setVisibility(picking ? View.GONE : View.VISIBLE);
            // The card's own edge carries the mark as well. The dot in front of the name is
            // nine density pixels of colour; on a screen held at arm's length and scrolled
            // past, the outline is what actually gets noticed, and a display that has not been
            // heard from in days has earned being noticed.
            ((com.google.android.material.card.MaterialCardView) itemView).setStrokeColor(
                    ticked || !quiet.worthMarking()
                            ? com.google.android.material.color.MaterialColors.getColor(itemView,
                                    ticked ? androidx.appcompat.R.attr.colorPrimary
                                            : com.google.android.material.R.attr.colorOutlineVariant)
                            : androidx.core.content.ContextCompat.getColor(MainActivity.this,
                                    Silence.colour(quiet)));

            itemView.setOnClickListener(v -> {
                if (picked != null) {
                    togglePick(display.getAddress());
                    return;
                }
                open(DisplayInfoActivity.class, display.getAddress());
            });
            itemView.setOnLongClickListener(v -> {
                if (picked != null) {
                    togglePick(display.getAddress());
                    return true;
                }
                if (adapter.draggable()) {
                    return false; // the card is being picked up to be moved
                }
                startPicking(display.getAddress());
                return true;
            });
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
                            final boolean working, final Silence.Level quiet) {
            final int failures = prefs.getInt(OEPLStatusStore.CONSECUTIVE_FAILURES, 0);
            final long updated = prefs.getLong(OEPLPrefs.LAST_UPDATE_MILLIS, 0L);
            final int mark;
            if (working) {
                mark = R.color.mark_working;
            } else if (failures >= 3 || quiet == Silence.Level.LOST) {
                mark = R.color.mark_failing;
            } else if (failures > 0 || updated == 0L || quiet == Silence.Level.QUIET) {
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
        private String detailLine(final SharedPreferences prefs, final OeplDisplay display,
                                  final Silence.Level quiet) {
            final StringBuilder line = new StringBuilder();
            if (quiet.worthMarking()) {
                // The complaint, not the fact. "Heard 3 d ago" is something a person has to
                // work out the meaning of; "not heard for 3 d" already says it. This comes
                // before the line about the access point below, because which way a display is
                // reached matters rather less once it has stopped being reached at all.
                line.append(getString(quiet == Silence.Level.LOST
                                ? R.string.list_lost : R.string.list_quiet,
                        Ago.span(MainActivity.this, Silence.quietFor(prefs))));
            } else if (ApTransport.isAccessPoint(display.getAddress())) {
                // "not heard yet" would be true of this display for ever: the phone has no
                // radio link to it and never will. What it is worth saying instead is how it
                // is reached at all.
                return getString(R.string.ap_transport);
            } else {
                final long heard = prefs.getLong(OEPLStatusStore.LAST_ADVERT_MILLIS, 0L);
                line.append(heard > 0
                        ? getString(R.string.list_heard, Ago.of(MainActivity.this, heard))
                        : getString(R.string.list_never_heard));
            }
            // The cell used to be written out here as well, in volts and per cent. The bar
            // under this line now says it, and saying it twice pushed the line onto a second
            // row on every card. The volts are still a tap away, on the display's own page.
            // Not while it is quiet: the reading is from whenever it was last heard, and a
            // signal strength printed beside "nothing for three days" reads as if something
            // were still coming in.
            final int rssi = prefs.getInt(OEPLStatusStore.LAST_RSSI, 0);
            if (rssi != 0 && !quiet.worthMarking()) {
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
            // Straight into the editor on the design this panel is showing, when it is one
            // that can be edited. Getting there used to mean the display's page, then the
            // button under the preview; from a list of eight panels that is a long way round
            // to the thing somebody actually wants to change.
            final de.atc1441.oepllink.design.DesignSpec written =
                    de.atc1441.oepllink.design.DesignStore.forContent(MainActivity.this,
                            de.atc1441.oepllink.oepl.OEPLPrefs.contentType(
                                    App.getDeviceSpecificSharedPrefs(display.getAddress())));
            if (written != null) {
                menu.getMenu().add(R.string.oepl_info_edit_design)
                        .setOnMenuItemClickListener(item -> {
                            startActivity(new Intent(MainActivity.this,
                                    DesignEditorActivity.class)
                                    .putExtra(DesignEditorActivity.EXTRA_DESIGN, written.id)
                                    .putExtra(EXTRA_ADDRESS, display.getAddress()));
                            return true;
                        });
            }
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
