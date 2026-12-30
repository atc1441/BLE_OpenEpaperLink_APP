package de.atc1441.oepllink.oepl;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

import de.atc1441.oepllink.core.MusicInfo;
import de.atc1441.oepllink.core.WeatherSpec;
import de.atc1441.oepllink.oepl.content.CalendarContent;
import de.atc1441.oepllink.oepl.content.CardContent;
import de.atc1441.oepllink.oepl.content.ClockContent;
import de.atc1441.oepllink.oepl.content.DateContent;
import de.atc1441.oepllink.oepl.content.ForecastContent;
import de.atc1441.oepllink.oepl.content.HourlyWeatherContent;
import de.atc1441.oepllink.oepl.content.ImageContent;
import de.atc1441.oepllink.oepl.content.MusicContent;
import de.atc1441.oepllink.oepl.content.NotificationsContent;
import de.atc1441.oepllink.oepl.content.QuadContent;
import de.atc1441.oepllink.oepl.content.SplitContent;
import de.atc1441.oepllink.oepl.content.StatusContent;
import de.atc1441.oepllink.oepl.content.TextContent;
import de.atc1441.oepllink.oepl.content.WeatherContent;
import de.atc1441.oepllink.oepl.card.OeplBigTemperatureCard;
import de.atc1441.oepllink.oepl.card.OeplBoardCard;
import de.atc1441.oepllink.oepl.card.OeplCalendarListCard;
import de.atc1441.oepllink.oepl.card.OeplCalendarWeekCard;
import de.atc1441.oepllink.oepl.card.OeplCardFactory;
import de.atc1441.oepllink.oepl.card.OeplClockCard;
import de.atc1441.oepllink.oepl.card.OeplCounterCard;
import de.atc1441.oepllink.oepl.card.OeplDateCard;
import de.atc1441.oepllink.oepl.card.OeplFonts;
import de.atc1441.oepllink.oepl.card.OeplForecastCard;
import de.atc1441.oepllink.oepl.card.OeplGlyphs;
import de.atc1441.oepllink.oepl.card.OeplGraphCard;
import de.atc1441.oepllink.oepl.card.OeplGridCard;
import de.atc1441.oepllink.oepl.card.OeplHeroCard;
import de.atc1441.oepllink.oepl.card.OeplIcons;
import de.atc1441.oepllink.oepl.card.OeplListCard;
import de.atc1441.oepllink.oepl.card.OeplMonthCard;
import de.atc1441.oepllink.oepl.card.OeplReading;
import de.atc1441.oepllink.oepl.card.OeplReadings;
import de.atc1441.oepllink.oepl.card.OeplInfoCard;
import de.atc1441.oepllink.oepl.card.OeplPosterCard;
import de.atc1441.oepllink.oepl.card.OeplQrCard;
import de.atc1441.oepllink.oepl.card.OeplRainCard;
import de.atc1441.oepllink.oepl.card.OeplRangeCard;
import de.atc1441.oepllink.oepl.card.OeplRssCard;
import de.atc1441.oepllink.oepl.card.OeplRssClient;
import de.atc1441.oepllink.oepl.card.OeplSunCard;
import de.atc1441.oepllink.oepl.card.OeplTilesCard;
import de.atc1441.oepllink.oepl.card.OeplWallCard;
import de.atc1441.oepllink.oepl.card.OeplWeather;
import de.atc1441.oepllink.oepl.card.OeplWeatherCard;
import de.atc1441.oepllink.core.CalendarEvent;

/**
 * Demo content for the drawing tests: one card of every kind the settings offer, filled with
 * data chosen to put pressure on the layouts rather than to flatter them - a sub zero
 * temperature, a wind that deserves the accent colour, appointment titles that are too long for
 * any panel, a feed headline that has to wrap, a six figure counter.
 * <p>
 * Nothing here talks to the network, the calendar provider or the weather store, so a layout can
 * be looked at without a device anywhere near.
 */
public final class OeplDemo {

    /** Every content id the settings list offers, in the order it is offered. */
    public static final String[] IDS = {
            // the OpenEPaperLink style cards
            "oepl_4", "oepl_8", "oepl_16", "oepl_1", "oepl_29", "oepl_11", "oepl_11w",
            "oepl_9", "oepl_10", "oepl_2", "oepl_3", "oepl_21",
            // our own designs, which own the whole panel as well
            "panel_big", "panel_bars", "panel_sun", "panel_tiles", "panel_board",
            "panel_poster", "panel_grid", "panel_hero", "panel_list", "panel_graph",
            "panel_quad", "panel_month", "panel_wall", "panel_test",
            // the cards the renderer puts a frame around
            "weather", "date", "calendar", "text", "status", "weather_calendar", "weather_date",
            "date_calendar", "clock", "notifications", "music", "hourly", "forecast",
            "clock_weather", "weather_notifications", "calendar_notifications", "dashboard",
            // the two picture cards
            "image", "image_url",
    };

    /** Variants that only differ in their data, to catch what the plain cards do not show. */
    public static final String[] VARIANTS = {
            "oepl_4:night", "oepl_8:ms", "oepl_1:plain", "oepl_9:summary", "oepl_3:big",
            "oepl_11:long", "text:long", "status:many", "notifications:long",
            "image:none", "image:ordered", "image:stretch",
            "panel_sun:night", "panel_poster:one", "panel_bars:week",
            "panel_grid:weather", "panel_hero:noagenda", "panel_list:many",
            "panel_graph:dry", "panel_quad:two", "panel_quad:three",
    };

    /**
     * Every design again, with everything in it as long and as awkward as it plausibly gets.
     * A layout that holds "Hamburg" says nothing about what it does with a place whose name
     * fills the panel, and the long names are where the overlaps are.
     */
    public static final String[] STRESS;

    static {
        STRESS = new String[IDS.length];
        for (int i = 0; i < IDS.length; i++) {
            STRESS[i] = IDS[i] + ":long";
        }
    }

    /** A real place, and one of the longest names Germany has to offer. */
    public static final String LONG_PLACE = "Schmalkalden-Meiningen Nord";
    /** The label a tile gets when somebody names an entity after where it hangs. */
    public static final String LONG_LABEL = "Waschmaschine im Keller hinten links";

    /**
     * Set while a ":long" variant is being built, which is what makes the shared demo data -
     * the weather, the appointments, the batteries - come out in its awkward form. It is
     * assigned on every call to {@link #card}, so it can never leak from one card to the next.
     */
    private static boolean stress;

    private OeplDemo() {
    }

    /**
     * Whether the shared data comes out in its awkward form from here on - the long place name,
     * the appointment titles no panel holds, the entity named after where it hangs. {@link #card}
     * sets it from the ":long" suffix of an id; {@link OeplSettings} sets it around building a
     * card of its own, since there the data is one axis of the sweep rather than part of an id.
     */
    public static void stress(final boolean on) {
        stress = on;
    }

    /**
     * Robolectric runs without the app's resources, so the two bundled faces are loaded straight
     * off disk. Without them every pictogram would silently be skipped and the previews would not
     * show what reaches the display.
     */
    public static void loadFonts() {
        final Typeface text = Typeface.createFromFile(fontFile("oepl_signika.ttf"));
        final Typeface icons = Typeface.createFromFile(fontFile("oepl_weathericons.ttf"));
        OeplFonts.override(text, icons);
    }

    /** The tests may run from the project root or from the app module, so look in both. */
    private static File fontFile(final String name) {
        final File inModule = new File("src/main/res/font/" + name);
        return inModule.isFile() ? inModule : new File("app/src/main/res/font/" + name);
    }

    // ------------------------------------------------------------------ the cards

    public static CardContent card(final String id) {
        final String kind = id.contains(":") ? id.substring(0, id.indexOf(':')) : id;
        final String variant = id.contains(":") ? id.substring(id.indexOf(':') + 1) : "";
        stress = "long".equals(variant);
        switch (kind) {
            case OeplCardFactory.WEATHER:
                if ("night".equals(variant)) {
                    final OeplWeather night = weather();
                    night.current.day = false;
                    night.current.wmoCode = 1;
                    night.current.temperature = -3.5f;
                    night.current.windSpeed = 14.2f;
                    return new OeplWeatherCard(night, true);
                }
                return new OeplWeatherCard(weather(), true);
            case OeplCardFactory.FORECAST:
                return new OeplForecastCard(weather(), "ms".equals(variant) ? 7 : 5,
                        !"ms".equals(variant));
            case OeplCardFactory.RAIN:
                return new OeplRainCard(weather(), 24);
            case OeplCardFactory.DATE:
                return "plain".equals(variant)
                        ? new OeplDateCard(null, false) : new OeplDateCard(weather(), true);
            case OeplCardFactory.CLOCK:
                return new OeplClockCard();
            case OeplCardFactory.CALENDAR:
                return new OeplCalendarListCard(events(), stress ? 10 : 4,
                        stress ? "Familienkalender, Schule und Vereinstermine" : "Kalender");
            case OeplCardFactory.CALENDAR_WEEK:
                return new OeplCalendarWeekCard(events(), 3);
            case OeplCardFactory.RSS:
                return new OeplRssCard(feed(),
                        stress ? "Nachrichten aus der Region und dem Umland" : "Nachrichten",
                        "summary".equals(variant));
            case OeplCardFactory.QR:
                return new OeplQrCard("https://github.com/atc1441",
                        stress ? "Quelltext und Anleitung zum Display" : "ATC_BLE_OEPL");
            case OeplCardFactory.COUNT_DAYS:
                return new OeplCounterCard(42, 30, "bis Weihnachten");
            case OeplCardFactory.COUNT_HOURS:
                return "big".equals(variant)
                        ? new OeplCounterCard(123456, 10, "Stunden ohne Zwischenfall")
                        : new OeplCounterCard(7, 1000000, null);
            case OeplCardFactory.BIG:
                return new OeplBigTemperatureCard(weather(), true);
            case OeplCardFactory.RANGE:
                return new OeplRangeCard(weather(), "week".equals(variant) ? 7 : 5);
            case OeplCardFactory.SUN:
                if ("night".equals(variant)) {
                    // the sun long down, so the moon takes its place on the arc
                    final OeplWeather night = weather();
                    final long now = System.currentTimeMillis() / 1000L;
                    night.sunrise = now - 10 * 3600L;
                    night.sunset = now - 2 * 3600L;
                    return new OeplSunCard(night);
                }
                return new OeplSunCard(weather());
            case OeplCardFactory.TILES:
                return new OeplTilesCard(weather(), true);
            case OeplCardFactory.MONTH:
                return new OeplMonthCard(events(), stress ? "Familienkalender" : "Kalender");
            case OeplCardFactory.WALL:
                return new OeplWallCard(weather(), events(), sheetReadings(), 7, 5, true);
            case OeplCardFactory.BOARD:
                return new OeplBoardCard(events(), 6,
                        stress ? "Termine der ganzen Familie" : "Termine");
            case OeplCardFactory.TEST:
                return new de.atc1441.oepllink.oepl.card.OeplTestCard();
            case OeplCardFactory.POSTER:
                if ("one".equals(variant)) {
                    return new OeplPosterCard(Arrays.asList("Zimmer 4"));
                }
                if (stress) {
                    return new OeplPosterCard(Arrays.asList(
                            "Werkstatt und Ersatzteillager im Hinterhof",
                            "!Bitte an der Seitentuer klingeln und warten",
                            "Montag bis Freitag von 8 bis 17 Uhr"));
                }
                return new OeplPosterCard(Arrays.asList("Werkstatt",
                        "!Bitte klingeln", "Mo - Fr 8 bis 17 Uhr"));
            case OeplCardFactory.GRID:
                return new OeplGridCard("weather".equals(variant)
                        ? readings(false, false) : readings(true, true),
                        stress ? "Kueche, Esszimmer und Flur oben" : "Kueche");
            case OeplCardFactory.HERO:
                return new OeplHeroCard(readings(true, true),
                        "noagenda".equals(variant) ? java.util.Collections.emptyList()
                                : events());
            case OeplCardFactory.LIST:
                return new OeplListCard(readings(true, true));
            case OeplCardFactory.GRAPH:
                if ("dry".equals(variant)) {
                    // a forecast without a drop in it, so the curve has the panel to itself
                    final OeplWeather dry = weather();
                    for (final OeplWeather.Hour hour : dry.hours) {
                        hour.precipitation = 0f;
                    }
                    return new OeplGraphCard(dry, 24);
                }
                return new OeplGraphCard(weather(), 18);
            case OeplCardFactory.QUAD: {
                final List<CardContent> parts = new ArrayList<>();
                parts.add(new WeatherContent(spec(), 3));
                parts.add(new CalendarContent(events(), 4));
                if (!"two".equals(variant)) {
                    parts.add(new OeplRssCard(feed(), "Nachrichten", false));
                }
                if (!"two".equals(variant) && !"three".equals(variant)) {
                    // without the agenda, because the quarter above is the calendar - which is
                    // what the factory does with a quartered panel configured this way
                    parts.add(new OeplListCard(OeplReadings.without(readings(false, true),
                            OeplReadings.GROUP_EVENTS)));
                }
                return new QuadContent(parts);
            }
            case OeplCardFactory.INFO:
                if (stress) {
                    return new OeplInfoCard("Kueche, Esszimmer und Flur oben", Arrays.asList(
                            new OeplInfoCard.Row("Typ", "Hanshow Stellar Pro M3 2.9 BWRY"),
                            new OeplInfoCard.Row("Panel", "384 x 184, 4 Farben, gedreht"),
                            new OeplInfoCard.Row("Firmware", "124 (OpenEPaperLink)"),
                            new OeplInfoCard.Row("Akku", "3,07 V (95%), gemessen 12:40"),
                            new OeplInfoCard.Row("Temperatur", "23 °C am Panel"),
                            new OeplInfoCard.Row("MAC", "AC:DE:48:00:E4:11"),
                            new OeplInfoCard.Row("Telefon", "64%, laedt nicht"),
                            new OeplInfoCard.Row("Stand", "15.10.2026 22:15:43")));
                }
                return new OeplInfoCard("Kueche", Arrays.asList(
                        new OeplInfoCard.Row("Typ", "HS BWRY 3,5"),
                        new OeplInfoCard.Row("Panel", "384 x 184, 4 Farben"),
                        new OeplInfoCard.Row("Firmware", "124"),
                        new OeplInfoCard.Row("Akku", "3,07 V (95%)"),
                        new OeplInfoCard.Row("Temperatur", "23 °C"),
                        new OeplInfoCard.Row("MAC", "AC:DE:48:00:E4:11"),
                        new OeplInfoCard.Row("Telefon", "64%"),
                        new OeplInfoCard.Row("Stand", "15.10. 22:15")));

            case CardContentFactory.DATE:
                return new DateContent();
            case CardContentFactory.CALENDAR:
                return new CalendarContent(events(), 4);
            case CardContentFactory.TEXT:
                return "long".equals(variant)
                        ? new TextContent("Einkaufsliste fuer das Wochenende", Arrays.asList(
                        "Milch, Brot, Kaffee, Butter und Marmelade",
                        "!Paket bei der Nachbarin abholen",
                        "Wasser", "Hundefutter", "Blumenerde"))
                        : new TextContent("Einkaufen",
                        Arrays.asList("Milch, Brot, Kaffee", "!Paket abholen", "Wasser"));
            case CardContentFactory.STATUS:
                return "many".equals(variant)
                        ? new StatusContent("BLE OpenEPaperLink", Arrays.asList(
                        new StatusContent.Entry("Telefon", 64),
                        new StatusContent.Entry("Pixel Watch 2", 72),
                        new StatusContent.Entry("Mi Band 7", 15),
                        new StatusContent.Entry("Buds Pro", 91),
                        new StatusContent.Entry("Tastatur im Buero", 8),
                        new StatusContent.Entry("Fahrradcomputer", 55)))
                        : new StatusContent("BLE OpenEPaperLink", Arrays.asList(
                        new StatusContent.Entry(stress
                                ? "Pixel Watch 2 von der Kollegin aus dem Buero"
                                : "Pixel Watch", 72),
                        new StatusContent.Entry("Mi Band 7", 15),
                        new StatusContent.Entry("Buds", 91)));
            case CardContentFactory.CLOCK:
                return new ClockContent();
            case CardContentFactory.NOTIFICATIONS:
                return new NotificationsContent(notes("long".equals(variant)), 4,
                        "4 notifications");
            case CardContentFactory.MUSIC:
                return new MusicContent(music(), true, "Now playing");
            case CardContentFactory.HOURLY:
                return new HourlyWeatherContent(spec(), 12, "Curve");
            case CardContentFactory.FORECAST:
                return new ForecastContent(spec(), 5, "Forecast");
            case CardContentFactory.WEATHER_CALENDAR:
                return new SplitContent(new WeatherContent(spec(), 3),
                        new CalendarContent(events(), 4), 0.55f);
            case CardContentFactory.WEATHER_DATE:
                return new SplitContent(new WeatherContent(spec(), 3), new DateContent(), 0.6f);
            case CardContentFactory.DATE_CALENDAR:
                return new SplitContent(new DateContent(),
                        new CalendarContent(events(), 4), 0.4f);
            case CardContentFactory.CLOCK_WEATHER:
                return new SplitContent(new ClockContent(),
                        new WeatherContent(spec(), 3), 0.45f);
            case CardContentFactory.WEATHER_NOTIFICATIONS:
                return new SplitContent(new WeatherContent(spec(), 3),
                        new NotificationsContent(notes(false), 4, "4 notifications"), 0.5f);
            case CardContentFactory.CALENDAR_NOTIFICATIONS:
                return new SplitContent(new CalendarContent(events(), 4),
                        new NotificationsContent(notes(false), 4, "4 notifications"), 0.5f);
            case CardContentFactory.DASHBOARD:
                return new SplitContent(new WeatherContent(spec(), 3),
                        new SplitContent(new CalendarContent(events(), 4),
                                new NotificationsContent(notes(false), 3, "3 notifications"),
                                0.5f), 0.45f);
            case CardContentFactory.IMAGE:
            case CardContentFactory.IMAGE_URL:
                return new ImageContent(picture(),
                        "none".equals(variant) ? ImageContent.Dither.NONE
                                : ("ordered".equals(variant) ? ImageContent.Dither.ORDERED
                                : ImageContent.Dither.DIFFUSION),
                        "stretch".equals(variant) ? ImageContent.Fit.STRETCH
                                : (CardContentFactory.IMAGE_URL.equals(kind)
                                ? ImageContent.Fit.COVER : ImageContent.Fit.CONTAIN),
                        palette());
            case CardContentFactory.WEATHER:
            default:
                return new WeatherContent(spec(), 3);
        }
    }

    /**
     * What the dashboard cards draw: the same four groups the collector builds on a phone, with
     * values chosen to put pressure on the layouts - a house entity whose name is too long for
     * a tile, a door that is open and therefore accented, a battery at fifteen percent.
     *
     * @param house  whether the Home Assistant group is in, as it is when an instance is set up
     * @param others whether the agenda and the batteries are in as well
     */
    public static List<OeplReading> readings(final boolean house, final boolean others) {
        final List<OeplReading> readings = new ArrayList<>();
        final String outside = stress ? "Draussen vor dem Fenster" : "Draussen";
        readings.add(new OeplReading(outside, stress ? LONG_PLACE : "Hamburg", "")
                .withTemperature(stress ? -12.7f : 13.4f, true)
                .withFontGlyph(OeplIcons.weather(61, false)));
        readings.add(new OeplReading(outside, "Heute", "")
                .withRange(9f, 15f)
                .withFontGlyph(String.valueOf(OeplIcons.THERMOMETER)));
        readings.add(new OeplReading(outside, stress ? "Niederschlag heute" : "Regen",
                stress ? "123.4 mm" : "2.3 mm")
                .withFontGlyph(String.valueOf(OeplIcons.RAINDROP))
                .accented(true));
        readings.add(new OeplReading(outside, "Wind", "4")
                .withFontGlyph(OeplIcons.windDirection(225)));
        readings.add(new OeplReading(outside, "Feuchte", "78 %")
                .withFontGlyph(String.valueOf(OeplIcons.UMBRELLA))
                .withPercent(78));
        if (house) {
            final String inside = "Haus";
            readings.add(new OeplReading(inside,
                    stress ? "Wohnzimmer hinten am Fenster" : "Wohnzimmer",
                    stress ? "-12.8 °C" : "21.8 °C")
                    .withFontGlyph(String.valueOf(OeplIcons.THERMOMETER)));
            readings.add(new OeplReading(inside,
                    stress ? "Haustuer und Kellerabgang" : "Haustuer",
                    stress ? "weit offen seit 12:40" : "offen")
                    .withShape(OeplGlyphs.Glyph.DOOR)
                    .accented(true));
            readings.add(new OeplReading(inside,
                    stress ? LONG_LABEL : "Waschmaschine im Keller",
                    stress ? "laeuft im Schleudergang" : "laeuft")
                    .withShape(OeplGlyphs.Glyph.PLUG));
            readings.add(new OeplReading(inside,
                    stress ? "Photovoltaik heute gesamt" : "PV heute",
                    stress ? "1234.5 kWh" : "8.4 kWh")
                    .withShape(OeplGlyphs.Glyph.BOLT));
        }
        if (others) {
            readings.add(new OeplReading("Termine", "Termine", "2")
                    .withShape(OeplGlyphs.Glyph.CALENDAR)
                    .accented(true));
            // And the next ones by name, which is how the collector hands the agenda over on
            // any panel with room for it: the appointments are the one thing in this list
            // that is a list rather than a value. The demo had only the count, which is why
            // the sheets that show the agenda twice looked right in every preview.
            readings.add(new OeplReading("Termine", "09:50",
                    stress ? "Jahreshauptversammlung des Kleingartenvereins" : "Standup")
                    .withShape(OeplGlyphs.Glyph.CLOCK));
            readings.add(new OeplReading("Termine", "13:00",
                    stress ? "Zahnarzt Dr. Mueller-Luedenscheidt, Praxis am Hauptbahnhof"
                            : "Zahnarzt")
                    .withShape(OeplGlyphs.Glyph.CLOCK));
            readings.add(new OeplReading("Geraete", "Telefon", "64 %")
                    .withShape(OeplGlyphs.Glyph.PHONE)
                    .withPercent(64));
            readings.add(new OeplReading("Geraete", "Display", "95 %")
                    .withShape(OeplGlyphs.Glyph.BATTERY)
                    .withPercent(95));
            readings.add(new OeplReading("Geraete",
                    stress ? "Mi Band 7 von der Kollegin" : "Mi Band 7",
                    stress ? "100 %" : "15 %")
                    .withShape(OeplGlyphs.Glyph.WATCH)
                    .withPercent(stress ? 100 : 15)
                    .accented(true));
        }
        // the same marks the collector puts on, so that a card dropping a group in a preview
        // is a card dropping it on a phone
        for (final OeplReading reading : readings) {
            reading.inGroup(group(reading.section));
        }
        return readings;
    }

    /** Which group a demo section belongs to; the collector knows this without being told. */
    private static String group(final String section) {
        if (section == null) {
            return null;
        }
        if (section.startsWith("Draussen")) {
            return OeplReadings.GROUP_WEATHER;
        }
        if (section.equals("Haus")) {
            return OeplReadings.GROUP_HOUSE;
        }
        if (section.equals("Termine")) {
            return OeplReadings.GROUP_EVENTS;
        }
        return OeplReadings.GROUP_DEVICES;
    }

    /** The colours a three colour tag has, which is what a picture is reduced to. */
    /**
     * The readings as the wall sheet is handed them: without the two groups it draws itself.
     * The sheet writes the weather large across one region and has the week and the next
     * appointments in regions of their own, so a column repeating either is it saying one
     * thing twice.
     */
    public static List<OeplReading> sheetReadings() {
        return OeplReadings.without(readings(true, true),
                OeplReadings.GROUP_WEATHER, OeplReadings.GROUP_EVENTS);
    }

    public static int[] palette() {
        return OEPLImageCodec.palette(3, false);
    }

    /**
     * A stand in for a photograph: a diagonal gradient with a disc and a bar across it. Flat
     * colours would say nothing about dithering, which is the whole point of the picture cards.
     */
    public static Bitmap picture() {
        return picture(240, 160);
    }

    /**
     * The same stand in at any shape. What a picture card does with one depends on how the
     * picture's shape compares with the panel's - a portrait on a letterbox panel is the case
     * that shows whether fitting, filling and stretching really differ.
     */
    public static Bitmap picture(final int w, final int h) {
        final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        for (int y = 0; y < h; y++) {
            final Paint line = new Paint();
            line.setColor(0xff000000 | (0x010101 * (y * 255 / h)));
            canvas.drawRect(0, y, w, y + 1, line);
        }
        final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
        disc.setColor(0xffc02020);
        canvas.drawCircle(w * 0.35f, h * 0.45f, Math.min(w, h) * 0.3f, disc);
        final Paint bar = new Paint();
        bar.setColor(0xffffffff);
        canvas.drawRect(w * 0.6f, h * 0.15f, w * 0.92f, h * 0.85f, bar);
        return bitmap;
    }

    // ------------------------------------------------------------------ the data behind them

    public static OeplWeather weather() {
        final OeplWeather w = new OeplWeather();
        w.location = stress ? LONG_PLACE : "Hamburg";
        w.current.temperature = 13.4f;
        w.current.windSpeed = 7.2f;      // Beaufort 4
        w.current.windDirection = 225;
        w.current.wmoCode = 61;          // slight rain, so the umbrella shows up
        w.current.day = true;
        w.current.humidity = 78;
        final long midnight = midnight();
        w.sunrise = midnight + 7 * 3600;
        w.sunset = midnight + 19 * 3600 + 1800;
        w.moonPhase = 190;

        final int[][] days = {
                // wmo, max, min, rain in tenths of a millimetre, wind in tenths of m/s, direction
                {61, 15, 9, 23, 72, 225},
                {3, 14, 8, 0, 41, 180},
                {80, 12, 7, 55, 103, 270},
                {75, 2, -4, 18, 61, 45},
                {0, 17, 6, 0, 22, 90},
                {95, 19, 11, 140, 155, 200},
                {1, 16, 10, 0, 33, 160},
        };
        for (int i = 0; i < days.length; i++) {
            final OeplWeather.Day d = new OeplWeather.Day();
            d.epochSeconds = midnight + i * 86400L;
            d.wmoCode = days[i][0];
            d.maxTemperature = days[i][1];
            d.minTemperature = days[i][2];
            d.precipitation = days[i][3] / 10f;
            d.windSpeed = days[i][4] / 10f;
            d.windDirection = days[i][5];
            w.days.add(d);
        }
        final long now = System.currentTimeMillis() / 1000L;
        final float[] rain = {0f, 0.2f, 1.4f, 2.6f, 1.1f, 0f, 0f, 0.4f, 3.8f, 1.2f, 0f, 0f,
                0.1f, 0f, 0f, 0.9f, 2.2f, 0.3f, 0f, 0f, 0f, 0f, 0.6f, 0f};
        for (int i = 0; i < rain.length; i++) {
            final OeplWeather.Hour h = new OeplWeather.Hour();
            h.epochSeconds = now + i * 3600L;
            h.temperature = 13f + (i % 7) - 3;
            h.wmoCode = rain[i] > 1f ? 63 : (rain[i] > 0f ? 51 : 3);
            h.precipitation = rain[i];
            w.hours.add(h);
        }
        return w;
    }

    /** The same weather in the plain shape the cards read it in. */
    public static WeatherSpec spec() {
        final WeatherSpec spec = new WeatherSpec();
        spec.setLocation(stress ? LONG_PLACE : "Hamburg");
        spec.setCurrentTemp(287);
        spec.setCurrentConditionCode(802);
        spec.setCurrentCondition("Stark bewoelkt");
        spec.setTodayMaxTemp(289);
        spec.setTodayMinTemp(281);
        spec.setWindSpeed(26f);
        spec.setWindDirection(225);
        spec.setSunRise((int) (System.currentTimeMillis() / 1000) - 3600 * 6);
        spec.setSunSet((int) (System.currentTimeMillis() / 1000) + 3600 * 4);
        spec.setTimestamp((int) (System.currentTimeMillis() / 1000));

        final ArrayList<WeatherSpec.Daily> days = new ArrayList<>();
        for (final int[] f : new int[][]{{290, 282, 500}, {288, 281, 803}, {286, 280, 200},
                {275, 268, 601}, {293, 284, 800}}) {
            final WeatherSpec.Daily d = new WeatherSpec.Daily();
            d.setMaxTemp(f[0]);
            d.setMinTemp(f[1]);
            d.setConditionCode(f[2]);
            days.add(d);
        }
        spec.setForecasts(days);

        final ArrayList<WeatherSpec.Hourly> hourly = new ArrayList<>();
        final int base = (int) (System.currentTimeMillis() / 1000);
        final int[] curve = {287, 288, 290, 292, 293, 292, 290, 287, 285, 283, 282, 281};
        for (int i = 0; i < curve.length; i++) {
            final WeatherSpec.Hourly hr = new WeatherSpec.Hourly();
            hr.setTimestamp(base + i * 3600);
            hr.setTemp(curve[i]);
            hr.setConditionCode(i % 4 == 0 ? 500 : 802);
            hourly.add(hr);
        }
        spec.setHourly(hourly);
        return spec;
    }

    public static long midnight() {
        final Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis() / 1000L;
    }

    public static List<CalendarEvent> events() {
        final long base = midnight() * 1000L;
        final long now = System.currentTimeMillis();
        final List<CalendarEvent> events = new ArrayList<>();
        // one running right now, one later today, one with a title no panel can hold, one
        // tomorrow, one all day
        if (stress) {
            // every title too long, and two on the same morning, so that nothing is placed by
            // chance: this is the shape a real calendar has in a family of four
            events.add(event(now - 600_000L, now + 1800_000L, 0,
                    "Jahreshauptversammlung des Kleingartenvereins", false));
            events.add(event(now + 300_000L, now + 3600_000L, 1,
                    "Elterngespraech mit Frau Hohenschwangau-Reisinger", false));
            events.add(event(base + 13 * 3600_000L, base + 14 * 3600_000L, 2,
                    "Zahnarzt Dr. Mueller-Luedenscheidt, Praxis am Hauptbahnhof", false));
            events.add(event(base + 86400_000L + 10 * 3600_000L,
                    base + 86400_000L + 12 * 3600_000L, 3,
                    "Werkstatttermin: Inspektion, Reifen und Klimaanlage", false));
            events.add(allDayEvent(1, 2, 4, "Betriebsausflug in den Harz mit Uebernachtung"));
            // one running from early on one day until late on another, which is drawn on each
            // of the days it covers
            events.add(event(base + 86400_000L + 4 * 3600_000L,
                    base + 3 * 86400_000L + 23 * 3600_000L, 6,
                    "Klassenfahrt nach Hamburg, Abfahrt am Schulhof", false));
            return events;
        }
        events.add(event(now - 600_000L, now + 1800_000L, 0, "Standup", false));
        events.add(event(base + 13 * 3600_000L, base + 14 * 3600_000L, 1, "Zahnarzt", false));
        events.add(event(base + 16 * 3600_000L, base + 18 * 3600_000L, 2,
                "Einkaufen mit der ganzen Familie im Baumarkt", false));
        events.add(event(base + 86400_000L + 10 * 3600_000L,
                base + 86400_000L + 11 * 3600_000L, 3, "Werkstatt", false));
        events.add(allDayEvent(1, 1, 4, "Urlaub"));
        events.add(event(base + 2 * 86400_000L + 9 * 3600_000L,
                base + 2 * 86400_000L + 10 * 3600_000L, 5, "Elternabend", false));
        // From four in the morning of one day until eleven at night of another: an appointment
        // with hours of its own that still takes whole days, which is the shape the week grid
        // used to draw in the column it began in and nowhere else.
        events.add(event(base + 86400_000L + 4 * 3600_000L,
                base + 3 * 86400_000L + 23 * 3600_000L, 6, "Messebesuch in Hannover", false));
        return events;
    }

    /**
     * An all day entry the way the calendar provider hands one over: not a moment but a date,
     * and that date as midnight in UTC rather than in the time zone one is standing in. Built
     * from local midnights instead, the demo was the only place in this project where an all
     * day entry looked straightforward - which is why reading it as a moment went unnoticed
     * until a holiday was drawn across the day after it.
     *
     * @param from   the first day, counted from today
     * @param length how many days it covers
     */
    private static CalendarEvent allDayEvent(final int from, final int length, final int id,
                                             final String title) {
        final Calendar local = Calendar.getInstance();
        local.add(Calendar.DAY_OF_MONTH, from);
        final Calendar utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
        final long begin = utc.getTimeInMillis();
        utc.add(Calendar.DAY_OF_MONTH, length);
        return event(begin, utc.getTimeInMillis(), id, title, true);
    }

    private static CalendarEvent event(final long begin, final long end, final int id,
                                       final String title, final boolean allDay) {
        return new CalendarEvent(begin, end, id, title, "", "", "cal", 0, allDay);
    }

    public static List<OeplRssClient.Item> feed() {
        return OeplRssClient.parse(
                "<rss><channel>"
                        + "<item><title>Hochwasserlage an der Elbe entspannt sich langsam</title>"
                        + "<description>Die Pegel sinken, die Sperrungen bleiben vorerst.</description></item>"
                        + "<item><title>Neue Fahrplaene ab Dezember</title>"
                        + "<description>Mehr Zuege nach Berlin, dafuer weniger am Wochenende.</description></item>"
                        + "<item><title>Stadt sucht Namen fuer die neue Faehre</title>"
                        + "<description>Vorschlaege koennen bis Ende des Monats eingereicht werden.</description></item>"
                        + "<item><title>Wochenmarkt zieht um</title>"
                        + "<description>Ab Mai auf dem Rathausplatz.</description></item>"
                        + "</channel></rss>");
    }

    public static List<PhoneStateStore.Note> notes(final boolean long_) {
        final String[][] data = long_
                ? new String[][]{
                {"Signal", "Anna Lindemann-Schmitt", "Bis gleich, ich bringe den Kuchen mit!"},
                {"Mail", "Ihre Rechnung fuer Oktober liegt bereit", "Bitte bis zum 30. zahlen"},
                {"Kalender", "Teambesprechung in 10 Minuten", ""},
                {"Messenger", "Tom", "Schaffst du 18 Uhr?"}}
                : new String[][]{
                {"Signal", "Anna", "Bis gleich!"},
                {"Mail", "Rechnung Mai", "Ihre Rechnung liegt bereit"},
                {"Kalender", "Teambesprechung in 10 min", ""},
                {"Messenger", "Tom", "Schaffst du 18 Uhr?"}};
        // built directly rather than pushed through the store, so one card's demo data cannot
        // leak into the next one's
        final List<PhoneStateStore.Note> notes = new ArrayList<>();
        final long now = System.currentTimeMillis();
        for (int i = 0; i < data.length; i++) {
            notes.add(new PhoneStateStore.Note(now - i * 600_000L, data[i][0], data[i][1],
                    data[i][2].isEmpty() ? null : data[i][2]));
        }
        return notes;
    }

    /**
     * Headlines, as a feed would hand them over.
     * <p>
     * Put through the feed reader rather than built by hand, because the reader is what the app
     * uses and its item class is not something another package may make. That the canned feed
     * has to survive the parser as well is a bonus rather than the point.
     */
    public static List<de.atc1441.oepllink.oepl.card.OeplRssClient.Item> headlines() {
        final String[][] items = {
                {"Tarifrunde im Nahverkehr geht in die dritte Woche",
                        "Die Verhandlungen wurden am Abend ohne Ergebnis vertagt."},
                {"Neue Bruecke ueber die Elbe wird einen Monat frueher fertig",
                        "Die Freigabe ist nun fuer Ende Maerz geplant."},
                {"Rekordwinter fuer die Windkraft",
                        "Zum ersten Mal kam mehr als die Haelfte des Stroms aus dem Wind."},
                {"Forscher entschluesseln den Duft alter Buecher",
                        "Dahinter stecken vor allem zerfallende Klebstoffe."},
                {"Zweite Liga: Aufsteiger gewinnt zum siebten Mal in Folge",
                        "Der Trainer spricht von einem Lauf, der irgendwann endet."},
                {"Wetterdienst warnt vor Glatteis in der Nacht",
                        "Betroffen ist vor allem der Norden."},
        };
        final StringBuilder xml = new StringBuilder(
                "<rss version=\"2.0\"><channel><title>Nachrichten</title>");
        for (final String[] item : items) {
            xml.append("<item><title>").append(item[0]).append("</title><description>")
                    .append(item[1]).append("</description></item>");
        }
        xml.append("</channel></rss>");
        return de.atc1441.oepllink.oepl.card.OeplRssClient.parse(xml.toString());
    }

    /** A watch list that has just been fetched: a coin, two indices and an ounce of gold. */
    public static List<MarketsClient.Quote> quotes() {
        final List<MarketsClient.Quote> quotes = new ArrayList<>();
        quotes.add(new MarketsClient.Quote("BTC-EUR", "Bitcoin", 45963.09f, 789.72f, 1.75f,
                walk(44000f, 31, 0.9f)));
        quotes.add(new MarketsClient.Quote("^GDAXI", "DAX", 26559.65f, 65.84f, 0.25f,
                walk(25800f, 21, 0.4f)));
        quotes.add(new MarketsClient.Quote("^GSPC", "S&P 500", 7393.4f, -25.6f, -0.35f,
                walk(7500f, 21, 0.3f)));
        quotes.add(new MarketsClient.Quote("GC=F", "Gold", 3555.6f, -8.6f, -0.24f,
                walk(3480f, 21, 0.5f)));
        return quotes;
    }

    /** A plausible series: a drift with a wobble on it, settled rather than random. */
    private static float[] walk(final float from, final int points, final float swing) {
        final float[] out = new float[points];
        for (int i = 0; i < points; i++) {
            final float along = i / (float) (points - 1);
            out[i] = from * (1f + along * swing / 20f
                    + (float) Math.sin(i * 1.3f) * swing / 140f);
        }
        return out;
    }

    /** The newest poll, as the archive would have it. */
    public static PollsClient.Poll poll() {
        final List<PollsClient.Share> shares = new ArrayList<>();
        final Object[][] data = {{"AfD", 28f}, {"CDU/CSU", 20f}, {"Gruene", 16f}, {"SPD", 15f},
                {"Linke", 10f}, {"Sonstige", 8f}, {"FDP", 3f}};
        for (final Object[] one : data) {
            shares.add(new PollsClient.Share((String) one[0], (Float) one[1]));
        }
        return new PollsClient.Poll("Bundestag", "Forsa", "2026-12-22", 2502, shares,
                "dawum.de");
    }

    /**
     * A spring morning's pollen count, with one allergen the forecast says nothing about.
     * <p>
     * The gap matters: a panel has to read as "nobody knows" rather than as "nothing in the
     * air", and the only way to see that it does is to draw it.
     */
    public static PollenClient.Pollen pollen() {
        final float[] now = {12f, 180f, 3f, 0f, -1f, -1f};
        final float[][] days = {
                {14f, 22f, 9f, 4f},
                {210f, 340f, 120f, 60f},
                {4f, 6f, 18f, 24f},
                {0f, 0f, 0f, 1f},
                {-1f, -1f, -1f, -1f},
                {-1f, -1f, -1f, -1f},
        };
        return new PollenClient.Pollen("Hamburg", now, days,
                new String[]{"Mi", "Do", "Fr", "Sa"}, 32, 18.4f, 9.2f, 1.4f);
    }

    public static MusicInfo music() {
        return new MusicInfo("Marconi Union", "Ambient Transmissions Vol. 2", "Weightless");
    }
}
