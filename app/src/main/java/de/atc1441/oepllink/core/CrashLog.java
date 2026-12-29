package de.atc1441.oepllink.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Keeps the last crashes where they can be read afterwards.
 * <p>
 * An app that talks to displays in the background crashes where nobody is looking: in an alarm
 * at four in the morning, on the Bluetooth thread while the phone is in a pocket. Android writes
 * such a crash to its own drop box, which needs a cable and a shell to read, and throws it away
 * after a few days. So the app writes its own copy into a file it owns, and the health screen
 * says that it is there - which turns "it crashed again" into a stack trace somebody can act on.
 * <p>
 * The handler only records. Whatever Android had in place runs afterwards, so the process still
 * ends the way the system wants it to: an app that swallowed the crash and carried on would be
 * in a state nobody had thought about, which is worse than stopping.
 */
public final class CrashLog {
    /** Where the copies go. Inside the app's own files, so no permission is needed to read it. */
    private static final String FILE = "crashes.txt";
    /** Big enough for a handful of traces, small enough to put in a text view at once. */
    private static final int MOST_BYTES = 64 * 1024;
    /** When the newest one happened, so the health screen can say so without reading the file. */
    private static final String PREF_WHEN = "crash_last_seen";
    /** What the person has already read, so a trace is only announced once. */
    private static final String PREF_ACKNOWLEDGED = "crash_acknowledged";

    private CrashLog() {
    }

    /** Puts the recorder in place. Called once, from the application itself. */
    public static void install(final Context context) {
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, thrown) -> {
            try {
                record(context, thread, thrown);
            } catch (final Throwable ignored) {
                // Recording must never be the reason a crash report is lost: whatever happens
                // here, the handler below still has to run.
            }
            if (previous != null) {
                previous.uncaughtException(thread, thrown);
            } else {
                System.exit(2);
            }
        });
    }

    /** Writes one crash out, newest first, and drops whatever no longer fits. */
    static synchronized void record(final Context context, final Thread thread,
                                   final Throwable thrown) {
        final StringWriter text = new StringWriter();
        final PrintWriter out = new PrintWriter(text);
        out.println("---- " + stamp(System.currentTimeMillis()) + " ----");
        out.println("app: " + version(context));
        out.println("android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        out.println("phone: " + Build.MANUFACTURER + " " + Build.MODEL);
        out.println("thread: " + (thread == null ? "?" : thread.getName()));
        out.println();
        thrown.printStackTrace(out);
        out.println();
        out.flush();

        // The journal holds what the app was doing in the seconds before this: get it onto
        // the disk now, while there is still a process to do it with.
        try {
            de.atc1441.oepllink.core.log.Journal.add("E", "CrashLog: the app is going down", thrown);
            de.atc1441.oepllink.core.log.Journal.flush();
        } catch (final Throwable ignored) {
            // never the reason a crash report is lost
        }

        final String kept = read(context);
        final StringBuilder all = new StringBuilder(text.toString());
        if (!kept.isEmpty()) {
            all.append(kept);
        }
        String result = all.toString();
        if (result.length() > MOST_BYTES) {
            // cut at a line boundary, so the oldest trace ends rather than breaking off
            final int cut = result.lastIndexOf("\n----", MOST_BYTES);
            result = cut > 0 ? result.substring(0, cut + 1) : result.substring(0, MOST_BYTES);
        }
        Files.write(file(context), result);
        // commit, not apply: the handler that follows this one ends the process within
        // milliseconds, and a settings write that was only queued never reaches the disk. The
        // report was on it and the app still said it had never crashed.
        prefs(context).edit()
                .putLong(PREF_WHEN, System.currentTimeMillis())
                .putBoolean(PREF_ACKNOWLEDGED, false)
                .commit();
    }

    /** Everything kept, newest first, or an empty string when the app has never crashed. */
    public static String read(final Context context) {
        return Files.read(file(context), MOST_BYTES);
    }

    /** Whether there is anything to show. */
    public static boolean has(final Context context) {
        return when(context) > 0 && !read(context).isEmpty();
    }

    /** When the newest crash happened, or 0. */
    public static long when(final Context context) {
        return prefs(context).getLong(PREF_WHEN, 0L);
    }

    /** Whether the newest one has been looked at, which is what stops it being announced. */
    public static boolean acknowledged(final Context context) {
        return prefs(context).getBoolean(PREF_ACKNOWLEDGED, true);
    }

    /** Noted as read once the report has been opened. */
    public static void acknowledge(final Context context) {
        prefs(context).edit().putBoolean(PREF_ACKNOWLEDGED, true).apply();
    }

    /** Throws the reports away, for when they have been sent on. */
    public static void clear(final Context context) {
        //noinspection ResultOfMethodCallIgnored
        file(context).delete();
        prefs(context).edit().remove(PREF_WHEN).remove(PREF_ACKNOWLEDGED).apply();
    }

    private static File file(final Context context) {
        return new File(context.getFilesDir(), FILE);
    }

    private static SharedPreferences prefs(final Context context) {
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(context);
    }

    /** What the app calls itself, for a report header. */
    public static String version(@Nullable final Context context) {
        if (context == null) {
            return "?";
        }
        try {
            final android.content.pm.PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            return info.versionName + " ("
                    + androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info) + ")";
        } catch (final Exception e) {
            return "?";
        }
    }

    private static String stamp(final long millis) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(millis));
    }
}
