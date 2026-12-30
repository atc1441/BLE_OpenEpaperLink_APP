package de.atc1441.oepllink.oepl;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;

/**
 * The things the panels show that are not about one panel: the news feed, the watch list of
 * prices, which parliament the polls are for, and which pollen their owner reacts to.
 * <p>
 * These live with the app rather than with a display on purpose. Somebody who is allergic to
 * birch is allergic to birch in the kitchen and in the hall, and a watch list typed into six
 * panels in turn is a watch list that is wrong in five of them by the end of the month. So they
 * are set once, under Content, and every design on every display draws on them - which is also
 * what makes a design worth passing around: it says "the headlines" rather than "these
 * headlines from this address".
 * <p>
 * The one exception is the feed, because a display had its own feed address before this screen
 * existed and a kitchen panel may well want a different newspaper from the one in the hall.
 * A display that has one keeps it; see {@link OEPLPrefs#newsUrl}.
 */
public final class ContentSources {

    /** A feed picked from the list; its value is the address, which is then kept below. */
    public static final String PREF_NEWS_PICK = "pref_content_news_pick";
    public static final String PREF_NEWS_URL = "pref_content_news_url";
    /** A ready-made watch list; its value is the list, which is then kept below. */
    public static final String PREF_MARKET_PICK = "pref_content_market_pick";
    public static final String PREF_MARKET_SYMBOLS = "pref_content_market_symbols";
    /** Which parliament the poll panels are about, as dawum.de numbers them. */
    public static final String PREF_POLL_PARLIAMENT = "pref_content_poll_parliament";
    /** Which pollen to show, out of the six the forecast covers. */
    public static final String PREF_ALLERGIES = "pref_content_allergies";
    /** Where the pollen count is for, when it is not where the display's weather is. */
    public static final String PREF_POLLEN_PLACE = "pref_content_pollen_place";

    /** The six the European pollen forecast covers, in the order a year brings them. */
    public static final String[] ALLERGENS = {
            "alder", "birch", "grass", "mugwort", "ragweed", "olive"};

    private ContentSources() {
    }

    private static SharedPreferences prefs() {
        return App.getPrefs();
    }

    @Nullable
    private static Context context() {
        return App.getContext();
    }

    /** The feed the news panels read, or the one the app ships with for this language. */
    public static String newsUrl() {
        final String own = prefs().getString(PREF_NEWS_URL, "").trim();
        if (!own.isEmpty()) {
            return own;
        }
        final Context context = context();
        return context == null ? "" : context.getString(R.string.news_feed_default).trim();
    }

    /** The watch list the price panels read, or the one the app ships with. */
    public static String marketSymbols() {
        final String own = prefs().getString(PREF_MARKET_SYMBOLS, "").trim();
        if (!own.isEmpty()) {
            return own;
        }
        final Context context = context();
        return context == null ? "" : context.getString(R.string.market_symbols_default).trim();
    }

    /** Which parliament the poll panels ask about, the Bundestag unless told otherwise. */
    public static String pollParliament() {
        final String chosen = prefs().getString(PREF_POLL_PARLIAMENT, "").trim();
        return chosen.isEmpty() ? PollsClient.DEFAULT_PARLIAMENT : chosen;
    }

    /**
     * Which pollen somebody wants to hear about, in the order of the year.
     * <p>
     * All six until somebody says otherwise: a panel that shows everything teaches what there
     * is to switch off, while a panel that shows nothing until a list has been ticked looks
     * broken. The order is the fixed one rather than the order they were ticked in, so a
     * calendar keeps its rows where they were between two readings of it.
     */
    public static List<String> allergies() {
        final Set<String> chosen = prefs().getStringSet(PREF_ALLERGIES, null);
        final List<String> out = new ArrayList<>(ALLERGENS.length);
        for (final String one : ALLERGENS) {
            if (chosen == null || chosen.contains(one)) {
                out.add(one);
            }
        }
        // every one of them ticked off again is still a calendar, so it falls back to all of
        // them rather than drawing an empty box
        return out.isEmpty() ? Arrays.asList(ALLERGENS) : out;
    }

    /** True when this is one of the six and it is wanted. */
    public static boolean allergicTo(final String allergen) {
        return allergies().contains(allergen.toLowerCase(Locale.ROOT));
    }

    /**
     * Where the pollen count is taken for: the place set under Content, else the place this
     * display shows the weather of.
     */
    public static String pollenPlace(@Nullable final SharedPreferences displayPrefs) {
        final String own = prefs().getString(PREF_POLLEN_PLACE, "").trim();
        if (!own.isEmpty()) {
            return own;
        }
        return displayPrefs == null ? "" : OEPLPrefs.weatherLocation(displayPrefs);
    }

    /** What an allergen is called in the app's language. */
    public static String allergenName(final Context context, final String allergen) {
        switch (allergen.toLowerCase(Locale.ROOT)) {
            case "alder": return context.getString(R.string.pollen_alder);
            case "birch": return context.getString(R.string.pollen_birch);
            case "grass": return context.getString(R.string.pollen_grass);
            case "mugwort": return context.getString(R.string.pollen_mugwort);
            case "ragweed": return context.getString(R.string.pollen_ragweed);
            case "olive": return context.getString(R.string.pollen_olive);
            default: return allergen;
        }
    }

    /** The names of everything that is ticked, in one set, for a quick test. */
    public static Set<String> allergySet() {
        return new LinkedHashSet<>(allergies());
    }
}
