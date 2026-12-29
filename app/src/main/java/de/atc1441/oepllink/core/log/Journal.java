package de.atc1441.oepllink.core.log;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The app's own log, on the app's own disk.
 * <p>
 * Everything here also goes to logcat, which is where it is read while a cable is attached. On
 * any other phone logcat is unreachable: since Android 4.1 an app may not read the system log,
 * not even the lines it wrote itself, so after a crash the one thing that would say what the app
 * was doing is gone. Hence this file. It is the difference between "it crashed again" and a
 * minute of Bluetooth traffic leading up to the moment the process died.
 * <p>
 * Lines are gathered in memory and appended a couple of seconds later, so logging stays cheap
 * while a transfer is running; the crash handler flushes by hand before it writes its own report.
 * Worst case a kill takes the last two seconds with it, which is a price worth paying for not
 * touching the disk on every line.
 */
public final class Journal {
    /** The run that is happening now. */
    private static final String FILE = "journal.txt";
    /** The run before it, kept whole, because that is the one that went wrong. */
    private static final String PREVIOUS = "journal-last.txt";
    /** When the current file gets bigger than this it becomes the previous one. */
    private static final int ROTATE_AT = 256 * 1024;
    /** How much of it travels in a report. The end of the log, which is where trouble is. */
    private static final int MOST_IN_REPORT = 96 * 1024;
    /** How long lines are allowed to wait in memory before they are written. */
    private static final long WAIT_MILLIS = 2000;
    /** A cap for the case where nothing has opened the journal, so memory cannot run away. */
    private static final int MOST_PENDING = 128 * 1024;

    private static final StringBuilder pending = new StringBuilder(4096);
    private static final Object lock = new Object();

    @Nullable
    private static File file;
    @Nullable
    private static File previous;
    @Nullable
    private static Handler writer;
    /** Whether a write is already on its way, so a busy minute schedules one, not a thousand. */
    private static boolean waiting;

    private Journal() {
    }

    /**
     * Opens the journal and keeps the last run where it can still be read.
     * <p>
     * Called once from the application, early: the lines worth having are often the first ones.
     */
    public static void open(final Context context, final String version) {
        synchronized (lock) {
            if (file != null) {
                return;
            }
            try {
                final File dir = context.getFilesDir();
                file = new File(dir, FILE);
                previous = new File(dir, PREVIOUS);
                if (file.length() > ROTATE_AT) {
                    //noinspection ResultOfMethodCallIgnored
                    previous.delete();
                    //noinspection ResultOfMethodCallIgnored
                    file.renameTo(previous);
                }
                final HandlerThread thread = new HandlerThread("journal",
                        android.os.Process.THREAD_PRIORITY_BACKGROUND);
                thread.start();
                writer = new Handler(thread.getLooper());
            } catch (final Exception e) {
                file = null;
                previous = null;
                writer = null;
                return;
            }
        }
        add("I", "Journal: ---- app started, " + version + " ----", null);
        flush();
    }

    /** One line, as the logger wrote it. Safe from any thread and before {@link #open}. */
    public static void add(final String level, final String text,
                           @Nullable final Throwable thrown) {
        final Handler handler;
        synchronized (lock) {
            pending.append(stamp()).append(' ').append(level).append(' ').append(text)
                    .append('\n');
            if (thrown != null) {
                final StringWriter trace = new StringWriter();
                try (PrintWriter out = new PrintWriter(trace)) {
                    thrown.printStackTrace(out);
                }
                pending.append(trace);
            }
            if (pending.length() > MOST_PENDING) {
                // Nothing is writing this out - keep the end, which is the newer half.
                pending.delete(0, pending.length() - MOST_PENDING / 2);
            }
            handler = writer;
            if (handler == null || waiting) {
                return;
            }
            waiting = true;
        }
        handler.postDelayed(Journal::writeOut, WAIT_MILLIS);
    }

    private static void writeOut() {
        synchronized (lock) {
            waiting = false;
        }
        flush();
    }

    /** Writes whatever is waiting. Called by hand when the process is about to end. */
    public static void flush() {
        final String text;
        final File target;
        synchronized (lock) {
            if (file == null || pending.length() == 0) {
                return;
            }
            text = pending.toString();
            pending.setLength(0);
            target = file;
        }
        try (FileOutputStream out = new FileOutputStream(target, true)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (final Exception ignored) {
            // A log that cannot be written must not be the reason anything else stops.
        }
    }

    /**
     * The end of the journal, previous run first, for a diagnostic report.
     * <p>
     * The end rather than the beginning: what matters is the last thing the app did before it
     * went away, and the first minutes after an install are the same on every phone.
     */
    public static String forReport() {
        flush();
        final File older;
        final File current;
        synchronized (lock) {
            older = previous;
            current = file;
        }
        final StringBuilder out = new StringBuilder();
        final String before = tail(older, MOST_IN_REPORT / 3);
        if (!before.isEmpty()) {
            out.append("-- an earlier run --\n").append(before);
            if (!before.endsWith("\n")) {
                out.append('\n');
            }
            out.append("-- this run --\n");
        }
        out.append(tail(current, MOST_IN_REPORT));
        return out.toString();
    }

    /** Throws the journal away, for when a report has been sent on. */
    public static void clear() {
        synchronized (lock) {
            pending.setLength(0);
            if (file != null) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
            if (previous != null) {
                //noinspection ResultOfMethodCallIgnored
                previous.delete();
            }
        }
    }

    /** For the tests: forget the open journal so another one can take its place. */
    static void reset() {
        synchronized (lock) {
            pending.setLength(0);
            if (writer != null) {
                writer.getLooper().quit();
            }
            file = null;
            previous = null;
            writer = null;
            waiting = false;
        }
    }

    /** The last bytes of a file, cut at a line start so the text does not begin mid word. */
    private static String tail(@Nullable final File which, final int mostBytes) {
        if (which == null || !which.isFile() || which.length() == 0) {
            return "";
        }
        try (RandomAccessFile in = new RandomAccessFile(which, "r")) {
            final long length = in.length();
            final long from = Math.max(0, length - mostBytes);
            in.seek(from);
            final byte[] bytes = new byte[(int) (length - from)];
            in.readFully(bytes);
            String text = new String(bytes, StandardCharsets.UTF_8);
            if (from > 0) {
                final int line = text.indexOf('\n');
                text = line >= 0 ? text.substring(line + 1) : text;
            }
            return text;
        } catch (final Exception e) {
            return "";
        }
    }

    private static String stamp() {
        return new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new Date());
    }
}
