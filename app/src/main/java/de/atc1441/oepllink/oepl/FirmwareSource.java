package de.atc1441.oepllink.oepl;

import android.content.Context;

import androidx.annotation.Nullable;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import de.atc1441.oepllink.core.Files;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Where the current firmware for these displays comes from.
 * <p>
 * The author of the firmware publishes one file and keeps it at the same address, so there is
 * nothing to choose and no version to match: whatever is there is the newest there is. Fetching
 * it beats asking somebody to find a .bin in their downloads folder, and it is the same file
 * either way - what is handed to a display is checked before a single block goes out, here as
 * well as in the transfer itself.
 */
public final class FirmwareSource {
    private static final Logger LOG = LoggerFactory.getLogger(FirmwareSource.class);

    /** The published build, always at this address. */
    public static final String LATEST_URL =
            "https://raw.githubusercontent.com/atc1441/atc1441.github.io/main/ATC_BLE_OEPL.bin";

    /** The largest a firmware for these displays can sensibly be. */
    private static final int MOST_BYTES = 262144;
    private static final int TIMEOUT_MILLIS = 20000;

    /** What came back: the file and where it was put, or why it did not work. */
    public static final class Result {
        @Nullable
        public final File file;
        @Nullable
        public final byte[] content;
        public final String error;

        private Result(@Nullable final File file, @Nullable final byte[] content,
                       final String error) {
            this.file = file;
            this.content = content;
            this.error = error;
        }

        public boolean ok() {
            return file != null && content != null;
        }
    }

    private FirmwareSource() {
    }

    /**
     * Fetches the published firmware and writes it into the app's own files, where it keeps
     * working after this screen is gone - a rollout across a flat full of displays takes long
     * enough that the screen will be.
     * <p>
     * Blocks; call it from a thread of its own.
     */
    public static Result fetchLatest(final Context context) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(LATEST_URL).openConnection();
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setInstanceFollowRedirects(true);
            final int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                return new Result(null, null, "HTTP " + status);
            }
            final byte[] content;
            try (InputStream in = new BufferedInputStream(connection.getInputStream())) {
                content = Files.readAll(in, MOST_BYTES);
            }
            if (!OEPLProtocol.looksLikeFirmware(content)) {
                // Not a firmware for these displays. Said here rather than left to the transfer:
                // a display writes what it is handed into its own program memory and runs it,
                // and one left with rubbish in there has to be opened up and flashed over wires.
                return new Result(null, null, "not a firmware for these displays");
            }
            final File file = new File(context.getFilesDir(), "ATC_BLE_OEPL.bin");
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(content);
            }
            LOG.info("fetched {} bytes of firmware into {}", content.length, file);
            return new Result(file, content, "");
        } catch (final Exception e) {
            LOG.warn("could not fetch the latest firmware", e);
            return new Result(null, null, e.getClass().getSimpleName());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
