package de.atc1441.oepllink.oepl;

import android.content.Context;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * How much of which pollen is in the air, today and over the next few days.
 * <p>
 * The figures come from the same place as the weather: Open-Meteo, whose air quality service
 * carries the European pollen forecast of the Copernicus atmosphere service. That matters for
 * two reasons - the place this app already knows for a display is the place the count is asked
 * for, with no second search and no second account, and a phone that is already allowed to ask
 * one service needs no further permission to ask this one.
 * <p>
 * The hours are fetched rather than a daily summary because the service publishes no daily
 * summary for pollen, and because what somebody with hay fever wants to know is not the average
 * of a day: it is the worst hour of it. So each day is reduced to its highest count, which is
 * what the calendar draws and what the words are chosen from.
 * <p>
 * Outside Europe the forecast has nothing to say and the service answers with nothing rather
 * than with zero. A count that is not known stays {@link #UNKNOWN} all the way to the panel,
 * where it is drawn as a gap - a panel claiming no pollen in Tokyo would be worse than a panel
 * admitting it does not know.
 */
public final class PollenClient {
    private static final Logger LOG = LoggerFactory.getLogger(PollenClient.class);

    private static final String ENDPOINT = "https://air-quality-api.open-meteo.com/v1/air-quality";
    private static final int TIMEOUT_MILLIS = 12000;
    /** Pollen counts are published by the hour, so this is as fresh as it ever gets. */
    private static final long MAX_AGE_MILLIS = 60 * 60 * 1000L;
    /** Today and three more: a week of columns is unreadable on a price tag. */
    public static final int DAYS = 4;
    /** What a count says when the forecast does not cover this place. */
    public static final float UNKNOWN = -1f;

    /**
     * Where each allergen's count crosses into the next band, in grains per cubic metre.
     * <p>
     * They differ per plant because the plants differ: fifty grains of mugwort is a bad day
     * and fifty grains of birch is a quiet one. The numbers are the ones the European
     * forecasts are read with, and the bands they make are what the words below name.
     */
    private static final float[][] BANDS = {
            {1f, 10f, 50f, 500f},   // alder
            {1f, 10f, 50f, 500f},   // birch
            {1f, 20f, 50f, 200f},   // grass
            {1f, 5f, 25f, 50f},     // mugwort
            {1f, 5f, 20f, 50f},     // ragweed
            {1f, 20f, 50f, 200f},   // olive
    };

    /** One reading of the air at one place. */
    public static final class Pollen {
        /** What the place is called, when the forecast said; else an empty string. */
        public final String place;
        /** The count right now, one per {@link ContentSources#ALLERGENS}. */
        public final float[] now;
        /** The worst hour of each day, [allergen][day], today first. */
        public final float[][] days;
        /** The weekday of each day, abbreviated, for the head of a calendar. */
        public final String[] dayNames;
        /** The European air quality index, -1 when it was not given. */
        public final int aqi;
        public final float pm10;
        public final float pm25;
        public final float uv;
        public final long fetchedAt;

        Pollen(final String place, final float[] now, final float[][] days,
               final String[] dayNames, final int aqi, final float pm10, final float pm25,
               final float uv) {
            this.place = place;
            this.now = now;
            this.days = days;
            this.dayNames = dayNames;
            this.aqi = aqi;
            this.pm10 = pm10;
            this.pm25 = pm25;
            this.uv = uv;
            this.fetchedAt = System.currentTimeMillis();
        }

        /** The count of one allergen right now, {@link #UNKNOWN} when it is not known. */
        public float now(final String allergen) {
            final int at = indexOf(allergen);
            return at < 0 ? UNKNOWN : now[at];
        }

        /** The worst hour of one day for one allergen. */
        public float day(final String allergen, final int day) {
            final int at = indexOf(allergen);
            return at < 0 || day < 0 || day >= days[0].length ? UNKNOWN : days[at][day];
        }

        /** Which allergen is worst right now, or an empty string when none of them is up. */
        public String worst() {
            String found = "";
            float most = 0f;
            for (int i = 0; i < now.length; i++) {
                if (now[i] > most && ContentSources.allergicTo(ContentSources.ALLERGENS[i])) {
                    most = now[i];
                    found = ContentSources.ALLERGENS[i];
                }
            }
            return found;
        }

        /** The highest band any of the wanted allergens reaches right now, 0 to 4. */
        public int worstBand() {
            int highest = 0;
            for (final String allergen : ContentSources.allergies()) {
                highest = Math.max(highest, band(allergen, now(allergen)));
            }
            return highest;
        }
    }

    @Nullable
    private static Pollen cached;
    private static String cachedFor = "";

    private PollenClient() {
    }

    @Nullable
    public static synchronized Pollen cached() {
        return cached;
    }

    public static synchronized void invalidate() {
        cached = null;
        cachedFor = "";
    }

    /** Which of the six this is, or -1. */
    public static int indexOf(final String allergen) {
        final String wanted = allergen == null ? "" : allergen.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < ContentSources.ALLERGENS.length; i++) {
            if (ContentSources.ALLERGENS[i].equals(wanted)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Which band a count falls in: 0 nothing, 1 a little, 2 some, 3 a lot, 4 as bad as it gets.
     * An unknown count is nothing at all rather than band zero, so a caller can tell them apart.
     */
    public static int band(final String allergen, final float count) {
        final int at = indexOf(allergen);
        if (at < 0 || count < 0f) {
            return 0;
        }
        int band = 0;
        for (final float edge : BANDS[at]) {
            if (count >= edge) {
                band++;
            }
        }
        return band;
    }

    /** What a band is called in the app's language. */
    public static String bandName(final Context context, final int band) {
        switch (Math.max(0, Math.min(4, band))) {
            case 1: return context.getString(R.string.pollen_band_low);
            case 2: return context.getString(R.string.pollen_band_some);
            case 3: return context.getString(R.string.pollen_band_high);
            case 4: return context.getString(R.string.pollen_band_very_high);
            default: return context.getString(R.string.pollen_band_none);
        }
    }

    /**
     * Fetches the count for one place when what is in hand aged out or another place is being
     * asked about.
     *
     * @param place a town name or "lat,lon", as a display's weather location is stored
     * @return true when there is a count afterwards, fresh or not
     */
    public static boolean refreshIfStale(@Nullable final String place) {
        if (place == null || place.trim().isEmpty()) {
            return false;
        }
        final String wanted = place.trim();
        synchronized (PollenClient.class) {
            if (cached != null && wanted.equals(cachedFor)
                    && System.currentTimeMillis() - cached.fetchedAt < MAX_AGE_MILLIS) {
                return true;
            }
        }
        try {
            final OpenMeteoClient.Place where = OpenMeteoClient.resolve(wanted);
            if (where == null) {
                LOG.warn("no such place for the pollen count: {}", wanted);
                return false;
            }
            final String url = ENDPOINT
                    + "?latitude=" + where.latitude + "&longitude=" + where.longitude
                    + "&current=european_aqi,pm10,pm2_5,uv_index"
                    + "&hourly=alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,"
                    + "ragweed_pollen,olive_pollen"
                    + "&timezone=auto&forecast_days=" + DAYS;
            final Pollen pollen = parse(new JSONObject(get(url)),
                    where.name == null ? "" : where.name);
            synchronized (PollenClient.class) {
                cached = pollen;
                cachedFor = wanted;
            }
            return true;
        } catch (final Exception e) {
            LOG.warn("could not fetch the pollen count", e);
            synchronized (PollenClient.class) {
                return cached != null;
            }
        }
    }

    /** Split out from the request so the reading can be tested on a canned answer. */
    public static Pollen parse(final JSONObject doc, final String place) {
        final JSONObject current = doc.optJSONObject("current");
        final JSONObject hourly = doc.optJSONObject("hourly");
        final float[] now = new float[ContentSources.ALLERGENS.length];
        final float[][] days = new float[ContentSources.ALLERGENS.length][DAYS];
        for (int i = 0; i < now.length; i++) {
            now[i] = UNKNOWN;
            for (int d = 0; d < DAYS; d++) {
                days[i][d] = UNKNOWN;
            }
        }
        final String[] dayNames = new String[DAYS];
        for (int d = 0; d < DAYS; d++) {
            dayNames[d] = "";
        }

        final JSONArray times = hourly == null ? null : hourly.optJSONArray("time");
        if (times != null) {
            // the hours come as local stamps, "2026-12-30T14:00", so the day is the first ten
            // characters of one and the days are already in order
            final List<String> dates = new ArrayList<>(DAYS);
            for (int i = 0; i < times.length(); i++) {
                final String stamp = times.optString(i, "");
                if (stamp.length() < 10) {
                    continue;
                }
                final String date = stamp.substring(0, 10);
                if (!dates.contains(date) && dates.size() < DAYS) {
                    dates.add(date);
                }
            }
            for (int d = 0; d < dates.size(); d++) {
                dayNames[d] = weekday(dates.get(d));
            }
            for (int a = 0; a < ContentSources.ALLERGENS.length; a++) {
                final JSONArray series =
                        hourly.optJSONArray(ContentSources.ALLERGENS[a] + "_pollen");
                if (series == null) {
                    continue;
                }
                for (int i = 0; i < times.length() && i < series.length(); i++) {
                    final String stamp = times.optString(i, "");
                    if (stamp.length() < 10 || series.isNull(i)) {
                        continue;
                    }
                    final int day = dates.indexOf(stamp.substring(0, 10));
                    if (day < 0) {
                        continue;
                    }
                    final float value = (float) series.optDouble(i, Double.NaN);
                    if (Float.isNaN(value)) {
                        continue;
                    }
                    days[a][day] = Math.max(days[a][day] == UNKNOWN ? 0f : days[a][day], value);
                }
            }
        }
        if (current != null) {
            for (int a = 0; a < ContentSources.ALLERGENS.length; a++) {
                final String field = ContentSources.ALLERGENS[a] + "_pollen";
                if (!current.isNull(field)) {
                    final float value = (float) current.optDouble(field, Double.NaN);
                    if (!Float.isNaN(value)) {
                        now[a] = value;
                    }
                }
            }
        }
        return new Pollen(place, now, days, dayNames,
                current == null ? -1 : (int) Math.round(current.optDouble("european_aqi", -1d)),
                current == null ? UNKNOWN : (float) current.optDouble("pm10", UNKNOWN),
                current == null ? UNKNOWN : (float) current.optDouble("pm2_5", UNKNOWN),
                current == null ? UNKNOWN : (float) current.optDouble("uv_index", UNKNOWN));
    }

    /** A yyyy-MM-dd as the abbreviated weekday of the app's language. */
    private static String weekday(final String date) {
        try {
            final Date when = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(date);
            return when == null ? "" : new SimpleDateFormat("EE", Locale.getDefault())
                    .format(when);
        } catch (final Exception ignored) {
            return "";
        }
    }

    private static String get(final String url) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept", "application/json");
            final int status = connection.getResponseCode();
            if (status != 200) {
                throw new IllegalStateException("the air quality service answered " + status);
            }
            try (InputStream in = connection.getInputStream()) {
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                final byte[] chunk = new byte[8192];
                int read;
                while ((read = in.read(chunk)) > 0) {
                    out.write(chunk, 0, read);
                    if (out.size() > 512 * 1024) {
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
