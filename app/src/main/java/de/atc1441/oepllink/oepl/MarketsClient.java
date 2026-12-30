package de.atc1441.oepllink.oepl;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * What a share, an index or a coin is worth at the moment, for the panels that show prices.
 * <p>
 * One request for the whole watch list rather than one per symbol: the spark endpoint takes a
 * list of symbols and answers with the last price, the change on the day and a month of daily
 * closes for each of them, which is exactly what a price panel draws - a figure, a percentage
 * and a line. A tag that is written every quarter of an hour cannot afford ten requests on a
 * mobile connection, and the series is what lets a design say where the figure has come from
 * rather than only what it is.
 * <p>
 * The answer is cached, and a request that fails leaves the previous prices in place. A panel
 * on a wall showing this morning's price is worth more than a panel showing nothing, and the
 * figure carries the time it was fetched so that nobody has to guess which it is.
 */
public final class MarketsClient {
    private static final Logger LOG = LoggerFactory.getLogger(MarketsClient.class);

    private static final int TIMEOUT_MILLIS = 12000;
    /** Prices move all day; asking more often than this only costs battery and data. */
    private static final long MAX_AGE_MILLIS = 10 * 60 * 1000L;
    /** More rows than any panel can show, and the list is read down rather than searched. */
    public static final int MAX_SYMBOLS = 10;

    /** One line of the watch list: the symbol to ask for and what to call it on the panel. */
    public static final class Spec {
        public final String symbol;
        @Nullable
        public final String label;

        Spec(final String symbol, @Nullable final String label) {
            this.symbol = symbol;
            this.label = label;
        }
    }

    /** One price as it came back, with the name the watch list gave it. */
    public static final class Quote {
        public final String symbol;
        /** What the panel calls it: the configured name, else the symbol itself. */
        public final String label;
        public final float price;
        /** How much it moved today, in the currency it trades in. */
        public final float change;
        /** The same move as a percentage, which is what fits beside a figure. */
        public final float changePercent;
        /** The daily closes of the last weeks, oldest first, for a line under the figure. */
        public final float[] series;

        Quote(final String symbol, final String label, final float price, final float change,
              final float changePercent, final float[] series) {
            this.symbol = symbol;
            this.label = label;
            this.price = price;
            this.change = change;
            this.changePercent = changePercent;
            this.series = series;
        }

        /** The price as a panel shows it, with as many decimals as the figure deserves. */
        public String price() {
            return figure(price);
        }

        /** The move as a percentage, always with its sign, so a column of them lines up. */
        public String percent() {
            return String.format(Locale.getDefault(), "%+.1f %%", changePercent);
        }

        /** The move in money, with its sign. */
        public String moved() {
            return (change >= 0f ? "+" : "-") + figure(Math.abs(change));
        }

        public boolean rising() {
            return changePercent >= 0f;
        }

        /**
         * The currency sign this symbol trades in, guessed from the symbol itself.
         * <p>
         * Guessed because the one request that answers for ten symbols does not say. The
         * guess is right for the way symbols are written - a pair ends in its currency, a
         * German listing ends in .DE, an index has no currency at all - and a design that
         * does not want it simply leaves the variable out.
         */
        public String currency() {
            final String s = symbol.toUpperCase(Locale.ROOT);
            if (s.startsWith("^")) {
                return "";
            }
            final int dash = s.lastIndexOf('-');
            if (dash > 0 && s.length() - dash == 4) {
                return sign(s.substring(dash + 1));
            }
            final int dot = s.lastIndexOf('.');
            final String market = dot > 0 ? s.substring(dot + 1) : "";
            switch (market) {
                case "DE": case "F": case "BE": case "MU": case "SG": case "HM": case "DU":
                case "VI": case "PA": case "AS": case "BR": case "MI": case "MC": case "LS":
                case "IR": case "HE": case "AT":
                    return sign("EUR");
                case "L":
                    return sign("GBP");
                case "SW":
                    return sign("CHF");
                case "TO": case "V":
                    return sign("CAD");
                case "T":
                    return sign("JPY");
                case "AX":
                    return sign("AUD");
                case "ST":
                    return sign("SEK");
                case "OL":
                    return sign("NOK");
                case "CO":
                    return sign("DKK");
                default:
                    return sign("USD");
            }
        }

        private static String sign(final String code) {
            switch (code) {
                case "EUR": return "\u20ac";
                case "USD": return "$";
                case "GBP": return "\u00a3";
                case "JPY": return "\u00a5";
                default: return code;
            }
        }

        /**
         * A price with the decimals it is worth reading. Twenty thousand euro of bitcoin does
         * not want two decimal places on a panel read from the other side of a room, and a
         * share at 3.4012 does not want none.
         */
        private static String figure(final float value) {
            final float size = Math.abs(value);
            final String pattern = size >= 1000f ? "%,.0f" : size >= 10f ? "%,.2f"
                    : size >= 1f ? "%,.3f" : "%,.5f";
            return String.format(Locale.getDefault(), pattern, value);
        }
    }

    private static List<Quote> cached = Collections.emptyList();
    private static long cachedAt;
    private static String cachedFor = "";

    private MarketsClient() {
    }

    public static synchronized List<Quote> cached() {
        return cached;
    }

    /** When the prices in hand were fetched, 0 when none ever were. */
    public static synchronized long cachedAtMillis() {
        return cachedAt;
    }

    public static synchronized void invalidate() {
        cached = Collections.emptyList();
        cachedAt = 0L;
        cachedFor = "";
    }

    /**
     * The watch list as configured: one symbol per line or separated by commas, each of them
     * optionally followed by {@code | } and the name to print.
     */
    public static List<Spec> parseSymbols(@Nullable final String raw) {
        final List<Spec> specs = new ArrayList<>();
        if (raw == null) {
            return specs;
        }
        for (final String piece : raw.split("[\r\n,;]")) {
            final String trimmed = piece.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            final int bar = trimmed.indexOf('|');
            final String symbol = (bar < 0 ? trimmed : trimmed.substring(0, bar)).trim();
            final String label = bar < 0 ? "" : trimmed.substring(bar + 1).trim();
            // a symbol has no spaces in it; a line with one is a name somebody forgot the bar
            // in, and sending it would spend the request on nothing
            if (symbol.isEmpty() || symbol.contains(" ")) {
                LOG.warn("ignoring {}, which is not a symbol", symbol);
                continue;
            }
            specs.add(new Spec(symbol, label.isEmpty() ? null : label));
            if (specs.size() >= MAX_SYMBOLS) {
                break;
            }
        }
        return specs;
    }

    public static boolean configured(@Nullable final String symbols) {
        return !parseSymbols(symbols).isEmpty();
    }

    /**
     * Fetches the watch list when what is in hand aged out or the list itself changed.
     *
     * @return true when there are prices afterwards, fresh or not
     */
    public static boolean refreshIfStale(@Nullable final String symbols) {
        final List<Spec> specs = parseSymbols(symbols);
        if (specs.isEmpty()) {
            return false;
        }
        final StringBuilder signature = new StringBuilder();
        for (final Spec spec : specs) {
            signature.append(spec.symbol).append(' ');
        }
        final String asked = signature.toString();
        synchronized (MarketsClient.class) {
            if (!cached.isEmpty() && asked.equals(cachedFor)
                    && System.currentTimeMillis() - cachedAt < MAX_AGE_MILLIS) {
                return true;
            }
        }
        try {
            final List<Quote> quotes = parse(get(asked(specs)), specs);
            synchronized (MarketsClient.class) {
                if (!quotes.isEmpty()) {
                    cached = quotes;
                    cachedAt = System.currentTimeMillis();
                    cachedFor = asked;
                }
                return !cached.isEmpty();
            }
        } catch (final Exception e) {
            LOG.warn("could not fetch the prices", e);
            synchronized (MarketsClient.class) {
                return !cached.isEmpty();
            }
        }
    }

    /** Split out from the request so the reading can be tested on a canned answer. */
    public static List<Quote> parse(final String body, final List<Spec> specs) throws Exception {
        final JSONObject root = new JSONObject(body);
        final List<Quote> quotes = new ArrayList<>(specs.size());
        for (final Spec spec : specs) {
            final JSONObject one = root.optJSONObject(spec.symbol);
            if (one == null) {
                LOG.info("no price for {}", spec.symbol);
                continue;
            }
            final JSONArray closes = one.optJSONArray("close");
            final List<Float> series = new ArrayList<>();
            if (closes != null) {
                for (int i = 0; i < closes.length(); i++) {
                    final double value = closes.optDouble(i, Double.NaN);
                    if (!Double.isNaN(value)) {
                        series.add((float) value);
                    }
                }
            }
            float price = (float) one.optDouble("fulldayPrice", Double.NaN);
            if (Float.isNaN(price) && !series.isEmpty()) {
                price = series.get(series.size() - 1);
            }
            if (Float.isNaN(price) || price == 0f) {
                continue;
            }
            float percent = (float) one.optDouble("fulldayChangePercent", Double.NaN);
            float moved = (float) one.optDouble("fulldayChange", Double.NaN);
            final double before = one.optDouble("chartPreviousClose", Double.NaN);
            if (Float.isNaN(percent) && !Double.isNaN(before) && before != 0d) {
                // an answer without the day's move still carries where the range started,
                // which for a range of one day is the same figure
                moved = price - (float) before;
                percent = moved / (float) before * 100f;
            }
            if (Float.isNaN(moved) && !Float.isNaN(percent)) {
                moved = price * percent / 100f;
            }
            final float[] line = new float[series.size()];
            for (int i = 0; i < line.length; i++) {
                line[i] = series.get(i);
            }
            quotes.add(new Quote(spec.symbol,
                    spec.label == null ? spec.symbol : spec.label, price,
                    Float.isNaN(moved) ? 0f : moved, Float.isNaN(percent) ? 0f : percent, line));
        }
        return quotes;
    }

    private static String asked(final List<Spec> specs) throws Exception {
        final StringBuilder list = new StringBuilder();
        for (final Spec spec : specs) {
            if (list.length() > 0) {
                list.append(',');
            }
            list.append(spec.symbol);
        }
        return "https://query1.finance.yahoo.com/v8/finance/spark?symbols="
                + URLEncoder.encode(list.toString(), StandardCharsets.UTF_8.name())
                + "&range=1mo&interval=1d";
    }

    private static String get(final String url) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept", "application/json");
            // the service turns away a client that does not name itself; the name says nothing
            // about the phone or whose it is
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android)");
            final int status = connection.getResponseCode();
            if (status != 200) {
                throw new IllegalStateException("the price service answered " + status);
            }
            try (InputStream in = connection.getInputStream()) {
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                final byte[] chunk = new byte[4096];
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
