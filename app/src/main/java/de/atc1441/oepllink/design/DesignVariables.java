package de.atc1441.oepllink.design;

import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.atc1441.oepllink.core.CalendarEvent;
import de.atc1441.oepllink.oepl.ContentSources;
import de.atc1441.oepllink.oepl.MarketsClient;
import de.atc1441.oepllink.oepl.PollenClient;
import de.atc1441.oepllink.oepl.PollsClient;
import de.atc1441.oepllink.oepl.PhoneStateStore;
import de.atc1441.oepllink.oepl.card.OeplRssClient;
import de.atc1441.oepllink.oepl.WmoConditions;
import de.atc1441.oepllink.oepl.card.OeplDays;
import de.atc1441.oepllink.oepl.card.OeplReading;
import de.atc1441.oepllink.oepl.card.OeplWeather;

/**
 * What {@code {{...}}} may say in a written design, and what it says right now.
 * <p>
 * The catalogue and the resolver are one class on purpose. A list of variables that is written
 * out for somebody composing a design, and a lookup that answers at drawing time, will drift
 * apart the moment they live in two places - and the one thing an outside author cannot check
 * is whether the name they were given is the name that is read.
 */
public final class DesignVariables {

    /** One name an author may use, with what it means and what it says at this moment. */
    public static final class Variable {
        public final String name;
        public final String about;
        public final String example;

        Variable(final String name, final String about, final String example) {
            this.name = name;
            this.about = about;
            this.example = example;
        }
    }

    private DesignVariables() {
    }

    /** Replaces every {{name}} in a line; an unknown name becomes nothing at all. */
    public static String fill(@Nullable final String text, final DesignData data) {
        if (text == null || text.isEmpty() || text.indexOf('{') < 0) {
            return text == null ? "" : text;
        }
        final StringBuilder out = new StringBuilder(text.length() + 16);
        int i = 0;
        while (i < text.length()) {
            final int open = text.indexOf("{{", i);
            if (open < 0) {
                out.append(text, i, text.length());
                break;
            }
            final int close = text.indexOf("}}", open + 2);
            if (close < 0) {
                out.append(text, i, text.length());
                break;
            }
            out.append(text, i, open);
            out.append(firstThatSaysSomething(text.substring(open + 2, close).trim(), data));
            i = close + 2;
        }
        return out.toString();
    }

    /** What one name says, or an empty string when nothing here knows it. */
    /**
     * One placeholder, which may name more than one thing: {@code {{text|display.name}}} is
     * the text this display was given, and failing that its name.
     * <p>
     * A design is written once and lands on displays that have been set up to different
     * depths. A door sign built on {@code {{text}}} alone is a blank panel with a frame around
     * it until somebody types something into that display's settings, and a blank panel reads
     * as a fault rather than as a question. The parts are tried in turn and the first that
     * says anything wins; a part nobody knows is taken for the words it is, so
     * {@code {{text|Frei}}} ends in a word rather than in nothing.
     */
    static String firstThatSaysSomething(final String names, final DesignData data) {
        if (names.indexOf('|') < 0) {
            return value(names, data);
        }
        final String[] parts = names.split("\\|");
        for (int i = 0; i < parts.length; i++) {
            final String one = parts[i].trim();
            if (one.isEmpty()) {
                continue;
            }
            final String said = value(one, data);
            if (!said.isEmpty()) {
                return said;
            }
            // the last part may be the words themselves rather than the name of something
            if (i == parts.length - 1 && !knows(one)) {
                return one;
            }
        }
        return "";
    }

    /** Whether this is the name of something the app answers, however it answers today. */
    private static boolean knows(final String name) {
        return name.startsWith("now.") || name.startsWith("weather.")
                || name.startsWith("display.") || name.startsWith("event.")
                || name.startsWith("note.") || name.startsWith("reading.")
                || name.startsWith("phone.") || name.startsWith("app.")
                || name.startsWith("news.") || name.startsWith("market.")
                || name.startsWith("poll.") || name.startsWith("pollen.")
                || name.startsWith("air.")
                || "text".equals(name);
    }

    public static String value(final String name, final DesignData data) {
        if (name.isEmpty()) {
            return "";
        }
        final Calendar now = Calendar.getInstance();
        switch (name) {
            case "now.time": return format("HH:mm", now.getTime());
            case "now.date": return format("d. MMMM", now.getTime());
            case "now.dateShort": return format("dd.MM.", now.getTime());
            case "now.weekday": return format("EEEE", now.getTime());
            case "now.weekdayShort": return format("EE", now.getTime());
            case "now.day": return String.valueOf(now.get(Calendar.DAY_OF_MONTH));
            case "now.month": return String.valueOf(now.get(Calendar.MONTH) + 1);
            case "now.monthName": return format("MMMM", now.getTime());
            case "now.year": return String.valueOf(now.get(Calendar.YEAR));
            case "now.week": return String.valueOf(now.get(Calendar.WEEK_OF_YEAR));
            case "now.hour": return two(now.get(Calendar.HOUR_OF_DAY));
            case "now.minute": return two(now.get(Calendar.MINUTE));
            case "now.monthShort": return format("MMM", now.getTime());
            case "now.dateIso": return format("yyyy-MM-dd", now.getTime());
            case "now.dayOfYear": return String.valueOf(now.get(Calendar.DAY_OF_YEAR));
            case "now.daysLeftInYear": return String.valueOf(
                    now.getActualMaximum(Calendar.DAY_OF_YEAR) - now.get(Calendar.DAY_OF_YEAR));
            // a door sign that says good morning is a different sign at six in the evening
            case "now.greeting": return greeting(now.get(Calendar.HOUR_OF_DAY), data);
            default:
                break;
        }
        if (name.startsWith("weather.")) {
            return weather(name.substring(8), data);
        }
        if (name.startsWith("display.")) {
            return display(name.substring(8), data);
        }
        if (name.startsWith("event.")) {
            return event(name.substring(6), data);
        }
        if (name.startsWith("note.")) {
            return note(name.substring(5), data);
        }
        if (name.startsWith("reading.")) {
            return reading(name.substring(8), data);
        }
        if (name.startsWith("phone.")) {
            return phone(name.substring(6), data);
        }
        if (name.startsWith("app.")) {
            return app(name.substring(4), data);
        }
        if (name.startsWith("news.")) {
            return news(name.substring(5), data);
        }
        if (name.startsWith("market.")) {
            return market(name.substring(7), data);
        }
        if (name.startsWith("pollen.")) {
            return pollen(name.substring(7), data);
        }
        if (name.startsWith("poll.")) {
            return poll(name.substring(5), data);
        }
        if (name.startsWith("air.")) {
            return air(name.substring(4), data);
        }
        if ("text".equals(name)) {
            return data.ownText();
        }
        return "";
    }

    // ------------------------------------------------------------------ the groups

    private static String weather(final String key, final DesignData data) {
        final OeplWeather w = data.weather;
        if (w == null) {
            return "";
        }
        if (key.startsWith("d") && key.length() > 2 && key.charAt(2) == '.') {
            final int day = key.charAt(1) - '0';
            final List<OeplWeather.Day> days = w.upcomingDays();
            if (day < 1 || day > days.size()) {
                return "";
            }
            final OeplWeather.Day d = days.get(day - 1);
            switch (key.substring(3)) {
                case "name": return d.epochSeconds <= 0 ? ""
                        : w.format("EE").format(new Date(d.epochSeconds * 1000L));
                case "min": return degrees(d.minTemperature);
                case "max": return degrees(d.maxTemperature);
                case "rain": return d.precipitation < 0f ? ""
                        : Math.round(d.precipitation) + " mm";
                case "condition": return WmoConditions.describe(d.wmoCode);
                default: return "";
            }
        }
        if (key.startsWith("h") && key.length() > 2 && key.indexOf('.') > 0) {
            return hour(key, w);
        }
        switch (key) {
            // The forecast carries a name only when the service sent one back, and for a
            // place given as plain coordinates it does not. Falling through to the name that
            // was picked for this display keeps the heading on the panel instead of leaving a
            // blank where a town was yesterday.
            case "place": return w.location != null && !w.location.trim().isEmpty()
                    ? w.location
                    : de.atc1441.oepllink.oepl.OEPLPrefs.weatherPlaceName(data.prefs);
            case "temp": return one(w.current.temperature) + "°";
            case "tempRound": return degrees(w.current.temperature);
            case "min": return w.days.isEmpty() ? "" : degrees(w.days.get(0).minTemperature);
            case "max": return w.days.isEmpty() ? "" : degrees(w.days.get(0).maxTemperature);
            case "condition": return WmoConditions.describe(w.current.wmoCode);
            case "wind": return one(w.current.windSpeed) + " m/s";
            case "windBft": return String.valueOf(beaufort(w.current.windSpeed));
            case "humidity": return w.current.humidity < 0 ? "" : w.current.humidity + " %";
            case "rain": return w.days.isEmpty() || w.days.get(0).precipitation < 0f ? ""
                    : Math.round(w.days.get(0).precipitation) + " mm";
            case "sunrise": return w.sunrise <= 0 ? ""
                    : w.format("HH:mm").format(new Date(w.sunrise * 1000L));
            case "sunset": return w.sunset <= 0 ? ""
                    : w.format("HH:mm").format(new Date(w.sunset * 1000L));
            case "dayLength": return w.sunrise <= 0 || w.sunset <= w.sunrise ? ""
                    : span(w.sunset - w.sunrise);
            case "windDir": return compass(w.current.windDirection);
            case "moon": return moonWords(w.moonPhase >= 0
                    ? w.moonPhase : DesignCard.moonDegreesNow());
            case "updated": return format("HH:mm", new Date(w.fetchedAt));
            case "hours": return String.valueOf(w.hours.size());
            default: return "";
        }
    }

    /** One of the hours ahead: {@code weather.h1.temp} is the next full hour. */
    private static String hour(final String key, final OeplWeather w) {
        final int dot = key.indexOf('.');
        final int wanted;
        try {
            wanted = Integer.parseInt(key.substring(1, dot));
        } catch (final NumberFormatException e) {
            return "";
        }
        if (wanted < 1) {
            return "";
        }
        final long now = System.currentTimeMillis() / 1000L;
        int seen = 0;
        for (final OeplWeather.Hour h : w.hours) {
            if (h.epochSeconds < now) {
                continue;
            }
            if (++seen < wanted) {
                continue;
            }
            switch (key.substring(dot + 1)) {
                case "time": return w.format("HH").format(new Date(h.epochSeconds * 1000L))
                        + " h";
                case "temp": return degrees(h.temperature);
                case "rain": return h.precipitation < 0f ? ""
                        : one(h.precipitation) + " mm";
                case "condition": return WmoConditions.describe(h.wmoCode);
                default: return "";
            }
        }
        return "";
    }

    private static String display(final String key, final DesignData data) {
        switch (key) {
            case "name": return data.display.getAliasOrName();
            case "address": return data.display.getAddress();
            case "battery": {
                final int mv = data.batteryMillivolts();
                return mv <= 0 ? "" : de.atc1441.oepllink.oepl.OEPLPrefs.batteryPercent(mv) + " %";
            }
            case "voltage": {
                final int mv = data.batteryMillivolts();
                return mv <= 0 ? "" : String.format(Locale.ROOT, "%.2f V", mv / 1000f);
            }
            case "temperature": {
                final int t = data.panelTemperature();
                return t <= -100 ? "" : t + " °C";
            }
            case "width": return String.valueOf(data.panelWidth);
            case "height": return String.valueOf(data.panelHeight);
            case "colors": return String.valueOf(data.panelColors);
            // a dash rather than nothing: a design that puts a clock beside this one had the
            // clock standing on its own on every display that has not been written to yet
            case "updated": return data.lastUpdate() <= 0 ? "-"
                    : format("HH:mm", new Date(data.lastUpdate()));
            case "heard": return data.lastHeard() <= 0 ? "-"
                    : format("HH:mm", new Date(data.lastHeard()));
            case "updatedAgo": return data.lastUpdate() <= 0 ? "-"
                    : ago(System.currentTimeMillis() - data.lastUpdate());
            case "heardAgo": return data.lastHeard() <= 0 ? "-"
                    : ago(System.currentTimeMillis() - data.lastHeard());
            case "next": {
                final long due = data.prefs.getLong(
                        de.atc1441.oepllink.oepl.OEPLStatusStore.NEXT_DUE_MILLIS, 0L);
                return due <= 0 ? "-" : format("HH:mm", new Date(due));
            }
            case "model": {
                final int hardware = data.prefs.getInt(
                        de.atc1441.oepllink.oepl.OEPLPrefs.DETECTED_HARDWARE_TYPE, -1);
                final de.atc1441.oepllink.oepl.OEPLTagTypes.TagType type =
                        hardware < 0 ? null
                                : de.atc1441.oepllink.oepl.OEPLTagTypes.byHardwareType(hardware);
                return type == null ? "" : type.name;
            }
            case "firmware": {
                final int version = data.prefs.getInt(
                        de.atc1441.oepllink.oepl.OEPLPrefs.DETECTED_FIRMWARE, -1);
                return version < 0 ? "" : String.valueOf(version);
            }
            case "rssi": {
                final int rssi = data.prefs.getInt(
                        de.atc1441.oepllink.oepl.OEPLStatusStore.LAST_RSSI, 0);
                return rssi == 0 ? "" : rssi + " dBm";
            }
            case "sent": return String.valueOf(data.prefs.getInt(
                    de.atc1441.oepllink.oepl.OEPLStatusStore.COUNT_TRANSFERS, 0));
            case "panel": return data.panelWidth + "x" + data.panelHeight;
            default: return "";
        }
    }

    /** The phone this app runs on. */
    private static String phone(final String key, final DesignData data) {
        switch (key) {
            case "battery": return data.phoneBattery < 0 ? "" : data.phoneBattery + " %";
            case "model": return android.os.Build.MODEL == null ? "" : android.os.Build.MODEL;
            case "track": {
                final de.atc1441.oepllink.core.MusicInfo music = PhoneStateStore.music();
                return music == null || music.getTrack() == null ? "" : music.getTrack();
            }
            case "artist": {
                final de.atc1441.oepllink.core.MusicInfo music = PhoneStateStore.music();
                return music == null || music.getArtist() == null ? "" : music.getArtist();
            }
            case "playing": return PhoneStateStore.musicPlaying() ? "1" : "";
            default: return "";
        }
    }

    /** The app itself, for a panel that says which version wrote it. */
    private static String app(final String key, final DesignData data) {
        switch (key) {
            case "name": return data.context.getString(
                    de.atc1441.oepllink.R.string.app_name);
            case "version": return de.atc1441.oepllink.net.AppUpdates.installedVersion(
                    data.context);
            default: return "";
        }
    }

    /** The feed: how many headlines there are, what the feed is called, and each headline. */
    private static String news(final String key, final DesignData data) {
        if ("count".equals(key)) {
            return String.valueOf(data.headlines.size());
        }
        if ("source".equals(key)) {
            return data.feedTitle;
        }
        if ("updated".equals(key)) {
            final long at = OeplRssClient.cachedAtMillis();
            return at <= 0 ? "" : format("HH:mm", new Date(at));
        }
        final int dot = key.indexOf('.');
        if (dot <= 0) {
            return "";
        }
        final int index;
        try {
            index = Integer.parseInt(key.substring(0, dot));
        } catch (final NumberFormatException e) {
            return "";
        }
        if (index < 1 || index > data.headlines.size()) {
            return "";
        }
        final OeplRssClient.Item item = data.headlines.get(index - 1);
        switch (key.substring(dot + 1)) {
            case "title": return item.title == null ? "" : item.title;
            case "body": return item.description == null ? "" : item.description;
            default: return "";
        }
    }

    /**
     * The watch list. A row is named by its place in the list, {@code market.1.price}, or by
     * the symbol itself, {@code market.BTC-EUR.price} - the first is what a design written for
     * anybody's list wants, the second what a design written for one's own list wants.
     */
    private static String market(final String key, final DesignData data) {
        if ("count".equals(key)) {
            return String.valueOf(data.quotes.size());
        }
        if ("updated".equals(key)) {
            final long at = de.atc1441.oepllink.oepl.MarketsClient.cachedAtMillis();
            return at <= 0 ? "" : format("HH:mm", new Date(at));
        }
        final int dot = key.lastIndexOf('.');
        if (dot <= 0) {
            return "";
        }
        final MarketsClient.Quote quote = quoteOf(key.substring(0, dot), data);
        if (quote == null) {
            return "";
        }
        switch (key.substring(dot + 1)) {
            case "name": return quote.label;
            case "symbol": return quote.symbol;
            case "price": return quote.price();
            case "cur": return quote.currency();
            case "money": return quote.currency().isEmpty() ? quote.price()
                    : quote.price() + " " + quote.currency();
            case "change": return quote.percent();
            case "changeAbs": return quote.moved();
            case "sign": return quote.rising() ? "+" : "-";
            default: return "";
        }
    }

    @Nullable
    private static MarketsClient.Quote quoteOf(final String which, final DesignData data) {
        try {
            final int index = Integer.parseInt(which);
            return index < 1 || index > data.quotes.size() ? null : data.quotes.get(index - 1);
        } catch (final NumberFormatException notANumber) {
            for (final MarketsClient.Quote quote : data.quotes) {
                if (quote.symbol.equalsIgnoreCase(which)
                        || quote.label.equalsIgnoreCase(which)) {
                    return quote;
                }
            }
            return null;
        }
    }

    /**
     * The polls. As with the watch list, a party is named by its rank, {@code poll.1.party},
     * or by its own abbreviation, {@code poll.SPD.value}.
     */
    private static String poll(final String key, final DesignData data) {
        final PollsClient.Poll poll = data.poll;
        if (poll == null) {
            return "";
        }
        switch (key) {
            case "count": return String.valueOf(poll.shares.size());
            case "parliament": return poll.parliament;
            case "institute": return poll.institute;
            case "source": return poll.publisher;
            case "persons": return poll.persons <= 0 ? "" : String.valueOf(poll.persons);
            case "date": return day(poll.date);
            case "lead": return poll.shares.isEmpty() ? ""
                    : poll.shares.get(0).party;
            case "margin": {
                if (poll.shares.size() < 2) {
                    return "";
                }
                final float gap = poll.shares.get(0).percent - poll.shares.get(1).percent;
                return String.format(Locale.getDefault(), "%+.0f", gap);
            }
            default: break;
        }
        final int dot = key.lastIndexOf('.');
        if (dot <= 0) {
            return "";
        }
        final PollsClient.Share share = shareOf(key.substring(0, dot), poll);
        if (share == null) {
            return "";
        }
        switch (key.substring(dot + 1)) {
            case "party": return share.party;
            case "value": return share.percent();
            case "number": return String.format(Locale.getDefault(), "%.0f", share.percent);
            default: return "";
        }
    }

    @Nullable
    private static PollsClient.Share shareOf(final String which, final PollsClient.Poll poll) {
        try {
            final int index = Integer.parseInt(which);
            return index < 1 || index > poll.shares.size() ? null : poll.shares.get(index - 1);
        } catch (final NumberFormatException notANumber) {
            for (final PollsClient.Share share : poll.shares) {
                if (share.party.equalsIgnoreCase(which)) {
                    return share;
                }
            }
            return null;
        }
    }

    /**
     * What is in the air. The rows run over the pollen that was ticked under Content, so
     * {@code pollen.1.name} is the first of somebody's own allergies rather than the first of
     * six; naming one of them, {@code pollen.birch.level}, works whether it was ticked or not.
     */
    private static String pollen(final String key, final DesignData data) {
        final PollenClient.Pollen pollen = data.pollen;
        if (pollen == null) {
            return "";
        }
        switch (key) {
            case "count": return String.valueOf(ContentSources.allergies().size());
            case "place": return pollen.place.isEmpty()
                    ? de.atc1441.oepllink.oepl.OEPLPrefs.weatherPlaceName(data.prefs)
                    : pollen.place;
            case "updated": return format("HH:mm", new Date(pollen.fetchedAt));
            case "worst": {
                final String worst = pollen.worst();
                return worst.isEmpty() ? "" : ContentSources.allergenName(data.context, worst);
            }
            case "level": return PollenClient.bandName(data.context, pollen.worstBand());
            // the same as a figure, 0 to 4, for a bar that fills to it
            case "band": return String.valueOf(pollen.worstBand());
            default: break;
        }
        if (key.startsWith("d") && key.length() > 2 && key.charAt(2) == '.') {
            final int day = key.charAt(1) - '1';
            if (day < 0 || day >= pollen.dayNames.length) {
                return "";
            }
            return "name".equals(key.substring(3)) ? pollen.dayNames[day] : "";
        }
        final int dot = key.lastIndexOf('.');
        if (dot <= 0) {
            return "";
        }
        final String allergen = allergenOf(key.substring(0, dot));
        if (allergen.isEmpty()) {
            return "";
        }
        final float count = pollen.now(allergen);
        switch (key.substring(dot + 1)) {
            case "name": return ContentSources.allergenName(data.context, allergen);
            case "level": return count < 0f ? ""
                    : PollenClient.bandName(data.context, PollenClient.band(allergen, count));
            case "band": return count < 0f ? ""
                    : String.valueOf(PollenClient.band(allergen, count));
            case "value": return count < 0f ? "" : Math.round(count) + "";
            default: return "";
        }
    }

    /** A row of the pollen list by rank, or one of the six by name. */
    private static String allergenOf(final String which) {
        try {
            final int index = Integer.parseInt(which);
            final java.util.List<String> wanted = ContentSources.allergies();
            return index < 1 || index > wanted.size() ? "" : wanted.get(index - 1);
        } catch (final NumberFormatException notANumber) {
            return PollenClient.indexOf(which) < 0 ? "" : which.toLowerCase(Locale.ROOT);
        }
    }

    /** The air itself, which comes with the pollen in the same answer. */
    private static String air(final String key, final DesignData data) {
        final PollenClient.Pollen pollen = data.pollen;
        if (pollen == null) {
            return "";
        }
        switch (key) {
            case "aqi": return pollen.aqi < 0 ? "" : String.valueOf(pollen.aqi);
            case "pm10": return pollen.pm10 < 0f ? "" : Math.round(pollen.pm10) + "";
            case "pm25": return pollen.pm25 < 0f ? "" : Math.round(pollen.pm25) + "";
            case "uv": return pollen.uv < 0f ? "" : one(pollen.uv);
            default: return "";
        }
    }

    /** A yyyy-MM-dd as the app writes a date. */
    private static String day(final String iso) {
        try {
            final Date when = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(iso);
            return when == null ? iso : format("dd.MM.", when);
        } catch (final Exception ignored) {
            return iso;
        }
    }

    private static String event(final String key, final DesignData data) {
        if ("count".equals(key)) {
            return String.valueOf(data.events.size());
        }
        final int dot = key.indexOf('.');
        if (dot <= 0) {
            return "";
        }
        final int index;
        try {
            index = Integer.parseInt(key.substring(0, dot));
        } catch (final NumberFormatException e) {
            return "";
        }
        if (index < 1 || index > data.events.size()) {
            return "";
        }
        final CalendarEvent e = data.events.get(index - 1);
        switch (key.substring(dot + 1)) {
            case "title": return e.getTitle();
            case "time": return e.isAllDay() ? "" : format("HH:mm", new Date(e.getBegin()));
            case "date": return format("dd.MM.", OeplDays.dayOf(e));
            case "weekday": return format("EE", OeplDays.dayOf(e));
            case "location": return e.getLocation() == null ? "" : e.getLocation();
            case "when": return e.isAllDay()
                    ? (OeplDays.coversToday(e) ? "-" : format("EE", OeplDays.dayOf(e)))
                    : (OeplDays.beginsToday(e) ? format("HH:mm", new Date(e.getBegin()))
                            : format("EE HH:mm", new Date(e.getBegin())));
            default: return "";
        }
    }

    private static String note(final String key, final DesignData data) {
        if ("count".equals(key)) {
            return String.valueOf(data.notifications.size());
        }
        final int dot = key.indexOf('.');
        if (dot <= 0) {
            return "";
        }
        final int index;
        try {
            index = Integer.parseInt(key.substring(0, dot));
        } catch (final NumberFormatException e) {
            return "";
        }
        if (index < 1 || index > data.notifications.size()) {
            return "";
        }
        final PhoneStateStore.Note n = data.notifications.get(index - 1);
        switch (key.substring(dot + 1)) {
            case "app": return n.source == null ? "" : n.source;
            case "title": return n.title == null ? "" : n.title;
            case "body": return n.body == null ? "" : n.body;
            case "time": return format("HH:mm", new Date(n.when));
            default: return "";
        }
    }

    private static String reading(final String key, final DesignData data) {
        if ("count".equals(key)) {
            return String.valueOf(data.readings.size());
        }
        final int dot = key.indexOf('.');
        if (dot <= 0) {
            return "";
        }
        final int index;
        try {
            index = Integer.parseInt(key.substring(0, dot));
        } catch (final NumberFormatException e) {
            return "";
        }
        if (index < 1 || index > data.readings.size()) {
            return "";
        }
        final OeplReading r = data.readings.get(index - 1);
        switch (key.substring(dot + 1)) {
            case "label": return r.label;
            case "value": return r.value;
            case "section": return r.section == null ? "" : r.section;
            default: return "";
        }
    }

    // ------------------------------------------------------------------ the catalogue

    /** Every name this version knows, with what it means and what it says right now. */
    public static List<Variable> catalogue(final DesignData data) {
        final List<Variable> all = new ArrayList<>();
        add(all, data, "now.time", "the clock, HH:mm");
        add(all, data, "now.date", "day and month in words");
        add(all, data, "now.dateShort", "day and month in figures");
        add(all, data, "now.weekday", "the weekday, written out");
        add(all, data, "now.weekdayShort", "the weekday, abbreviated");
        add(all, data, "now.day", "day of the month");
        add(all, data, "now.month", "month as a number");
        add(all, data, "now.monthName", "month in words");
        add(all, data, "now.year", "the year");
        add(all, data, "now.week", "calendar week");
        add(all, data, "now.hour", "the hour, two figures");
        add(all, data, "now.minute", "the minute, two figures");
        add(all, data, "now.monthShort", "month abbreviated");
        add(all, data, "now.dateIso", "the date as 2026-12-31");
        add(all, data, "now.dayOfYear", "which day of the year this is");
        add(all, data, "now.daysLeftInYear", "how many are left of it");
        add(all, data, "now.greeting", "good morning, good day, good evening");

        add(all, data, "weather.place", "the town the forecast is for");
        add(all, data, "weather.temp", "temperature now, one decimal");
        add(all, data, "weather.tempRound", "temperature now, whole degrees");
        add(all, data, "weather.min", "today's low");
        add(all, data, "weather.max", "today's high");
        add(all, data, "weather.condition", "what the sky is doing, in words");
        add(all, data, "weather.wind", "wind in metres per second");
        add(all, data, "weather.windBft", "wind in Beaufort");
        add(all, data, "weather.humidity", "relative humidity");
        add(all, data, "weather.rain", "rain expected today");
        add(all, data, "weather.sunrise", "when the sun comes up");
        add(all, data, "weather.sunset", "when it goes down");
        add(all, data, "weather.d1.name", "weekday of the first forecast day (d1 to d5)");
        add(all, data, "weather.d1.min", "that day's low");
        add(all, data, "weather.d1.max", "that day's high");
        add(all, data, "weather.d1.rain", "that day's rain");
        add(all, data, "weather.d1.condition", "that day's sky, in words");
        add(all, data, "weather.h1.time", "the next full hour (h1 to h24)");
        add(all, data, "weather.h1.temp", "what it will be then");
        add(all, data, "weather.h1.rain", "rain in that hour");
        add(all, data, "weather.h1.condition", "that hour's sky, in words");
        add(all, data, "weather.windDir", "where the wind comes from, N to NW");
        add(all, data, "weather.dayLength", "how long the sun is up today");
        add(all, data, "weather.moon", "the moon in words");
        add(all, data, "weather.updated", "when the forecast was fetched");
        add(all, data, "weather.hours", "how many hours ahead are known");

        add(all, data, "display.name", "what this display is called");
        add(all, data, "display.address", "its Bluetooth address");
        add(all, data, "display.battery", "its cell, in percent");
        add(all, data, "display.voltage", "its cell, in volts");
        add(all, data, "display.temperature", "what its panel last measured");
        add(all, data, "display.width", "panel width in pixels");
        add(all, data, "display.height", "panel height in pixels");
        add(all, data, "display.colors", "how many colours the panel has");
        add(all, data, "display.updated", "when it last took a picture");
        add(all, data, "display.heard", "when it was last heard of its own accord");
        add(all, data, "display.updatedAgo", "how long ago that was, in words");
        add(all, data, "display.heardAgo", "how long ago it was heard, in words");
        add(all, data, "display.next", "when the next attempt is due");
        add(all, data, "display.model", "what kind of tag it is");
        add(all, data, "display.firmware", "which firmware it runs");
        add(all, data, "display.rssi", "how strong it came through");
        add(all, data, "display.sent", "how many pictures it has taken");
        add(all, data, "display.panel", "the panel as 296x128");

        add(all, data, "phone.battery", "the phone's own cell");
        add(all, data, "phone.model", "what the phone is");
        add(all, data, "phone.track", "what is playing on it");
        add(all, data, "phone.artist", "who it is by");
        add(all, data, "phone.playing", "1 while something plays, empty otherwise");

        add(all, data, "app.name", "the name of this app");
        add(all, data, "app.version", "the version it is running");
        add(all, data, "text", "the text typed into this display's settings");

        add(all, data, "event.count", "how many appointments are known");
        add(all, data, "event.1.when", "time, or weekday for a later day (1 to 8)");
        add(all, data, "event.1.title", "what it is called");
        add(all, data, "event.1.time", "its time, empty for an all-day entry");
        add(all, data, "event.1.date", "its date");
        add(all, data, "event.1.weekday", "its weekday");
        add(all, data, "event.1.location", "where it is");

        add(all, data, "note.count", "how many notifications are kept");
        add(all, data, "note.1.app", "which app sent it (1 to 6)");
        add(all, data, "note.1.title", "its title");
        add(all, data, "note.1.body", "its text");
        add(all, data, "note.1.time", "when it arrived");

        add(all, data, "news.source", "what the feed calls itself");
        add(all, data, "news.count", "how many headlines are in hand");
        add(all, data, "news.updated", "when they were fetched");
        add(all, data, "news.1.title", "the newest headline (1 to 16)");
        add(all, data, "news.1.body", "the sentence under it");

        add(all, data, "market.count", "how many prices are watched");
        add(all, data, "market.updated", "when they were fetched");
        add(all, data, "market.1.name", "what the first of them is called (1 to 10)");
        add(all, data, "market.1.symbol", "the symbol it is asked for under");
        add(all, data, "market.1.price", "what it stands at");
        add(all, data, "market.1.cur", "the currency sign that belongs to it");
        add(all, data, "market.1.money", "the price with that sign");
        add(all, data, "market.1.change", "how much it moved today, in percent");
        add(all, data, "market.1.changeAbs", "the same move in money");
        add(all, data, "market.1.sign", "+ while it is up, - while it is down");
        add(all, data, "market.BTC-EUR.price", "any of them by symbol instead of by place");

        add(all, data, "poll.parliament", "which parliament the poll is about");
        add(all, data, "poll.institute", "who asked");
        add(all, data, "poll.date", "when it was published");
        add(all, data, "poll.persons", "how many people were asked");
        add(all, data, "poll.source", "who published the figures");
        add(all, data, "poll.count", "how many parties are in it");
        add(all, data, "poll.lead", "the strongest party");
        add(all, data, "poll.margin", "how far ahead of the second it is");
        add(all, data, "poll.1.party", "the strongest party's name (1 to 10)");
        add(all, data, "poll.1.value", "its share, with the percent sign");
        add(all, data, "poll.1.number", "its share as a bare figure, for a bar");
        add(all, data, "poll.SPD.value", "any party by its own abbreviation");

        add(all, data, "pollen.place", "where the pollen count is for");
        add(all, data, "pollen.count", "how many allergies are ticked under Content");
        add(all, data, "pollen.worst", "which of them is worst right now");
        add(all, data, "pollen.level", "how bad that is, in words");
        add(all, data, "pollen.band", "and as 0 to 4, for a bar");
        add(all, data, "pollen.updated", "when the count was fetched");
        add(all, data, "pollen.1.name", "the first ticked allergy (1 to 6)");
        add(all, data, "pollen.1.level", "its load in words");
        add(all, data, "pollen.1.band", "its load as 0 to 4, for a bar");
        add(all, data, "pollen.1.value", "its count in grains per cubic metre");
        add(all, data, "pollen.birch.level", "any of the six by name");
        add(all, data, "pollen.d1.name", "the weekday of the first calendar column (1 to 4)");

        add(all, data, "air.aqi", "the European air quality index");
        add(all, data, "air.pm10", "coarse dust");
        add(all, data, "air.pm25", "fine dust");
        add(all, data, "air.uv", "the UV index");

        add(all, data, "reading.count", "how many dashboard values there are");
        add(all, data, "reading.1.label", "what the value is called (1 to 12)");
        add(all, data, "reading.1.value", "the value itself");
        add(all, data, "reading.1.section", "which group it belongs to");
        return all;
    }

    private static void add(final List<Variable> out, final DesignData data, final String name,
                            final String about) {
        out.add(new Variable(name, about, shown(name, value(name, data))));
    }

    /**
     * What a variable's live value looks like in the catalogue.
     * <p>
     * The catalogue is what goes out in the handoff, and the handoff is written to be pasted
     * somewhere else. A design may well want the tag's address printed on the panel - a wall
     * of twenty of them is hard to tell apart otherwise - but the address itself has no part
     * to play in laying a card out, so the example stands in for it. The variable still gives
     * the real one when the card is drawn.
     */
    private static String shown(final String name, final String value) {
        return "display.address".equals(name) && !value.isEmpty()
                ? "00:00:00:00:00:00" : value;
    }

    // ------------------------------------------------------------------ small helpers

    private static String format(final String pattern, final Date when) {
        return new SimpleDateFormat(pattern, Locale.getDefault()).format(when);
    }

    private static String two(final int value) {
        return value < 10 ? "0" + value : String.valueOf(value);
    }

    /** A span of seconds as hours and minutes, for the length of a day. */
    private static String span(final long seconds) {
        final long minutes = Math.max(0, seconds) / 60L;
        return minutes / 60L + ":" + two((int) (minutes % 60L)) + " h";
    }

    /** How long ago something was, in the words the lists use. */
    private static String ago(final long millis) {
        final long minutes = Math.max(0, millis) / 60000L;
        if (minutes < 1) {
            return "gerade eben";
        }
        if (minutes < 60) {
            return "vor " + minutes + " min";
        }
        final long hours = minutes / 60L;
        return hours < 48 ? "vor " + hours + " h" : "vor " + hours / 24L + " d";
    }

    /** Where the wind comes from, in the eight points a panel has room for. */
    private static String compass(final int degrees) {
        if (degrees < 0) {
            return "";
        }
        final String[] points = {"N", "NO", "O", "SO", "S", "SW", "W", "NW"};
        return points[(int) Math.round(((degrees % 360) / 45.0)) % 8];
    }

    /** The moon in words, from its phase in degrees. */
    private static String moonWords(final int degrees) {
        final int at = ((degrees % 360) + 360) % 360;
        if (at < 23 || at >= 338) {
            return "Neumond";
        }
        if (at < 68) {
            return "zunehmende Sichel";
        }
        if (at < 113) {
            return "erstes Viertel";
        }
        if (at < 158) {
            return "zunehmend";
        }
        if (at < 203) {
            return "Vollmond";
        }
        if (at < 248) {
            return "abnehmend";
        }
        if (at < 293) {
            return "letztes Viertel";
        }
        return "abnehmende Sichel";
    }

    /** Good morning, good day, good evening - as the clock has it. */
    private static String greeting(final int hour, final DesignData data) {
        final int which = hour < 5 ? 0 : hour < 11 ? 1 : hour < 18 ? 2 : 3;
        final int[] words = {de.atc1441.oepllink.R.string.var_greeting_night,
                de.atc1441.oepllink.R.string.var_greeting_morning,
                de.atc1441.oepllink.R.string.var_greeting_day,
                de.atc1441.oepllink.R.string.var_greeting_evening};
        return data.context.getString(words[which]);
    }

    private static String degrees(final float celsius) {
        return Math.round(celsius) + "°";
    }

    private static String one(final float value) {
        return String.format(Locale.getDefault(), "%.1f", value);
    }

    /** Metres per second as the Beaufort number a weather card shows. */
    public static int beaufort(final float metresPerSecond) {
        final float[] limits = {0.3f, 1.6f, 3.4f, 5.5f, 8f, 10.8f, 13.9f, 17.2f, 20.8f, 24.5f,
                28.5f, 32.7f};
        for (int i = 0; i < limits.length; i++) {
            if (metresPerSecond < limits[i]) {
                return i;
            }
        }
        return 12;
    }
}
