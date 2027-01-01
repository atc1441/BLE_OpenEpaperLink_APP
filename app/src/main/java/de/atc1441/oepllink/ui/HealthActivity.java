package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.AppPrefs;
import de.atc1441.oepllink.core.CrashLog;
import de.atc1441.oepllink.core.Diagnostics;
import de.atc1441.oepllink.core.Permissions;
import de.atc1441.oepllink.service.NotificationBridge;
import de.atc1441.oepllink.oepl.Silence;
import de.atc1441.oepllink.service.OeplService;

/**
 * Whether Android is actually letting this app do its job.
 * <p>
 * This screen exists because of how this kind of device fails. A display that stops being
 * updated looks like a Bluetooth problem and almost never is: it is an alarm the system was
 * allowed to postpone, a battery optimisation nobody turned off, or a vendor tool that quietly
 * put the app to sleep. Each of those is invisible from inside the app's own settings, so they
 * are read out here, in the order they matter, with the shortest route to each one's switch.
 */
public class HealthActivity extends BaseActivity {

    private LinearLayout items;

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_health);
        setTitle(R.string.health_title);
        items = findViewById(R.id.health_items);
    }

    @Override
    protected void onResume() {
        super.onResume();
        fill();
    }

    private void fill() {
        items.removeAllViews();

        // First, when there is one: a crash is the one thing on this screen that the app itself
        // did wrong, and the trace is worth more than any permission below it.
        if (CrashLog.has(this)) {
            final boolean known = CrashLog.acknowledged(this);
            row(R.string.health_crash, R.string.health_crash_about, R.drawable.ic_warn,
                    known ? State.OPTIONAL : State.MISSING, R.string.health_crash_kept,
                    R.string.health_crash_read,
                    () -> startActivity(new Intent(this, CrashActivity.class)));
        } else {
            // No trace of our own, which is the usual case: the app was killed, frozen or went
            // down in native code, and only Android's record of the last process says so.
            final Diagnostics.Exit exit = Diagnostics.lastExit(this);
            if (exit != null && exit.worthTelling()) {
                row(R.string.health_exit, R.string.health_exit_about, R.drawable.ic_warn,
                        State.OPTIONAL, exitWord(exit.kind), R.string.health_crash_read,
                        () -> startActivity(new Intent(this, CrashActivity.class)));
            }
        }

        quietDisplays();

        row(R.string.health_bluetooth, R.string.health_bluetooth_about, R.drawable.ic_signal,
                Permissions.hasBluetooth(this),
                Permissions.hasBluetooth(this) ? R.string.health_granted : R.string.health_denied,
                () -> Permissions.askForBluetooth(this));

        final boolean exempt = Permissions.ignoresBatteryOptimisation(this);
        row(R.string.health_battery, R.string.health_battery_about, R.drawable.ic_power,
                exempt, exempt ? R.string.health_battery_exempt : R.string.health_missing,
                () -> Permissions.askToIgnoreBatteryOptimisation(this));

        final boolean exact = Permissions.canScheduleExactAlarms(this);
        row(R.string.health_alarms, R.string.health_alarms_about, R.drawable.ic_clock,
                exact, exact ? R.string.health_granted : R.string.health_denied,
                () -> Permissions.askForExactAlarms(this));

        final boolean notifications = Permissions.hasNotifications(this);
        row(R.string.health_notifications, R.string.health_notifications_about,
                R.drawable.ic_bell, notifications,
                notifications ? R.string.health_granted : R.string.health_denied,
                () -> {
                    if (!notifications) {
                        Permissions.askForNotifications(this);
                    } else {
                        Permissions.openNotificationSettings(this);
                    }
                });

        final boolean service = OeplService.isRunning();
        row(R.string.health_service, R.string.health_service_about, R.drawable.ic_display,
                service, service ? R.string.health_service_running
                        : R.string.health_service_stopped,
                () -> {
                    OeplService.start(this);
                    fill();
                });

        // The two below are wanted by some cards and by nothing else, so they are reported
        // rather than demanded: a display showing the weather has no business holding the
        // calendar permission, and saying so is more use than an amber warning that never ends.
        final boolean calendar = Permissions.hasCalendar(this);
        row(R.string.health_calendar, R.string.health_calendar_about, R.drawable.ic_calendar_month,
                calendar ? State.OK : (calendarWanted() ? State.MISSING : State.OPTIONAL),
                calendar ? R.string.health_granted
                        : (calendarWanted() ? R.string.health_denied : R.string.health_not_needed),
                () -> Permissions.askForCalendar(this));

        final boolean listener = NotificationBridge.isGranted(this);
        final boolean wantsNotifications = AppPrefs.readNotifications();
        row(R.string.health_listener, R.string.health_listener_about, R.drawable.ic_bell,
                listener ? State.OK : (wantsNotifications ? State.MISSING : State.OPTIONAL),
                listener ? R.string.health_granted
                        : (wantsNotifications ? R.string.health_denied
                                : R.string.health_not_needed),
                () -> Permissions.openNotificationAccess(this));

        if (Permissions.isSamsung()) {
            // Nothing here can be read: Samsung's own hibernation list is not visible to an app,
            // so this is the one entry that only points at a screen and says what to do there.
            row(R.string.health_samsung, R.string.health_samsung_about, R.drawable.ic_sleep,
                    State.MISSING, R.string.health_unknown,
                    () -> Permissions.openSleepingApps(this));
        }
    }

    /**
     * The displays that have gone quiet, counted up into one line.
     * <p>
     * This screen exists because a display that stops being updated usually has nothing wrong
     * with it, so the panels themselves belong on it: every switch below can be in order and a
     * panel still be hanging there with a flat cell. The line only appears when there is one,
     * and it leads to the list, where the cards say which.
     */
    private void quietDisplays() {
        int quiet = 0;
        int lost = 0;
        for (final de.atc1441.oepllink.core.OeplDisplay display
                : de.atc1441.oepllink.core.Displays.all()) {
            final Silence.Level level = Silence.of(de.atc1441.oepllink.core.App
                    .getDeviceSpecificSharedPrefs(display.getAddress()));
            if (level == Silence.Level.LOST) {
                lost++;
            } else if (level == Silence.Level.QUIET) {
                quiet++;
            }
        }
        if (quiet + lost == 0) {
            return;
        }
        row(R.string.health_quiet, R.string.health_quiet_about, R.drawable.ic_display,
                lost > 0 ? State.MISSING : State.OPTIONAL,
                getResources().getQuantityString(R.plurals.health_quiet_count,
                        quiet + lost, quiet + lost),
                lost > 0 ? ContextCompat.getColor(this, R.color.mark_failing)
                        : ContextCompat.getColor(this, R.color.mark_watch),
                R.string.health_quiet_open,
                () -> startActivity(new Intent(this, MainActivity.class)));
    }

    /** Whether any display is set to show appointments, which is the only reason to ask. */
    private boolean calendarWanted() {
        for (final de.atc1441.oepllink.core.OeplDisplay display
                : de.atc1441.oepllink.core.Displays.all()) {
            if (de.atc1441.oepllink.core.App.getDeviceSpecificSharedPrefs(display.getAddress())
                    .getBoolean(de.atc1441.oepllink.core.CalendarReader.PREF_SYNC_CALENDAR,
                            false)) {
                return true;
            }
        }
        return false;
    }

    /** The one word that goes in the status column for a run that ended badly. */
    private static int exitWord(final int kind) {
        switch (kind) {
            case Diagnostics.Exit.KIND_CRASH: return R.string.health_exit_crash;
            case Diagnostics.Exit.KIND_NATIVE: return R.string.health_exit_native;
            case Diagnostics.Exit.KIND_FROZEN: return R.string.health_exit_frozen;
            case Diagnostics.Exit.KIND_MEMORY: return R.string.health_exit_memory;
            default: return R.string.health_exit_killed;
        }
    }

    /**
     * How a line reads: settled, wanted and not there, or not wanted at all. The third is the
     * one worth having - without it an optional permission sits there in amber for ever, and a
     * screen that always has something wrong on it stops being read.
     */
    private enum State {
        OK, MISSING, OPTIONAL
    }

    private void row(final int title, final int about, final int icon, final boolean ok,
                     final int statusText, final Runnable action) {
        row(title, about, icon, ok ? State.OK : State.MISSING, statusText, action);
    }

    private void row(final int title, final int about, final int icon, final State state,
                     final int statusText, final Runnable action) {
        row(title, about, icon, state, statusText, R.string.health_fix, action);
    }

    /**
     * The same line with its own word on the button. Nearly every row here ends in a setting
     * that wants changing, which is what "settle this" says; a crash report wants reading.
     */
    private void row(final int title, final int about, final int icon, final State state,
                     final int statusText, final int buttonText, final Runnable action) {
        row(title, about, icon, state, getString(statusText), 0, buttonText, action);
    }

    /**
     * The same line with its own words and its own colour, for the one entry whose status is a
     * count rather than a yes or a no.
     */
    private void row(final int title, final int about, final int icon, final State state,
                     final CharSequence statusText, final int tintOverride, final int buttonText,
                     final Runnable action) {
        final View view = LayoutInflater.from(this)
                .inflate(R.layout.item_health_row, items, false);
        ((TextView) view.findViewById(R.id.health_name)).setText(title);
        ((TextView) view.findViewById(R.id.health_about)).setText(about);
        final int tint;
        if (tintOverride != 0) {
            tint = tintOverride;
        } else {
            switch (state) {
                case OK:
                    tint = ContextCompat.getColor(this, R.color.state_ok);
                    break;
                case MISSING:
                    tint = ContextCompat.getColor(this, R.color.state_warn);
                    break;
                default:
                    tint = com.google.android.material.color.MaterialColors.getColor(view,
                            android.R.attr.textColorSecondary);
                    break;
            }
        }
        final TextView status = view.findViewById(R.id.health_status);
        status.setText(statusText);
        status.setTextColor(tint);
        final ImageView image = view.findViewById(R.id.health_icon);
        image.setImageResource(icon);
        image.setImageTintList(android.content.res.ColorStateList.valueOf(tint));
        final MaterialButton button = view.findViewById(R.id.health_action);
        button.setText(buttonText);
        button.setVisibility(state == State.OK ? View.GONE : View.VISIBLE);
        button.setOnClickListener(v -> action.run());
        items.addView(view);
    }
}
