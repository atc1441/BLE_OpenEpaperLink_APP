package de.atc1441.oepllink.core;

import androidx.annotation.Nullable;

/** The couple of string jobs that come up all over: hex for a log line, and a safe trim. */
public final class Strings {
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private Strings() {
    }

    public static String bytesToHex(@Nullable final byte[] bytes) {
        if (bytes == null) {
            return "";
        }
        final StringBuilder out = new StringBuilder(bytes.length * 3);
        for (final byte b : bytes) {
            out.append(HEX[(b >> 4) & 0x0f]).append(HEX[b & 0x0f]).append(' ');
        }
        return out.toString().trim();
    }

    public static String orEmpty(@Nullable final String value) {
        return value == null ? "" : value;
    }

    public static boolean isEmpty(@Nullable final String value) {
        return value == null || value.trim().isEmpty();
    }
}
