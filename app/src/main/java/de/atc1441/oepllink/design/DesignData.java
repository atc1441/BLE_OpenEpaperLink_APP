package de.atc1441.oepllink.design;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.CalendarEvent;
import de.atc1441.oepllink.core.CalendarReader;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.ContentSources;
import de.atc1441.oepllink.oepl.MarketsClient;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLStatusStore;
import de.atc1441.oepllink.oepl.PhoneStateStore;
import de.atc1441.oepllink.oepl.PollenClient;
import de.atc1441.oepllink.oepl.PollsClient;
import de.atc1441.oepllink.oepl.card.OeplRssClient;
import de.atc1441.oepllink.oepl.card.OeplCardFactory;
import de.atc1441.oepllink.oepl.card.OeplReading;
import de.atc1441.oepllink.oepl.card.OeplReadings;
import de.atc1441.oepllink.oepl.card.OeplWeather;

/**
 * Everything a written design can draw on, gathered once for one card.
 * <p>
 * Gathered rather than looked up as it goes, because a design may mention the same appointment
 * four times and the calendar is a database query. It is also what the brief for an outside
 * author is built from: the same object answers "what is there" and "what does it say right
 * now", so the list of variables and the example values beside them cannot drift apart.
 */
public final class DesignData {
    private static final Logger LOG = LoggerFactory.getLogger(DesignData.class);

    public final Context context;
    public final OeplDisplay display;
    public final SharedPreferences prefs;
    @Nullable
    public final OeplWeather weather;
    public final List<CalendarEvent> events;
    public final List<OeplReading> readings;
    public final List<PhoneStateStore.Note> notifications;
    /** The headlines of the feed this display reads, newest first. */
    public final List<OeplRssClient.Item> headlines;
    /** What the feed calls itself, for the heading above them. */
    public final String feedTitle;
    /** The watch list, in the order it is configured. */
    public final List<MarketsClient.Quote> quotes;
    /** The newest poll for the parliament set under Content. */
    @Nullable
    public final PollsClient.Poll poll;
    /** What is in the air where this display hangs. */
    @Nullable
    public final PollenClient.Pollen pollen;
    public final int phoneBattery;
    /** The panel this card is being drawn for, in pixels, after any turn it is given. */
    public int panelWidth;
    public int panelHeight;
    public int panelColors = 3;

    public DesignData(final Context context, final OeplDisplay display,
                      final SharedPreferences prefs) {
        this.context = context;
        this.display = display;
        this.prefs = prefs;
        this.weather = OeplCardFactory.weather(prefs);
        List<CalendarEvent> found = Collections.emptyList();
        try {
            found = new CalendarReader(context, prefs).upcoming();
        } catch (final Exception e) {
            LOG.warn("could not read the calendar for a design", e);
        }
        this.events = found;
        List<OeplReading> values = Collections.emptyList();
        try {
            values = OeplReadings.collect(context, display, prefs, weather, found, 16);
        } catch (final Exception e) {
            LOG.warn("could not collect the readings for a design", e);
        }
        this.readings = values;
        this.notifications = PhoneStateStore.notifications();
        // These four were fetched before the picture was asked for, by OEPLContentSync, and
        // are read out of their caches here. A design draws them where it likes; what they
        // are is set once for the app, under Content.
        this.headlines = OeplRssClient.cached();
        this.feedTitle = OEPLPrefs.rssTitle(prefs).isEmpty()
                ? OeplRssClient.channelTitle() : OEPLPrefs.rssTitle(prefs);
        this.quotes = MarketsClient.cached();
        this.poll = PollsClient.cached();
        this.pollen = PollenClient.cached();
        this.phoneBattery = PhoneStateStore.phoneBattery(context);
        this.panelWidth = prefs.getInt(OEPLPrefs.PANEL_WIDTH, 296);
        this.panelHeight = prefs.getInt(OEPLPrefs.PANEL_HEIGHT, 128);
        this.panelColors = Math.max(2, prefs.getInt(OEPLPrefs.PANEL_COLORS, 3));
    }

    /**
     * A design drawn against data that was handed over rather than gathered.
     * <p>
     * Same card, same drawing code, numbers somebody chose. The sweep that renders every
     * bundled design onto a contact sheet needs it, because a test machine has no calendar,
     * no forecast and no notifications, and a design can only be judged against data that
     * looks like a Tuesday.
     */
    DesignData(final Context context, final OeplDisplay display, final SharedPreferences prefs,
               @Nullable final OeplWeather weather, final List<CalendarEvent> events,
               final List<OeplReading> readings,
               final List<PhoneStateStore.Note> notifications, final int phoneBattery,
               final List<OeplRssClient.Item> headlines, final String feedTitle,
               final List<MarketsClient.Quote> quotes, @Nullable final PollsClient.Poll poll,
               @Nullable final PollenClient.Pollen pollen) {
        this.headlines = headlines;
        this.feedTitle = feedTitle;
        this.quotes = quotes;
        this.poll = poll;
        this.pollen = pollen;
        this.context = context;
        this.display = display;
        this.prefs = prefs;
        this.weather = weather;
        this.events = events;
        this.readings = readings;
        this.notifications = notifications;
        this.phoneBattery = phoneBattery;
        this.panelWidth = prefs.getInt(OEPLPrefs.PANEL_WIDTH, 296);
        this.panelHeight = prefs.getInt(OEPLPrefs.PANEL_HEIGHT, 128);
        this.panelColors = Math.max(2, prefs.getInt(OEPLPrefs.PANEL_COLORS, 3));
    }

    /** The display's own last readings, as the status store has them. */
    public int batteryMillivolts() {
        return prefs.getInt(OEPLPrefs.LAST_BATTERY_MV, -1);
    }

    public int panelTemperature() {
        return prefs.getInt(OEPLPrefs.LAST_PANEL_TEMPERATURE, -100);
    }

    public long lastUpdate() {
        return prefs.getLong(OEPLPrefs.LAST_UPDATE_MILLIS, 0L);
    }

    public long lastHeard() {
        return prefs.getLong(OEPLStatusStore.LAST_ADVERT_MILLIS, 0L);
    }

    /** Where the pollen count is taken for: the Content place, else this display's own. */
    public String pollenPlace() {
        return ContentSources.pollenPlace(prefs);
    }

    /** The text this display was given, which a design can put anywhere it likes. */
    public String ownText() {
        return OEPLPrefs.customText(prefs);
    }

    public static DesignData of(final Context context, final OeplDisplay display) {
        return new DesignData(context, display,
                App.getDeviceSpecificSharedPrefs(display.getAddress()));
    }

    /** A copy of the appointments, soonest first, so a caller may cut it without harm. */
    public List<CalendarEvent> someEvents(final int most) {
        final List<CalendarEvent> out = new ArrayList<>();
        for (int i = 0; i < Math.min(most, events.size()); i++) {
            out.add(events.get(i));
        }
        return out;
    }
}
