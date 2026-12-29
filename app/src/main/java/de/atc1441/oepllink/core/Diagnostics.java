package de.atc1441.oepllink.core;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Debug;
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.core.content.pm.PackageInfoCompat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.core.log.Journal;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * One text that says everything about how the app is running and how it last stopped.
 * <p>
 * The reason this exists next to {@link CrashLog}: a crash handler only ever sees the app
 * throwing. It never sees the far more common ways an Android app disappears - the system
 * killing it with a signal, an ANR, a native crash in the Bluetooth stack, the low memory
 * killer, the freezer. In all of those the process is simply gone, with no exception anywhere,
 * which is exactly what "it crashes sometimes" looks like from the outside.
 * <p>
 * Android does keep that reason, in {@code ApplicationExitReasons}, and an app may ask for its
 * own. On a phone with a cable that is {@code dumpsys activity exit-info}; here it is a line in
 * a report anybody can read and send on, which is the whole point - a phone that is not the
 * developer's is where this app actually has to stay alive.
 */
public final class Diagnostics {
    private static final Logger LOG = LoggerFactory.getLogger(Diagnostics.class);

    /** How many past runs Android is asked about. It keeps sixteen at most anyway. */
    private static final int MOST_EXITS = 16;
    /** A stack trace Android kept for an ANR is worth having, but not all of it. */
    private static final int MOST_TRACE_BYTES = 24 * 1024;

    private Diagnostics() {
    }

    /**
     * The whole report, ready to be written to a file or sent on.
     * <p>
     * Reads the app's log, so it belongs on a background thread. It is deliberately plain
     * English and plain text: the person reading it in the end is whoever fixes the app, and
     * it has to survive being pasted into a chat window.
     */
    public static String build(final Context context) {
        final StringBuilder out = new StringBuilder(4096);
        out.append("BLE OpenEPaperLink diagnostic report\n");
        out.append("written: ").append(stamp(System.currentTimeMillis())).append('\n');
        about(context, out);
        out.append('\n');
        exits(context, out);
        out.append('\n');
        crashes(context, out);
        out.append('\n');
        log(out);
        return out.toString();
    }

    /** What the file is called when the report is saved. */
    public static String fileName() {
        return "ble-openepaperlink-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT)
                .format(new Date()) + ".report.txt";
    }

    // ---------------------------------------------------------------- the app and the phone

    private static void about(final Context context, final StringBuilder out) {
        final PackageInfo info = packageInfo(context);
        out.append("app: ").append(info == null ? "?" : info.versionName)
                .append(" (").append(info == null ? "?" : PackageInfoCompat.getLongVersionCode(info))
                .append("), ").append(context.getPackageName()).append('\n');
        if (info != null) {
            out.append("installed: ").append(stamp(info.firstInstallTime))
                    .append(", updated: ").append(stamp(info.lastUpdateTime)).append('\n');
        }
        out.append("android: ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append("), patch ")
                .append(Build.VERSION.SECURITY_PATCH).append('\n');
        out.append("phone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (").append(Build.DEVICE).append("), build ")
                .append(Build.DISPLAY).append('\n');
        out.append("locale: ").append(Locale.getDefault()).append('\n');

        final Runtime runtime = Runtime.getRuntime();
        out.append("memory: heap ").append(mb(runtime.totalMemory() - runtime.freeMemory()))
                .append(" of ").append(mb(runtime.maxMemory()))
                .append(", native ").append(mb(Debug.getNativeHeapAllocatedSize()));
        final ActivityManager am = service(context);
        if (am != null) {
            final ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
            try {
                am.getMemoryInfo(memory);
                out.append(", phone has ").append(mb(memory.availMem)).append(" free of ")
                        .append(mb(memory.totalMem))
                        .append(memory.lowMemory ? " and is low on memory" : "");
            } catch (final Exception ignored) {
                // a report missing one line is still a report
            }
            out.append(", small phone: ").append(am.isLowRamDevice() ? "yes" : "no");
        }
        out.append('\n');
        out.append("running for: ").append(howLong(SystemClock.elapsedRealtime() - started))
                .append(", phone up for: ").append(howLong(SystemClock.elapsedRealtime()))
                .append('\n');

        out.append("background: battery optimisation ignored ")
                .append(yesNo(Permissions.ignoresBatteryOptimisation(context)))
                .append(", exact alarms ")
                .append(yesNo(Permissions.canScheduleExactAlarms(context)))
                .append(", notifications shown ")
                .append(yesNo(Permissions.hasNotifications(context)))
                .append('\n');
        out.append("bluetooth: permission ")
                .append(yesNo(Permissions.hasBluetooth(context)))
                .append(", adapter ").append(adapter(context)).append('\n');
        out.append("displays: ").append(count(context)).append('\n');
    }

    private static String adapter(final Context context) {
        try {
            final android.bluetooth.BluetoothManager manager =
                    context.getSystemService(android.bluetooth.BluetoothManager.class);
            final android.bluetooth.BluetoothAdapter found =
                    manager == null ? null : manager.getAdapter();
            if (found == null) {
                return "none";
            }
            return found.isEnabled() ? "on" : "off";
        } catch (final Exception e) {
            return "?";
        }
    }

    private static String count(final Context context) {
        try {
            return String.valueOf(Displays.all().size());
        } catch (final Exception e) {
            return "?";
        }
    }

    // ---------------------------------------------------------------- how it stopped before

    private static void exits(final Context context, final StringBuilder out) {
        out.append("== how earlier runs of the app ended (newest first) ==\n");
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            out.append("Android ").append(Build.VERSION.SDK_INT)
                    .append(" does not keep this. It arrived with Android 11.\n");
            return;
        }
        final List<Exit> found = lastExits(context, MOST_EXITS);
        if (found.isEmpty()) {
            out.append("nothing kept - the app has not stopped since it was installed.\n");
            return;
        }
        int n = 0;
        for (final Exit exit : found) {
            out.append(++n).append(". ").append(stamp(exit.when)).append("  ")
                    .append(exit.summary()).append('\n');
            if (exit.trace != null && !exit.trace.isEmpty()) {
                out.append("    --- what Android kept about it ---\n");
                for (final String line : exit.trace.split("\n")) {
                    out.append("    ").append(line).append('\n');
                }
                out.append("    --- end ---\n");
            }
        }
    }

    /**
     * What Android remembers about the app's past processes, newest first.
     * <p>
     * Empty below Android 11, and empty right after an install, which is the normal case on a
     * phone where nothing has gone wrong yet.
     */
    public static List<Exit> lastExits(final Context context, final int most) {
        final List<Exit> result = new ArrayList<>();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return result;
        }
        try {
            final ActivityManager am = service(context);
            if (am == null) {
                return result;
            }
            final List<ApplicationExitInfo> kept =
                    am.getHistoricalProcessExitReasons(context.getPackageName(), 0, most);
            for (final ApplicationExitInfo one : kept) {
                result.add(new Exit(one));
            }
        } catch (final Exception e) {
            LOG.warn("could not read why the app stopped before", e);
        }
        return result;
    }

    /** The newest one, or null when there is none. */
    @Nullable
    public static Exit lastExit(final Context context) {
        final List<Exit> found = lastExits(context, 1);
        return found.isEmpty() ? null : found.get(0);
    }

    /** One past run of the app, and why it ended. */
    public static final class Exit {
        /** Something went wrong and nobody asked for it. */
        public static final int KIND_CRASH = 0;
        public static final int KIND_NATIVE = 1;
        public static final int KIND_FROZEN = 2;
        public static final int KIND_MEMORY = 3;
        public static final int KIND_KILLED = 4;
        /** Ordinary: an update, a force stop, the app finishing by itself, a cached process. */
        public static final int KIND_NORMAL = 5;

        public final long when;
        public final int reason;
        public final int status;
        public final int importance;
        public final long rss;
        @Nullable
        public final String description;
        @Nullable
        public final String trace;
        public final int kind;

        Exit(final ApplicationExitInfo info) {
            when = info.getTimestamp();
            reason = info.getReason();
            status = info.getStatus();
            importance = info.getImportance();
            rss = info.getRss();
            description = info.getDescription();
            trace = traceOf(info);
            kind = kindOf(reason);
        }

        /** For the tests and for anything that has the numbers but not Android's object. */
        public Exit(final long when, final int reason, final int status, final int importance,
                    @Nullable final String description) {
            this.when = when;
            this.reason = reason;
            this.status = status;
            this.importance = importance;
            this.rss = 0;
            this.description = description;
            this.trace = null;
            this.kind = kindOf(reason);
        }

        /** Whether something other than an ordinary stop ended this run. */
        public boolean wentWrong() {
            return kind != KIND_NORMAL;
        }

        /**
         * Whether it is worth putting in front of the person.
         * <p>
         * Android kills cached processes of every app all day long and that is simply how the
         * phone works - saying so would turn the health screen into noise. What counts is a
         * crash, and a kill that hit the app while it was on screen or holding its service up,
         * because that is the app disappearing while somebody was using it.
         */
        public boolean worthTelling() {
            if (kind == KIND_CRASH || kind == KIND_NATIVE || kind == KIND_MEMORY) {
                return true;
            }
            return wentWrong() && importance != 0
                    && importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE;
        }

        /** The technical line that goes in the report. */
        public String summary() {
            final StringBuilder out = new StringBuilder();
            out.append(reasonName(reason));
            if (reason == ApplicationExitInfo.REASON_SIGNALED) {
                out.append(" with ").append(signalName(status)).append(" (").append(status)
                        .append(')');
            } else if (status != 0) {
                out.append(" status ").append(status);
            }
            out.append("  importance ").append(importanceName(importance));
            if (rss > 0) {
                out.append("  rss ").append(mb(rss));
            }
            if (description != null && !description.isEmpty()) {
                out.append("  \"").append(description).append('"');
            }
            return out.toString();
        }

        private static int kindOf(final int reason) {
            switch (reason) {
                case ApplicationExitInfo.REASON_CRASH:
                case ApplicationExitInfo.REASON_ANR:
                case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
                    return KIND_CRASH;
                case ApplicationExitInfo.REASON_CRASH_NATIVE:
                    return KIND_NATIVE;
                case ApplicationExitInfo.REASON_FREEZER:
                    return KIND_FROZEN;
                case ApplicationExitInfo.REASON_LOW_MEMORY:
                    return KIND_MEMORY;
                case ApplicationExitInfo.REASON_SIGNALED:
                case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
                case ApplicationExitInfo.REASON_OTHER:
                case ApplicationExitInfo.REASON_DEPENDENCY_DIED:
                    return KIND_KILLED;
                default:
                    return KIND_NORMAL;
            }
        }

        @Nullable
        private static String traceOf(final ApplicationExitInfo info) {
            // Only an ANR and a native crash carry one, and only until the system drops it.
            if (info.getReason() != ApplicationExitInfo.REASON_ANR
                    && info.getReason() != ApplicationExitInfo.REASON_CRASH_NATIVE) {
                return null;
            }
            try (InputStream in = info.getTraceInputStream()) {
                return in == null ? null : text(in, MOST_TRACE_BYTES);
            } catch (final Exception e) {
                return null;
            }
        }
    }

    private static String reasonName(final int reason) {
        switch (reason) {
            case ApplicationExitInfo.REASON_EXIT_SELF: return "stopped by itself";
            case ApplicationExitInfo.REASON_SIGNALED: return "killed";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "killed for memory";
            case ApplicationExitInfo.REASON_CRASH: return "crashed (exception)";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "crashed (native)";
            case ApplicationExitInfo.REASON_ANR: return "not responding (ANR)";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "could not start";
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE: return "permission changed";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "used too much";
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "stopped by the person";
            case ApplicationExitInfo.REASON_USER_STOPPED: return "user switched off";
            case ApplicationExitInfo.REASON_DEPENDENCY_DIED: return "something it needed died";
            case ApplicationExitInfo.REASON_OTHER: return "killed by the system";
            case ApplicationExitInfo.REASON_FREEZER: return "frozen by the system";
            case ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE: return "package changed";
            case ApplicationExitInfo.REASON_PACKAGE_UPDATED: return "app updated";
            default: return "unknown (" + reason + ")";
        }
    }

    private static String signalName(final int signal) {
        switch (signal) {
            case 6: return "SIGABRT";
            case 9: return "SIGKILL";
            case 11: return "SIGSEGV";
            case 15: return "SIGTERM";
            default: return "signal";
        }
    }

    private static String importanceName(final int importance) {
        switch (importance) {
            case ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND:
                return "on screen";
            case ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE:
                return "foreground service";
            case ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE:
                return "visible";
            case ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE:
                return "perceptible";
            case ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE:
                return "service";
            case ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED:
                return "cached";
            default:
                return String.valueOf(importance);
        }
    }

    // ---------------------------------------------------------------- what the app itself kept

    private static void crashes(final Context context, final StringBuilder out) {
        out.append("== crashes the app recorded (newest first) ==\n");
        final String kept = CrashLog.read(context);
        out.append(kept.isEmpty() ? "none.\n" : kept);
    }

    /**
     * What the app itself wrote down, oldest first.
     * <p>
     * Not logcat: since Android 4.1 an app may not read the system log, not even its own lines,
     * so on any phone without a cable that road is closed. {@link Journal} is the app keeping
     * its own copy, which is what makes the minutes before a crash readable afterwards.
     */
    private static void log(final StringBuilder out) {
        out.append("== the app's own log (oldest last) ==\n");
        String text = "";
        try {
            text = Journal.forReport();
        } catch (final Exception e) {
            out.append("could not be read: ").append(e).append('\n');
        }
        if (text.isEmpty()) {
            out.append("empty - nothing has been written yet.\n");
            return;
        }
        out.append(text);
        if (!text.endsWith("\n")) {
            out.append('\n');
        }
    }

    // ---------------------------------------------------------------- small shared helpers

    /** When this process started, so the report can say how long the app has been up. */
    private static final long started = SystemClock.elapsedRealtime();

    @Nullable
    private static PackageInfo packageInfo(final Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        } catch (final Exception e) {
            return null;
        }
    }

    @Nullable
    private static ActivityManager service(final Context context) {
        try {
            return context.getSystemService(ActivityManager.class);
        } catch (final Exception e) {
            return null;
        }
    }

    private static String yesNo(final boolean value) {
        return value ? "yes" : "no";
    }

    /** Reads a stream as text, up to a cap, and never throws it back at the caller. */
    private static String text(final InputStream in, final int mostBytes) {
        try {
            return new String(Files.readAll(in, mostBytes), StandardCharsets.UTF_8);
        } catch (final Exception e) {
            return "";
        }
    }

    /**
     * A rough span in words. Not the UI's {@code Ago}, which needs resources: this one ends up
     * in a text file that is read in English wherever the report is sent.
     */
    private static String howLong(final long millis) {
        final long minutes = millis / 60000L;
        if (minutes < 60) {
            return minutes + " min";
        }
        final long hours = minutes / 60;
        if (hours < 48) {
            return hours + " h " + (minutes % 60) + " min";
        }
        return (hours / 24) + " d " + (hours % 24) + " h";
    }

    private static String mb(final long bytes) {
        return (bytes / (1024 * 1024)) + " MB";
    }

    private static String stamp(final long millis) {
        if (millis <= 0) {
            return "?";
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(millis));
    }
}
