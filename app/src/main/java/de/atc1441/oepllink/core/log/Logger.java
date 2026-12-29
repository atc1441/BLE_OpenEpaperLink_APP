package de.atc1441.oepllink.core.log;

import android.util.Log;

/**
 * A small logger with brace placeholders, so that the whole app logs the same way whether it is
 * reporting a block number or an exception.
 * <p>
 * Everything goes to logcat under one tag plus the class it came from, which is what makes
 * {@code adb logcat -s OeplLink} the single place to look while a display is being talked to.
 */
public final class Logger {
    private static final String TAG = "OeplLink";

    private final String who;

    Logger(final String who) {
        this.who = who;
    }

    public boolean isDebugEnabled() {
        return true;
    }

    public void trace(final String message, final Object... args) {
        emit(Log.VERBOSE, message, args);
    }

    public void debug(final String message, final Object... args) {
        emit(Log.DEBUG, message, args);
    }

    public void info(final String message, final Object... args) {
        emit(Log.INFO, message, args);
    }

    public void warn(final String message, final Object... args) {
        emit(Log.WARN, message, args);
    }

    public void error(final String message, final Object... args) {
        emit(Log.ERROR, message, args);
    }

    private void emit(final int level, final String message, final Object... args) {
        final boolean toLogcat = Log.isLoggable(TAG, level) || level >= Log.INFO;
        if (!toLogcat && level < Log.DEBUG) {
            return;
        }
        Throwable thrown = null;
        Object[] values = args;
        if (args != null && args.length > 0 && args[args.length - 1] instanceof Throwable) {
            thrown = (Throwable) args[args.length - 1];
            values = new Object[args.length - 1];
            System.arraycopy(args, 0, values, 0, values.length);
        }
        final String text = who + ": " + format(message, values);
        // Also into the app's own journal, from debug up. Logcat is only readable with a cable
        // attached; the journal is what comes back from a phone that is somewhere else.
        if (level >= Log.DEBUG) {
            Journal.add(letter(level), text, thrown);
        }
        if (!toLogcat) {
            return;
        }
        switch (level) {
            case Log.VERBOSE: Log.v(TAG, text, thrown); break;
            case Log.DEBUG: Log.d(TAG, text, thrown); break;
            case Log.INFO: Log.i(TAG, text, thrown); break;
            case Log.WARN: Log.w(TAG, text, thrown); break;
            default: Log.e(TAG, text, thrown); break;
        }
    }

    private static String letter(final int level) {
        switch (level) {
            case Log.VERBOSE: return "V";
            case Log.DEBUG: return "D";
            case Log.INFO: return "I";
            case Log.WARN: return "W";
            default: return "E";
        }
    }

    /** Fills {@code {}} with the arguments, in order, and appends whatever is left over. */
    static String format(final String message, final Object[] args) {
        if (message == null) {
            return "";
        }
        if (args == null || args.length == 0) {
            return message;
        }
        final StringBuilder out = new StringBuilder(message.length() + 32);
        int argument = 0;
        for (int i = 0; i < message.length(); i++) {
            final char c = message.charAt(i);
            if (c == '{' && i + 1 < message.length() && message.charAt(i + 1) == '}'
                    && argument < args.length) {
                out.append(String.valueOf(args[argument++]));
                i++;
            } else {
                out.append(c);
            }
        }
        for (; argument < args.length; argument++) {
            out.append(' ').append(args[argument]);
        }
        return out.toString();
    }
}
