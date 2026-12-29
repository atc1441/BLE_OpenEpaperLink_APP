package de.atc1441.oepllink.oepl;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Displays;
import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.WeatherSpec;
import de.atc1441.oepllink.oepl.card.OeplCardFactory;
import de.atc1441.oepllink.oepl.content.CalendarContent;
import de.atc1441.oepllink.oepl.content.ClockContent;
import de.atc1441.oepllink.oepl.content.ForecastContent;
import de.atc1441.oepllink.oepl.content.ImageContent;
import de.atc1441.oepllink.oepl.content.HourlyWeatherContent;
import de.atc1441.oepllink.oepl.content.MusicContent;
import de.atc1441.oepllink.oepl.content.NotificationsContent;
import de.atc1441.oepllink.oepl.content.CardContent;
import de.atc1441.oepllink.oepl.content.DateContent;
import de.atc1441.oepllink.oepl.content.SplitContent;
import de.atc1441.oepllink.oepl.content.StatusContent;
import de.atc1441.oepllink.oepl.content.TextContent;
import de.atc1441.oepllink.oepl.content.WeatherContent;
import de.atc1441.oepllink.core.CalendarEvent;
import de.atc1441.oepllink.core.CalendarReader;

/**
 * Builds the content a display is configured to show. Adding a new kind of card means writing a
 * {@link CardContent} and adding one case here plus an entry in the settings list.
 */
public final class CardContentFactory {
    private static final Logger LOG = LoggerFactory.getLogger(CardContentFactory.class);

    public static final String WEATHER = "weather";
    public static final String DATE = "date";
    public static final String CALENDAR = "calendar";
    public static final String TEXT = "text";
    public static final String STATUS = "status";
    public static final String WEATHER_CALENDAR = "weather_calendar";
    public static final String WEATHER_DATE = "weather_date";
    public static final String DATE_CALENDAR = "date_calendar";
    public static final String CLOCK = "clock";
    public static final String NOTIFICATIONS = "notifications";
    public static final String MUSIC = "music";
    public static final String HOURLY = "hourly";
    public static final String FORECAST = "forecast";
    public static final String CLOCK_WEATHER = "clock_weather";
    public static final String WEATHER_NOTIFICATIONS = "weather_notifications";
    public static final String CALENDAR_NOTIFICATIONS = "calendar_notifications";
    public static final String DASHBOARD = "dashboard";
    /** A picture chosen on the phone. */
    public static final String IMAGE = "image";
    /** A picture fetched from a URL, the way the access point's image slot works. */
    public static final String IMAGE_URL = "image_url";

    private CardContentFactory() {
    }

    /**
     * True for a design whose subject is the appointments, by either family's name for it.
     * <p>
     * It lives here because this is the file that knows both families. The quartered panel is
     * what asks: a quarter showing the calendar and a quarter showing the dashboard list are
     * one choice rather than two, since the list carries the next few appointments in it as
     * well - and a drawn calendar beside a list of the same appointments is the same thing
     * twice, whichever of them is called what.
     */
    public static boolean drawsTheCalendar(final String id) {
        return CALENDAR.equals(id) || WEATHER_CALENDAR.equals(id) || DATE_CALENDAR.equals(id)
                || CALENDAR_NOTIFICATIONS.equals(id) || DASHBOARD.equals(id)
                || OeplCardFactory.CALENDAR.equals(id)
                || OeplCardFactory.CALENDAR_WEEK.equals(id)
                || OeplCardFactory.BOARD.equals(id)
                || OeplCardFactory.MONTH.equals(id)
                || OeplCardFactory.WALL.equals(id);
    }

    /**
     * What the chosen card is still waiting for before there is anything worth sending, or
     * null when it can be drawn.
     * <p>
     * Picking "picture" and then choosing the picture are two steps, and between them the card
     * has nothing on it but the words "no picture". Sending that is worse than sending
     * nothing: it wipes whatever the panel was showing, costs a connection and a full refresh
     * of the display, and is gone again a few seconds later. So a card whose content is
     * something the user hands over by hand waits until it has been handed over, and the panel
     * keeps what it had until then.
     * <p>
     * This is only about a source that was never set. A feed that does not answer or a picture
     * that will not download are different: there the user has said what they want and the
     * card saying so is the useful answer.
     */
    @Nullable
    public static String waitingForSource(final SharedPreferences prefs) {
        final String content = OEPLPrefs.contentType(prefs);
        if (IMAGE.equals(content) && OEPLPrefs.imageUri(prefs).isEmpty()) {
            return "no picture chosen yet";
        }
        if (IMAGE_URL.equals(content) && OEPLPrefs.imageUrl(prefs).isEmpty()) {
            return "no address for the picture yet";
        }
        if (OeplCardFactory.QR.equals(content) && OEPLPrefs.qrContent(prefs).isEmpty()) {
            return "nothing to put in the code yet";
        }
        if (OeplCardFactory.RSS.equals(content) && OEPLPrefs.rssUrl(prefs).isEmpty()) {
            return "no feed address yet";
        }
        if ((TEXT.equals(content) || OeplCardFactory.POSTER.equals(content))
                && OEPLPrefs.customText(prefs).trim().isEmpty()) {
            return "no text yet";
        }
        return null;
    }

    public static CardContent create(final Context context, final OeplDisplay device,
                                     final SharedPreferences prefs) {
        return create(context, device, prefs, OEPLPrefs.contentType(prefs));
    }

    /**
     * Builds one particular content rather than the configured one, which is what lets the
     * design picker draw all of them side by side with this display's own data.
     */
    public static CardContent create(final Context context, final OeplDisplay device,
                                     final SharedPreferences prefs, final String id) {
        if (de.atc1441.oepllink.design.DesignStore.isDesign(id)) {
            // a design somebody wrote, or that something wrote for them; it draws the panel
            // from a file rather than from code
            final de.atc1441.oepllink.design.DesignSpec design =
                    de.atc1441.oepllink.design.DesignStore.forContent(context, id);
            if (design != null) {
                return new de.atc1441.oepllink.design.DesignCard(design,
                        new de.atc1441.oepllink.design.DesignData(context, device, prefs));
            }
            // the design was deleted while a display was still set to it
            return weather(prefs);
        }
        if (OeplCardFactory.handles(id)) {
            // one of the cards that copies the OpenEPaperLink layouts; it draws the whole panel
            return OeplCardFactory.create(context, device, prefs, id);
        }
        switch (id) {
            case DATE:
                return new DateContent();
            case CALENDAR:
                return calendar(context, device, prefs);
            case TEXT:
                return text(prefs);
            case STATUS:
                return status();
            case WEATHER_CALENDAR:
                return new SplitContent(weather(prefs), calendar(context, device, prefs), 0.55f);
            case WEATHER_DATE:
                return new SplitContent(weather(prefs), new DateContent(), 0.6f);
            case DATE_CALENDAR:
                return new SplitContent(new DateContent(), calendar(context, device, prefs), 0.4f);
            case CLOCK:
                return new ClockContent();
            case NOTIFICATIONS:
                return notifications(context, prefs);
            case MUSIC:
                // asked here rather than relied upon from the last notification: a card drawn
                // by the timer would otherwise show the track that was playing then
                de.atc1441.oepllink.service.NotificationBridge.readMusic(context);
                return new MusicContent(PhoneStateStore.music(), PhoneStateStore.musicPlaying(),
                        context.getString(PhoneStateStore.musicPlaying()
                                ? R.string.oepl_card_music_playing
                                : R.string.oepl_card_music_last));
            case HOURLY:
                return new HourlyWeatherContent(spec(prefs), OEPLPrefs.forecastHours(prefs),
                        context.getString(R.string.oepl_card_curve));
            case FORECAST:
                return new ForecastContent(spec(prefs),
                        Math.max(3, OEPLPrefs.forecastDays(prefs)),
                        context.getString(R.string.oepl_card_forecast));
            case CLOCK_WEATHER:
                return new SplitContent(new ClockContent(), weather(prefs), 0.45f);
            case WEATHER_NOTIFICATIONS:
                return new SplitContent(weather(prefs), notifications(context, prefs), 0.5f);
            case CALENDAR_NOTIFICATIONS:
                return new SplitContent(calendar(context, device, prefs),
                        notifications(context, prefs), 0.5f);
            case DASHBOARD:
                return new SplitContent(weather(prefs),
                        new SplitContent(calendar(context, device, prefs),
                                notifications(context, prefs), 0.5f),
                        0.45f);
            case IMAGE:
            case IMAGE_URL:
                return image(context, device, prefs, id);
            case WEATHER:
            default:
                return weather(prefs);
        }
    }

    /**
     * A picture, reduced to the colours this panel actually has. The palette comes from the
     * display rather than from a constant: dithering a photograph against three colours when the
     * panel has four throws away a quarter of what it could show.
     */
    private static CardContent image(final Context context, final OeplDisplay device,
                                     final SharedPreferences prefs, final String id) {
        final int[] panel = OEPLCardPreview.panelSize(prefs);
        final Bitmap picture = OEPLImageSource.load(context, prefs, id, device.getAddress(),
                panel[0], panel[1]);
        return new ImageContent(picture, OEPLPrefs.imageDither(prefs),
                OEPLPrefs.imageFit(prefs), palette(prefs, panel[2]),
                OEPLPrefs.imageZoom(prefs), OEPLPrefs.imagePanX(prefs),
                OEPLPrefs.imagePanY(prefs));
    }

    /**
     * The colours this panel can light up, in the order the codec expects them: darkest first,
     * paper last, because that is what tells a grey from a coloured pixel apart.
     */
    private static int[] palette(final SharedPreferences prefs, final int colorCount) {
        // asked the same way the push asks it, so a picture on a yellow tag is dithered
        // against yellow rather than against a red the panel cannot print
        return OEPLImageCodec.palette(colorCount, OEPLCardPreview.accentIsYellow(prefs));
    }

    private static CardContent weather(final SharedPreferences prefs) {
        return new WeatherContent(spec(prefs), OEPLPrefs.forecastDays(prefs));
    }

    /** The forecast the app fetched, or null while there is none yet. */
    @Nullable
    private static WeatherSpec spec(final SharedPreferences prefs) {
        return OpenMeteoClient.cached();
    }

    private static CardContent notifications(final Context context,
                                             final SharedPreferences prefs) {
        final List<PhoneStateStore.Note> notes = PhoneStateStore.notifications();
        return new NotificationsContent(notes, OEPLPrefs.notificationCount(prefs),
                context.getString(R.string.oepl_card_notifications, notes.size()));
    }

    private static CardContent calendar(final Context context, final OeplDisplay device,
                                        final SharedPreferences prefs) {
        List<CalendarEvent> events = Collections.emptyList();
        try {
            events = new CalendarReader(context, prefs).upcoming();
        } catch (final Exception e) {
            // typically a missing calendar permission, which must not take the whole card down
            LOG.warn("could not read the calendar", e);
        }
        return new CalendarContent(events, OEPLPrefs.calendarEvents(prefs));
    }

    private static CardContent text(final SharedPreferences prefs) {
        final String raw = OEPLPrefs.customText(prefs);
        final List<String> lines = new ArrayList<>();
        for (final String line : raw.split("\\r?\\n")) {
            if (!line.trim().isEmpty()) {
                lines.add(line.trim());
            }
        }
        String heading = null;
        if (lines.size() > 1) {
            heading = lines.remove(0);
        }
        return new TextContent(heading, lines);
    }

    /**
     * What there is to report about the household: the phone's own battery, and that of every
     * other panel. A display cannot see its own neighbours, so this is the one card that says
     * which tag in the flat is about to need a new cell.
     */
    private static CardContent status() {
        final List<StatusContent.Entry> entries = new ArrayList<>();
        try {
            final Context context = App.getContext();
            final int phone = PhoneStateStore.phoneBattery(context);
            if (phone >= 0) {
                entries.add(new StatusContent.Entry(
                        context.getString(R.string.oepl_card_phone), phone));
            }
            for (final OeplDisplay display : Displays.all()) {
                final int millivolts = App.getDeviceSpecificSharedPrefs(display.getAddress())
                        .getInt(OEPLPrefs.LAST_BATTERY_MV, -1);
                if (millivolts > 0) {
                    entries.add(new StatusContent.Entry(display.getAliasOrName(),
                            OEPLPrefs.batteryPercent(millivolts)));
                }
            }
        } catch (final Exception e) {
            LOG.warn("could not collect what the household reports", e);
        }
        return new StatusContent(App.getContext().getString(R.string.app_name), entries);
    }
}
