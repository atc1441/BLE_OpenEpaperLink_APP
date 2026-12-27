package de.atc1441.oepllink.net;

import android.graphics.Bitmap;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.core.Files;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Talking to an OpenEPaperLink access point over the network.
 * <p>
 * The access point is the other way to reach these displays: instead of the phone holding a
 * Bluetooth connection open to one tag at a time, a small box on the wall holds the radio link
 * and the phone hands it a picture over WiFi. For a display out of Bluetooth range - another
 * floor, a shop - that is the only way; for one in range it is the quieter way, because the
 * phone's radio is not involved at all.
 * <p>
 * Everything here is written against the access point's own web server, and two of its habits
 * decide the shape of this class. It takes <b>JPEG only</b>, and it never rescales: a picture
 * that is not exactly the panel's size is converted and queued anyway, and what the panel then
 * shows is a smear. And in a multipart body every ordinary field has to come <b>before</b> the
 * file, because the file's last chunk is where the access point reads them - a field after it
 * is silently ignored.
 */
public final class ApClient {
    private static final Logger LOG = LoggerFactory.getLogger(ApClient.class);

    private static final int TIMEOUT_MILLIS = 12000;
    /** How often one request is tried; see {@link #get}. */
    private static final int ATTEMPTS = 3;
    private static final long RETRY_PAUSE_MILLIS = 700;
    /** A breath between pages, so that reading a large list does not swamp the access point. */
    private static final long PAGE_PAUSE_MILLIS = 120;
    /** The access point refuses a body larger than this outright. */
    private static final int MOST_BYTES = 1024 * 1024;

    /** One tag as the access point knows it. */
    public static final class Tag {
        /** Sixteen hex characters, exactly as the access point spells it. */
        public String mac = "";
        public String alias = "";
        public int hardwareType = -1;
        public int batteryMillivolts = -1;
        public int rssi;
        public int temperature = -100;
        public long lastSeen;
        public long nextCheckin;
        public int contentMode;
        public String firmware = "";
        /** The access point's own summary of the picture on the panel. */
        public String hash = "";

        /** What to call it in a list: its alias when it has one, else its address. */
        public String label() {
            return alias == null || alias.trim().isEmpty() ? mac : alias.trim();
        }
    }

    /** What the access point says about itself. */
    public static final class Info {
        public String alias = "";
        public String version = "";
        public String built = "";
        public String environment = "";
    }

    private final String base;

    public ApClient(final String address) {
        this.base = normalise(address);
    }

    public String base() {
        return base;
    }

    /**
     * Makes a usable base address out of whatever somebody typed. A host on its own is the
     * common case - "openepaperlink.local", "192.168.1.40" - and asking people to remember the
     * scheme is asking them to get it wrong.
     */
    public static String normalise(@Nullable final String address) {
        String value = address == null ? "" : address.trim();
        if (value.isEmpty()) {
            return "";
        }
        if (!value.startsWith("http://") && !value.startsWith("https://")) {
            value = "http://" + value;
        }
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    public boolean configured() {
        return !base.isEmpty();
    }

    // ------------------------------------------------------------------ asking

    /** What the access point is, or null when it cannot be reached. */
    @Nullable
    public Info info() {
        try {
            final JSONObject json = new JSONObject(get("/sysinfo"));
            final Info info = new Info();
            info.alias = json.optString("alias", "");
            info.version = json.optString("buildversion", "");
            info.built = json.optString("buildtime", "");
            info.environment = json.optString("env", "");
            return info;
        } catch (final Exception e) {
            // the message, not just the class: "IOException" says nothing, while the message
            // it carries - a refused connection, a name that does not resolve, cleartext not
            // permitted - is the whole of what went wrong
            LOG.info("could not reach the access point at {}: {}", base, reason(e));
            return null;
        }
    }

    /**
     * Every tag the access point knows.
     * <p>
     * It answers in pages of about five kilobytes and says where the next one starts in a key
     * called "continu" - spelled without its last letter, which is a property of the access
     * point and not a typo here.
     */
    public List<Tag> tags() {
        final List<Tag> tags = new ArrayList<>();
        int from = 0;
        // Sixty-four pages rather than sixteen: one access point here answers a hundred and
        // thirty-six tags over thirteen pages, and sixteen was a cap somebody would hit.
        // The access point counts the next position in one byte, so past two hundred and
        // fifty-five tags it cannot say where to carry on - that ceiling is its, not ours.
        for (int page = 0; page < 64; page++) {
            final JSONObject json;
            try {
                json = new JSONObject(get("/get_db?pos=" + from));
            } catch (final Exception e) {
                LOG.warn("could not read the tag list from {}: {}", base, reason(e));
                return tags;
            }
            final JSONArray array = json.optJSONArray("tags");
            for (int i = 0; array != null && i < array.length(); i++) {
                final JSONObject entry = array.optJSONObject(i);
                if (entry == null) {
                    continue;
                }
                final Tag tag = new Tag();
                tag.mac = entry.optString("mac", "");
                tag.alias = entry.optString("alias", "");
                tag.hardwareType = entry.optInt("hwType", -1);
                tag.batteryMillivolts = entry.optInt("batteryMv", -1);
                tag.rssi = entry.optInt("RSSI", 0);
                tag.temperature = entry.optInt("temperature", -100);
                tag.lastSeen = entry.optLong("lastseen", 0L);
                tag.nextCheckin = entry.optLong("nextcheckin", 0L);
                tag.contentMode = entry.optInt("contentMode", 0);
                tag.firmware = entry.optString("ver", "");
                tag.hash = entry.optString("hash", "");
                if (!tag.mac.isEmpty()) {
                    tags.add(tag);
                }
            }
            if (!json.has("continu")) {
                break;
            }
            from = json.optInt("continu", from + 1);
            try {
                Thread.sleep(PAGE_PAUSE_MILLIS);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                return tags;
            }
        }
        return tags;
    }

    /** One tag, freshly read, or null when the access point does not know it. */
    @Nullable
    public Tag tag(final String mac) {
        for (final Tag tag : tags()) {
            if (tag.mac.equalsIgnoreCase(mac)) {
                return tag;
            }
        }
        return null;
    }

    /**
     * The panel behind a hardware type, as the access point describes it. Only asked when our
     * own catalogue does not know the type: the catalogue is the same list, it needs no
     * network, and it answers for a display the access point has never heard of.
     */
    @Nullable
    public int[] panelOf(final int hardwareType) {
        try {
            final String name = hardwareType > 0xFF
                    ? String.format(Locale.ROOT, "%04X", hardwareType)
                    : String.format(Locale.ROOT, "%02X", hardwareType);
            final JSONObject json = new JSONObject(get("/tagtypes/" + name + ".json"));
            final int width = json.optInt("width", 0);
            final int height = json.optInt("height", 0);
            if (width <= 0 || height <= 0) {
                return null;
            }
            final JSONObject colours = json.optJSONObject("colortable");
            return new int[]{width, height, colours == null ? 2 : colours.length()};
        } catch (final Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ pushing

    /** What came of an upload. */
    public static final class Result {
        public final boolean ok;
        public final int status;
        public final String message;
        /** Set when the access point asked to be left alone for a while. */
        public final int retryAfterSeconds;

        Result(final boolean ok, final int status, final String message,
               final int retryAfterSeconds) {
            this.ok = ok;
            this.status = status;
            this.message = message;
            this.retryAfterSeconds = retryAfterSeconds;
        }
    }

    /**
     * Hands one picture to the access point for one tag.
     * <p>
     * The picture must already be the panel's exact size; see the note on this class. Dithering
     * is switched off because the card was quantised to the panel's own colours before it got
     * here - letting the access point dither a picture that is already two or three colours
     * only shakes the edges of every letter.
     */
    public Result upload(final String mac, final Bitmap card) {
        if (!configured()) {
            return new Result(false, 0, "no access point configured", 0);
        }
        final byte[] jpeg = jpegOf(card);
        if (jpeg == null) {
            return new Result(false, 0, "could not encode the picture", 0);
        }
        final String boundary = "oepl" + System.currentTimeMillis();
        HttpURLConnection connection = null;
        try {
            final ByteArrayOutputStream body = new ByteArrayOutputStream(jpeg.length + 1024);
            final DataOutputStream out = new DataOutputStream(body);
            // Every ordinary field first, the file last: the access point reads the fields on
            // the file part's closing boundary, so anything after it is never seen.
            field(out, boundary, "mac", mac);
            field(out, boundary, "dither", "0");
            field(out, boundary, "contentmode", "24");
            field(out, boundary, "ttl", "0");
            out.writeBytes("--" + boundary + "\r\n");
            out.writeBytes("Content-Disposition: form-data; name=\"file\"; "
                    + "filename=\"card.jpg\"\r\n");
            out.writeBytes("Content-Type: image/jpeg\r\n\r\n");
            out.write(jpeg);
            out.writeBytes("\r\n--" + boundary + "--\r\n");
            out.flush();
            final byte[] bytes = body.toByteArray();
            if (bytes.length > MOST_BYTES) {
                return new Result(false, 413, "picture too large for the access point", 0);
            }

            connection = (HttpURLConnection) new URL(base + "/imgupload").openConnection();
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(bytes.length);
            connection.setRequestProperty("Content-Type",
                    "multipart/form-data; boundary=" + boundary);
            // The other end is a microcontroller with a handful of sockets. Java keeps a
            // connection alive and reuses it by default, which is the right thing against a
            // server and the wrong thing here: the access point closes it on its own schedule
            // and the next request then fails to connect against a socket that is already gone.
            connection.setRequestProperty("Connection", "close");
            connection.getOutputStream().write(bytes);
            connection.getOutputStream().flush();

            final int status = connection.getResponseCode();
            final String said = read(status < 400 ? connection.getInputStream()
                    : connection.getErrorStream());
            int retry = 0;
            try {
                retry = Integer.parseInt(connection.getHeaderField("Retry-After"));
            } catch (final Exception ignored) {
                // no such header, which is the ordinary case
            }
            if (status == 200) {
                // Taken, not shown: the access point converts in the background and the tag
                // only gets it at its next check-in. Nothing here can promise more than that.
                LOG.info("the access point took {} bytes for {}", jpeg.length, mac);
                return new Result(true, status, said, 0);
            }
            LOG.warn("the access point refused the picture for {}: {} {}", mac, status, said);
            return new Result(false, status, said, retry);
        } catch (final Exception e) {
            LOG.warn("could not reach the access point to push to {}", mac, e);
            return new Result(false, 0, reason(e), 0);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    @Nullable
    private static byte[] jpegOf(final Bitmap card) {
        try {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            // at the top quality the format allows: the card is already down to two or three
            // flat colours, and every artefact JPEG adds is one the access point then has to
            // guess a colour for
            card.compress(Bitmap.CompressFormat.JPEG, 100, out);
            return out.toByteArray();
        } catch (final Exception e) {
            LOG.error("could not encode the card as JPEG", e);
            return null;
        }
    }

    private static void field(final DataOutputStream out, final String boundary,
                              final String name, final String value) throws Exception {
        out.writeBytes("--" + boundary + "\r\n");
        out.writeBytes("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n");
        out.write(value.getBytes(StandardCharsets.UTF_8));
        out.writeBytes("\r\n");
    }

    // ------------------------------------------------------------------ plumbing

    /** What went wrong, in the words the exception carries. */
    static String reason(final Throwable e) {
        final String message = e.getMessage();
        return message == null || message.trim().isEmpty()
                ? e.getClass().getSimpleName()
                : e.getClass().getSimpleName() + ": " + message;
    }

    /**
     * One request, tried more than once.
     * <p>
     * The access point is a microcontroller. It refuses a connection now and then simply
     * because it is busy, and it reboots on its own watchdog; a single refusal says nothing
     * about whether it is there. One retry after a short pause turns most of those into the
     * answer that was wanted, and costs nothing when the first try works.
     */
    private String get(final String path) throws Exception {
        Exception last = null;
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            try {
                return getOnce(path);
            } catch (final Exception e) {
                last = e;
                if (attempt < ATTEMPTS) {
                    Thread.sleep(RETRY_PAUSE_MILLIS);
                }
            }
        }
        throw last == null ? new java.io.IOException(path) : last;
    }

    private String getOnce(final String path) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(base + path).openConnection();
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Connection", "close");
            final int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new java.io.IOException("HTTP " + status + " for " + path);
            }
            return read(connection.getInputStream());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String read(@Nullable final InputStream in) throws Exception {
        if (in == null) {
            return "";
        }
        try (InputStream buffered = new BufferedInputStream(in)) {
            return new String(Files.readAll(buffered, MOST_BYTES), StandardCharsets.UTF_8);
        }
    }
}
