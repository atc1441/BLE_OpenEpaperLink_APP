package de.atc1441.oepllink.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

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
}
