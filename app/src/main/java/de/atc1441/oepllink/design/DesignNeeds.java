package de.atc1441.oepllink.design;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import de.atc1441.oepllink.core.Permissions;
import de.atc1441.oepllink.oepl.CardContentFactory;
import de.atc1441.oepllink.oepl.OEPLContentOptions;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.service.NotificationBridge;

/**
 * What a design reads from the phone, and which of those things has not been granted or set
 * yet.
 * <p>
 * A design is chosen from a shelf of pictures, and every picture on that shelf was drawn with
 * made up data - it has to be, there is no other way to show a weather card to somebody who
 * has never told the app where they live. So the design that looked best in the list is quite
 * often the one that arrives on the panel with a hole where the weather was, and nothing
 * anywhere says why. The hole is not a fault in the design: it is a place nobody picked, a
 * calendar nobody let the app read, a picture nobody chose. Each of those takes one tap to put
 * right, and the moment to say so is the moment the design is sent.
 * <p>
 * The reading is deliberately a shallow one. An element is looked at for its kind, its source
 * and the variables in its text, in both arrangements, and that is all - there is no attempt
 * to work out whether the thing it draws would have been visible, or whether a fallback in
 * {@code {{a|b}}} would have covered for it. A design that mentions the weather is taken to
 * want the weather.
 */
public final class DesignNeeds {

    /** One thing a design reads that the person may not have given it yet. */
    public enum Need {
        /** Where the panel is, which is what every forecast and every pollen count needs. */
        PLACE,
        /** Permission to read the calendar. */
        CALENDAR,
        /** Notification access, for the notifications and for what is playing. */
        NOTIFICATIONS,
        /** A picture to draw, for a design with a picture frame in it. */
        PICTURE,
    }

    private DesignNeeds() {
    }

    // ------------------------------------------------------------------ what is wanted

    /** What this content reads, whether it is a written design or one of the app's own cards. */
    public static EnumSet<Need> of(final Context context, @Nullable final String content) {
        if (DesignStore.isDesign(content)) {
            return of(DesignStore.forContent(context, content));
        }
        return ofCard(content);
    }

    /** What a written design reads. */
    public static EnumSet<Need> of(@Nullable final DesignSpec design) {
        final EnumSet<Need> wants = EnumSet.noneOf(Need.class);
        if (design == null) {
            return wants;
        }
        collect(design.elements, wants);
        collect(design.portrait, wants);
        return wants;
    }

    /**
     * What one of the app's own cards reads.
     * <p>
     * Taken from {@link OEPLContentOptions}, which is already the one place that knows which
     * card reads what - a second table of the same thing is a second table to forget to
     * update.
     */
    public static EnumSet<Need> ofCard(@Nullable final String content) {
        final EnumSet<Need> wants = EnumSet.noneOf(Need.class);
        if (content == null || content.isEmpty() || DesignStore.isDesign(content)) {
            return wants;
        }
        final EnumSet<OEPLContentOptions.Option> options = OEPLContentOptions.of(content);
        if (options.contains(OEPLContentOptions.Option.WEATHER)) {
            wants.add(Need.PLACE);
        }
        if (options.contains(OEPLContentOptions.Option.CALENDAR_EVENTS)
                || options.contains(OEPLContentOptions.Option.CALENDAR_DAYS)
                || options.contains(OEPLContentOptions.Option.CALENDAR_TITLE)) {
            wants.add(Need.CALENDAR);
        }
        if (options.contains(OEPLContentOptions.Option.NOTIFICATIONS)) {
            wants.add(Need.NOTIFICATIONS);
        }
        // Only the card that draws a picture off the phone. The one that fetches a picture
        // from an address is waiting for the address instead, and that is a different sentence
        // on a different screen; see CardContentFactory.waitingForSource.
        if (CardContentFactory.IMAGE.equals(content)) {
            wants.add(Need.PICTURE);
        }
        return wants;
    }

    private static void collect(final List<DesignSpec.Element> side,
                                final EnumSet<Need> wants) {
        for (final DesignSpec.Element e : side) {
            final String source = e.source == null ? "" : e.source.trim();
            switch (e.type) {
                case DesignSpec.Element.Type.WEATHER_ICON:
                    // the rain of the hours ahead, which is the forecast as well
                case DesignSpec.Element.Type.BARS:
                case DesignSpec.Element.Type.POLLEN:
                    wants.add(Need.PLACE);
                    break;
                case DesignSpec.Element.Type.IMAGE:
                    wants.add(Need.PICTURE);
                    break;
                case DesignSpec.Element.Type.LIST:
                    listWants(source, wants);
                    break;
                case DesignSpec.Element.Type.CHART:
                    // a chart with nothing named draws the hours ahead
                    if (!source.startsWith("market.") && !source.startsWith("polls")) {
                        wants.add(Need.PLACE);
                    }
                    break;
                default:
                    break;
            }
            variableWants(e.text, wants);
        }
    }

    /** What a list of this source needs; an empty source lists the appointments. */
    private static void listWants(final String source, final EnumSet<Need> wants) {
        if (source.isEmpty() || "events".equals(source)) {
            wants.add(Need.CALENDAR);
            return;
        }
        if ("notifications".equals(source)) {
            wants.add(Need.NOTIFICATIONS);
            return;
        }
        if ("readings".equals(source)) {
            // the collected values are the weather, the next appointments, the house and this
            // phone, and the first two are the ones that can be missing
            wants.add(Need.PLACE);
            wants.add(Need.CALENDAR);
            return;
        }
        if ("forecast".equals(source) || "pollen".equals(source)) {
            wants.add(Need.PLACE);
        }
    }

    /** What the variables in a piece of text need. */
    private static void variableWants(final String text, final EnumSet<Need> wants) {
        if (text == null || text.isEmpty()) {
            return;
        }
        int i = 0;
        while (i < text.length()) {
            final int open = text.indexOf("{{", i);
            final int close = open < 0 ? -1 : text.indexOf("}}", open + 2);
            if (close < 0) {
                return;
            }
            for (final String one : text.substring(open + 2, close).split("\\|")) {
                nameWants(one.trim(), wants);
            }
            i = close + 2;
        }
    }

    private static void nameWants(final String name, final EnumSet<Need> wants) {
        if (name.startsWith("weather.") || name.startsWith("air.")
                || name.startsWith("pollen.")) {
            wants.add(Need.PLACE);
        } else if (name.startsWith("event.")) {
            wants.add(Need.CALENDAR);
        } else if (name.startsWith("note.")) {
            // "note" is the app's word for a notification, not for a note somebody typed
            wants.add(Need.NOTIFICATIONS);
        } else if ("phone.track".equals(name) || "phone.artist".equals(name)
                || "phone.playing".equals(name)) {
            wants.add(Need.NOTIFICATIONS);
        } else if (name.startsWith("reading.")) {
            wants.add(Need.PLACE);
            wants.add(Need.CALENDAR);
        }
    }

    // ------------------------------------------------------------------ what is missing

    /**
     * Of everything this content reads, what this display has not been given yet, in the order
     * it is worth putting right.
     *
     * @param prefs the display's own settings, since the place and the picture belong to it
     */
    public static List<Need> missing(final Context context, final SharedPreferences prefs,
                                     @Nullable final String content) {
        return missing(context, prefs, of(context, content));
    }

    public static List<Need> missing(final Context context, final SharedPreferences prefs,
                                     final EnumSet<Need> wants) {
        final List<Need> missing = new ArrayList<>();
        if (wants.contains(Need.PLACE) && OEPLPrefs.weatherLocation(prefs).isEmpty()) {
            missing.add(Need.PLACE);
        }
        if (wants.contains(Need.CALENDAR) && !Permissions.hasCalendar(context)) {
            missing.add(Need.CALENDAR);
        }
        if (wants.contains(Need.NOTIFICATIONS) && !NotificationBridge.isGranted(context)) {
            missing.add(Need.NOTIFICATIONS);
        }
        if (wants.contains(Need.PICTURE) && OEPLPrefs.imageUri(prefs).isEmpty()) {
            missing.add(Need.PICTURE);
        }
        return missing;
    }
}
