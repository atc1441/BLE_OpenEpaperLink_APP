package de.atc1441.oepllink.oepl;

import androidx.annotation.Nullable;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Where the parties stand in the polls, for the panels that show the Sonntagsfrage.
 * <p>
 * The figures come from dawum.de, which collects every published German poll for the Bundestag,
 * the sixteen state parliaments and the European Parliament and gives them away as one JSON
 * file. The compact file is asked for rather than the complete one: it carries the newest poll
 * of each institute for each parliament, which is all a panel can show, and it is a fortieth of
 * the size - the full archive goes back to 2017 and is a megabyte, which is not something to
 * download on a phone every time a tag wakes up.
 * <p>
 * The data is published under the Open Database License. Anything built on it has to say where
 * it came from, which is why the publisher travels with the figures and why the designs that
 * draw them print it on the panel.
 */
public final class PollsClient {
    private static final Logger LOG = LoggerFactory.getLogger(PollsClient.class);

    private static final String URL_COMPACT = "https://api.dawum.de/newest_surveys.json";
    private static final int TIMEOUT_MILLIS = 15000;
    /**
     * Polls are published a few times a week, so asking twice an hour would be asking for
     * nothing. Long enough that a display updating every quarter costs one request a morning.
     */
    private static final long MAX_AGE_MILLIS = 6 * 60 * 60 * 1000L;
    /** The Bundestag, which is what dawum.de numbers 0 and what most people mean. */
    public static final String DEFAULT_PARLIAMENT = "0";

    /** One party's share in one poll. */
    public static final class Share {
        public final String party;
        public final float percent;

        Share(final String party, final float percent) {
            this.party = party;
            this.percent = percent;
        }

        /** The share as a panel prints it: whole numbers stay whole. */
        public String percent() {
            return percent == Math.round(percent)
                    ? String.format(Locale.getDefault(), "%.0f %%", percent)
                    : String.format(Locale.getDefault(), "%.1f %%", percent);
        }
    }

    /** One poll: who asked, when, and what came out, strongest party first. */
    public static final class Poll {
        public final String parliament;
        public final String institute;
        /** The day it was published, as it was given: yyyy-MM-dd. */
        public final String date;
        /** How many people were asked, 0 when the poll does not say. */
        public final int persons;
        public final List<Share> shares;
        /** Who published the figures, for the credit the licence asks for. */
        public final String publisher;

        Poll(final String parliament, final String institute, final String date,
             final int persons, final List<Share> shares, final String publisher) {
            this.parliament = parliament;
            this.institute = institute;
            this.date = date;
            this.persons = persons;
            this.shares = shares;
            this.publisher = publisher;
        }
    }

    @Nullable
    private static Poll cached;
    private static long cachedAt;
    private static String cachedFor = "";

    private PollsClient() {
    }

    @Nullable
    public static synchronized Poll cached() {
        return cached;
    }

    public static synchronized long cachedAtMillis() {
        return cachedAt;
    }

    public static synchronized void invalidate() {
        cached = null;
        cachedAt = 0L;
        cachedFor = "";
    }

    /**
     * Fetches the newest poll for one parliament when what is in hand aged out or another
     * parliament is being asked about.
     *
     * @param parliament the id dawum.de gives it, 0 for the Bundestag
     * @return true when there is a poll afterwards, fresh or not
     */
    public static boolean refreshIfStale(@Nullable final String parliament) {
        final String wanted = parliament == null || parliament.trim().isEmpty()
                ? DEFAULT_PARLIAMENT : parliament.trim();
        synchronized (PollsClient.class) {
            if (cached != null && wanted.equals(cachedFor)
                    && System.currentTimeMillis() - cachedAt < MAX_AGE_MILLIS) {
                return true;
            }
        }
        try {
            final Poll poll = newest(get(), wanted);
            synchronized (PollsClient.class) {
                if (poll != null) {
                    cached = poll;
                    cachedAt = System.currentTimeMillis();
                    cachedFor = wanted;
                }
                return cached != null;
            }
        } catch (final Exception e) {
            LOG.warn("could not fetch the polls", e);
            synchronized (PollsClient.class) {
                return cached != null;
            }
        }
    }

    /**
     * The newest poll for one parliament out of the whole file, or null when that parliament
     * is not in it. Split out from the request so it can be read from a canned file.
     */
    @Nullable
    public static Poll newest(final String body, final String parliament) throws Exception {
        final JSONObject root = new JSONObject(body);
        final JSONObject surveys = root.optJSONObject("Surveys");
        if (surveys == null) {
            return null;
        }
        final JSONObject parliaments = root.optJSONObject("Parliaments");
        final JSONObject institutes = root.optJSONObject("Institutes");
        final JSONObject parties = root.optJSONObject("Parties");

        String bestId = "";
        JSONObject best = null;
        for (final Iterator<String> it = surveys.keys(); it.hasNext(); ) {
            final String id = it.next();
            final JSONObject survey = surveys.optJSONObject(id);
            if (survey == null || !parliament.equals(survey.optString("Parliament_ID"))) {
                continue;
            }
            // the dates are written yyyy-MM-dd, so the later one is the larger string; two of
            // the same day are settled by the id, which counts up as they come in
            final String date = survey.optString("Date", "");
            if (best == null || date.compareTo(best.optString("Date", "")) > 0
                    || (date.equals(best.optString("Date", "")) && longer(id, bestId))) {
                best = survey;
                bestId = id;
            }
        }
        if (best == null) {
            return null;
        }

        final JSONObject results = best.optJSONObject("Results");
        final List<Share> shares = new ArrayList<>();
        if (results != null) {
            for (final Iterator<String> it = results.keys(); it.hasNext(); ) {
                final String party = it.next();
                final double value = results.optDouble(party, Double.NaN);
                if (Double.isNaN(value)) {
                    continue;
                }
                shares.add(new Share(name(parties, party, "Shortcut", party), (float) value));
            }
        }
        // strongest first, which is the order every poll is published in and the order a panel
        // is read in; the others, which dawum.de keeps as a party of its own, go last
        Collections.sort(shares, (a, b) -> Float.compare(b.percent, a.percent));
        return new Poll(
                name(parliaments, parliament, "Shortcut", ""),
                name(institutes, best.optString("Institute_ID"), "Name", ""),
                best.optString("Date", ""),
                asNumber(best.optString("Surveyed_Persons", "")),
                shares,
                publisher(root));
    }

    private static boolean longer(final String id, final String other) {
        return asNumber(id) > asNumber(other);
    }

    private static int asNumber(final String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (final Exception ignored) {
            return 0;
        }
    }

    private static String name(@Nullable final JSONObject table, final String id,
                               final String field, final String fallback) {
        if (table == null) {
            return fallback;
        }
        final JSONObject entry = table.optJSONObject(id);
        if (entry == null) {
            return fallback;
        }
        final String name = entry.optString(field, "").trim();
        return name.isEmpty() ? fallback : name;
    }

    /** Who to credit, as the file itself says. */
    private static String publisher(final JSONObject root) {
        final JSONObject database = root.optJSONObject("Database");
        final String said = database == null ? "" : database.optString("Publisher", "").trim();
        return said.isEmpty() ? "dawum.de" : said;
    }

    private static String get() throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(URL_COMPACT).openConnection();
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept", "application/json");
            final int status = connection.getResponseCode();
            if (status != 200) {
                throw new IllegalStateException("the poll archive answered " + status);
            }
            try (InputStream in = connection.getInputStream()) {
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                final byte[] chunk = new byte[8192];
                int read;
                while ((read = in.read(chunk)) > 0) {
                    out.write(chunk, 0, read);
                    if (out.size() > 2 * 1024 * 1024) {
                        break;
                    }
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
