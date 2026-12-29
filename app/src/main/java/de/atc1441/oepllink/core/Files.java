package de.atc1441.oepllink.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Reading a whole file into memory, with a ceiling so a wrong pick cannot exhaust the heap. */
public final class Files {
    private Files() {
    }

    public static byte[] readAll(final InputStream in, final int maxBytes) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(maxBytes, 65536));
        final byte[] buffer = new byte[16384];
        int read;
        while ((read = in.read(buffer)) > 0) {
            if (out.size() + read > maxBytes) {
                throw new IOException("file is larger than " + maxBytes + " bytes");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    /**
     * Writes text out through a temporary file, so a file the app keeps is never found half
     * written after the process was stopped in the middle of writing it.
     */
    public static boolean write(final File file, final String text) {
        final File temp = new File(file.getParentFile(), file.getName() + ".new");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (final Exception e) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return false;
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
        return temp.renameTo(file);
    }

    /** Reads text back, or an empty string when there is nothing there to read. */
    public static String read(final File file, final int maxBytes) {
        if (!file.isFile()) {
            return "";
        }
        try (InputStream in = new FileInputStream(file)) {
            return new String(readAll(in, maxBytes), StandardCharsets.UTF_8);
        } catch (final Exception e) {
            return "";
        }
    }
}
