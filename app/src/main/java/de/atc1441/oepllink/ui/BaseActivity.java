package de.atc1441.oepllink.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.LayoutRes;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.navigation.NavigationView;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.AppPrefs;
import de.atc1441.oepllink.core.DisplayOrder;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.service.OeplService;
import de.atc1441.oepllink.net.ApTransport;
import de.atc1441.oepllink.core.OeplDisplay;

/**
 * The frame every screen sits in: a toolbar, the side menu, and the plumbing that keeps both in
 * step with what the displays are doing.
 * <p>
 * The menu is built in code rather than from a resource because what belongs in it depends on
 * what is there: every display the app knows gets a line of its own, and the block of things one
 * can do to a display - its design, its picture, its firmware, its log - only appears on a screen
 * that is about one.
 */
public abstract class BaseActivity extends AppCompatActivity {
    /** Which display a screen is about, when it is about one. */
    public static final String EXTRA_ADDRESS = "oepl_address";

    private DrawerLayout drawer;
    private NavigationView nav;
    private MaterialToolbar toolbar;
    private FrameLayout content;

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            onDisplaysChanged();
            fillNavHeader();
        }
    };

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        applyTheme();
        super.onCreate(state);
        super.setContentView(R.layout.activity_shell);
        drawer = findViewById(R.id.shell_drawer);
        nav = findViewById(R.id.shell_nav);
        toolbar = findViewById(R.id.shell_toolbar);
        content = findViewById(R.id.shell_content);

        // DrawerLayout paints the strip behind the status bar itself, and left alone it uses
        // the theme's primary colour - which in dark mode is a pale blue band over a dark app.
        // The surface colour is what the toolbar under it already uses.
        drawer.setStatusBarBackgroundColor(
                com.google.android.material.color.MaterialColors.getColor(
                        drawer, com.google.android.material.R.attr.colorSurface));

        applyInsets();
        keepTheLeftEdgeForTheMenu();
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayShowTitleEnabled(true);
        }
        toolbar.setNavigationContentDescription(R.string.nav_open_drawer);
        showBackArrow(upIsBack());
        buildMenu();
    }

    /**
     * Gives the menu back the swipe from the left edge.
     * <p>
     * A drawer has always opened by dragging in from the edge, and on a phone with gesture
     * navigation it stopped: the system claims both side edges for its own back gesture and
     * the drag never reaches the app. Android's answer is to say which parts of an edge the
     * app wants for itself, and it allows a couple of hundred density pixels per side.
     * <p>
     * The strip is placed in the lower middle of the screen, where a thumb rests, rather than
     * at the top where the toolbar button already is and where reaching is awkward anyway.
     * Up there the system keeps its gesture, which is the right trade: the menu has a button,
     * and going back must keep working everywhere.
     */
    private void keepTheLeftEdgeForTheMenu() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return; // no system gesture on the edges to take back
        }
        drawer.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, orr, ob) -> {
            final float density = getResources().getDisplayMetrics().density;
            final int width = Math.round(24 * density);
            final int tall = Math.min(Math.round(200 * density), view.getHeight());
            final int top = Math.max(0, (view.getHeight() - tall) * 2 / 3);
            drawer.setSystemGestureExclusionRects(java.util.Collections.singletonList(
                    new android.graphics.Rect(0, top, width, top + tall)));
        });
    }

    /**
     * Keeps the content and the side menu clear of the system's own bars.
     * <p>
     * Android draws an app behind the navigation bar now, which for most screens is what is
     * wanted - a list that scrolls under it looks right. What is not wanted is the last entry of
     * the menu sitting underneath it, unreachable, so the bottom inset becomes padding on the
     * two things that have something at their bottom edge.
     */
    private void applyInsets() {
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(content, (view, insets) -> {
            final androidx.core.graphics.Insets bars = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars());
            view.setPadding(view.getPaddingLeft(), view.getPaddingTop(),
                    view.getPaddingRight(), bars.bottom);
            return insets;
        });
        // The menu is one scrolling list from its header down, so both ends need the inset:
        // without the top one an entry scrolls up behind the clock, without the bottom one the
        // last entry sits under the navigation bar and cannot be tapped at all.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(nav, (view, insets) -> {
            final androidx.core.graphics.Insets bars = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars());
            view.setPadding(view.getPaddingLeft(), bars.top,
                    view.getPaddingRight(), bars.bottom);
            return insets;
        });
    }

    /** Light, dark, or whatever the phone is doing. */
    private void applyTheme() {
        switch (AppPrefs.theme()) {
            case "light":
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case "dark":
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            default:
                AppCompatDelegate.setDefaultNightMode(
                        AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    /**
     * Whether the toolbar's button goes back rather than opening the menu. A screen that was
     * reached from another screen of the same display - the picture, the log - is a step rather
     * than a destination, and the menu is reachable from the one behind it.
     */
    protected boolean upIsBack() {
        return false;
    }

    @Override
    public void setContentView(@LayoutRes final int layout) {
        content.removeAllViews();
        LayoutInflater.from(this).inflate(layout, content, true);
        holdToAColumn();
    }

    @Override
    public void setContentView(final View view) {
        content.removeAllViews();
        content.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        holdToAColumn();
    }

    /**
     * Whether this screen wants its content held to a column when the phone is lying down.
     * <p>
     * Nearly all of them do: a row of label and value pulled across a screen twice as wide as
     * it is tall is read by travelling from one side to the other, and a paragraph that wide
     * loses its place at every line. A screen that puts two things side by side instead - the
     * editor, with the panel beside its elements - says no, because it is using the width.
     */
    protected boolean contentIsAColumn() {
        return true;
    }

    /**
     * Holds the content to a readable width and centres it, when there is more width than it
     * can use. In portrait the limit is nought, which means no limit at all, so nothing here
     * changes a phone held upright.
     */
    private void holdToAColumn() {
        if (!contentIsAColumn() || content.getChildCount() != 1) {
            return;
        }
        final int most = getResources().getDimensionPixelSize(R.dimen.content_most_wide);
        if (most <= 0) {
            return;
        }
        final View child = content.getChildAt(0);
        final FrameLayout.LayoutParams params =
                (FrameLayout.LayoutParams) child.getLayoutParams();
        params.width = Math.min(most, getResources().getDisplayMetrics().widthPixels);
        params.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        child.setLayoutParams(params);
    }

    protected ViewGroup contentFrame() {
        return content;
    }

    protected MaterialToolbar toolbar() {
        return toolbar;
    }

    /**
     * Names the screen in the toolbar, with the display it is about underneath. Every screen
     * that belongs to one panel says which one, because a household with four of them makes
     * "Firmware" on its own a question rather than a heading.
     */
    protected void setScreenTitle(final int titleRes) {
        setTitle(titleRes);
        final OeplDisplay display = display();
        if (getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle(display == null ? null : display.getAliasOrName());
        }
    }

    /** The display this screen is about, or null when it is about the app as a whole. */
    @Nullable
    protected OeplDisplay display() {
        return Displays.byAddress(getIntent().getStringExtra(EXTRA_ADDRESS));
    }

    @Nullable
    protected String address() {
        final OeplDisplay display = display();
        return display == null ? null : display.getAddress();
    }

    @Override
    protected void onStart() {
        super.onStart();
        final LocalBroadcastManager local = LocalBroadcastManager.getInstance(this);
        local.registerReceiver(changes, new IntentFilter(OeplDisplay.ACTION_CHANGED));
        local.registerReceiver(changes, new IntentFilter(Displays.ACTION_LIST_CHANGED));
        fillNavHeader();
        buildMenu();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // On a first run the service is started before notifications are allowed, and Android
        // refuses it the foreground. Coming back from that dialog lands here, so this is where
        // it gets asked again; when the service is already in the foreground this does nothing.
        if (!OeplService.isInForeground()) {
            OeplService.start(this);
        }
    }

    @Override
    protected void onStop() {
        try {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(changes);
        } catch (final Exception ignored) {
            // never registered, which happens when onCreate bailed out early
        }
        super.onStop();
    }

    /**
     * Swaps the toolbar's menu button for a back arrow, for a screen that is a step inside
     * another rather than a place of its own - a sub-screen of the settings, say.
     */
    protected void showBackArrow(final boolean back) {
        toolbar.setNavigationIcon(back ? R.drawable.ic_back : R.drawable.ic_menu_lines);
        toolbar.setNavigationOnClickListener(v -> {
            if (back) {
                onBackPressed();
            } else {
                drawer.openDrawer(nav);
            }
        });
    }

    /** A screen that shows live figures overrides this to pick them up again. */
    protected void onDisplaysChanged() {
    }

    // ------------------------------------------------------------------ the side menu

    private void fillNavHeader() {
        final View header = nav.getHeaderCount() > 0 ? nav.getHeaderView(0) : null;
        if (header == null) {
            return;
        }
        final TextView subtitle = header.findViewById(R.id.nav_header_subtitle);
        final int count = Displays.count();
        subtitle.setText(getResources().getQuantityString(
                R.plurals.service_displays, count, count));
    }

    /**
     * Builds the whole menu from what the app currently knows. Called again whenever a display
     * is added or removed, so a panel that has just been found is in the menu at once.
     */
    protected void buildMenu() {
        final Menu menu = nav.getMenu();
        menu.clear();
        final OeplDisplay current = display();

        final android.view.SubMenu displays = menu.addSubMenu(R.string.nav_displays);
        // The same order the list uses, so the menu and the list never disagree about which
        // panel comes first.
        for (final OeplDisplay display : DisplayOrder.sorted(this)) {
            final MenuItem item = displays.add(display.getAliasOrName());
            // the symbol says how this one is reached, which is the only thing about a panel
            // that changes what every other screen can offer for it
            item.setIcon(display.isFavourite() ? R.drawable.ic_star
                    : ApTransport.isAccessPoint(display.getAddress())
                            ? R.drawable.ic_wifi : R.drawable.ic_display);
            item.setCheckable(true);
            item.setChecked(current != null
                    && current.getAddress().equals(display.getAddress())
                    && this instanceof DisplayInfoActivity);
            item.setOnMenuItemClickListener(clicked -> {
                drawer.closeDrawers();
                open(DisplayInfoActivity.class, display.getAddress());
                return true;
            });
        }
        final MenuItem add = displays.add(R.string.nav_add);
        add.setIcon(R.drawable.ic_add);
        add.setOnMenuItemClickListener(clicked -> {
            drawer.closeDrawers();
            startActivity(new Intent(this, PairActivity.class));
            return true;
        });
        final MenuItem fromAp = displays.add(R.string.ap_add_title);
        fromAp.setIcon(R.drawable.ic_wifi);
        fromAp.setOnMenuItemClickListener(clicked -> {
            drawer.closeDrawers();
            startActivity(new Intent(this, ApActivity.class));
            return true;
        });

        if (current != null) {
            final android.view.SubMenu own = menu.addSubMenu(current.getAliasOrName());
            section(own, R.string.nav_overview, R.drawable.ic_info,
                    DisplayInfoActivity.class, current.getAddress());
            section(own, R.string.nav_design, R.drawable.ic_design,
                    OEPLDesignPickerActivity.class, current.getAddress());
            section(own, R.string.nav_picture, R.drawable.ic_image,
                    OEPLImageActivity.class, current.getAddress());
            section(own, R.string.nav_settings, R.drawable.ic_settings,
                    DisplaySettingsActivity.class, current.getAddress());
            // The rest of this list is the Bluetooth link: a command sent down it, a firmware
            // written over it, a log of it. A display that is served through an access point
            // has none of that, and offering a button that could only fail is worse than not
            // offering it.
            if (!ApTransport.isAccessPoint(current.getAddress())) {
                section(own, R.string.nav_tools, R.drawable.ic_tools,
                        OEPLToolsActivity.class, current.getAddress());
                section(own, R.string.nav_blink, R.drawable.ic_led,
                        OEPLBlinkActivity.class, current.getAddress());
                section(own, R.string.nav_firmware, R.drawable.ic_firmware,
                        OEPLFirmwareActivity.class, current.getAddress());
            }
            section(own, R.string.nav_log, R.drawable.ic_log,
                    OEPLLogActivity.class, current.getAddress());
        }

        final android.view.SubMenu app = menu.addSubMenu(R.string.app_name);
        section(app, R.string.nav_designs, R.drawable.ic_design,
                DesignsActivity.class, current == null ? null : current.getAddress());
        // what the panels show that is not about one panel: headlines, prices, polls, pollen
        section(app, R.string.nav_content, R.drawable.ic_news,
                ContentSettingsActivity.class, null);
        section(app, R.string.nav_app_settings, R.drawable.ic_settings,
                AppSettingsActivity.class, null);
        section(app, R.string.nav_background, R.drawable.ic_shield,
                HealthActivity.class, null);
        section(app, R.string.nav_about, R.drawable.ic_info,
                AboutActivity.class, null);
        // Last, and reachable without a display being picked first: the firmware screen lists
        // every display with a tick box, so writing new firmware to a roomful of them is one
        // trip rather than one trip per display.
        section(app, R.string.nav_firmware_all, R.drawable.ic_firmware,
                OEPLFirmwareActivity.class, null);
    }

    private void section(final android.view.SubMenu menu, final int title, final int icon,
                         final Class<?> target, @Nullable final String address) {
        final MenuItem item = menu.add(title);
        item.setIcon(icon);
        item.setCheckable(true);
        item.setChecked(target.equals(getClass()));
        item.setOnMenuItemClickListener(clicked -> {
            drawer.closeDrawers();
            if (!target.equals(getClass())) {
                open(target, address);
            }
            return true;
        });
    }

    protected void open(final Class<?> target, @Nullable final String address) {
        final Intent intent = new Intent(this, target);
        if (address != null) {
            intent.putExtra(EXTRA_ADDRESS, address);
        }
        startActivity(intent);
    }

    @Override
    public void onBackPressed() {
        if (drawer != null && drawer.isDrawerOpen(nav)) {
            drawer.closeDrawers();
            return;
        }
        super.onBackPressed();
    }
}
