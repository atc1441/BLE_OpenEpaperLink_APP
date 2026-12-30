package de.atc1441.oepllink.design;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Files;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * The designs the app arrives with, so that the editor is a shelf of examples rather than an
 * empty room.
 * <p>
 * Every card the app draws from Java is a layout somebody cannot touch: it looks the way it
 * looks, and the only thing to do with it is choose it. These twenty two are the same kinds of
 * card written in the format the editor reads - a weather card, an agenda, a door sign, a
 * shelf label - so that the way to get the one you want is to open the nearest one and move
 * things about. That is also why each carries a note saying which part of it is worth changing
 * first.
 * <p>
 * They are copied out of the assets into the ordinary designs folder, because from then on
 * they are the person's designs and not the app's: editing one keeps the edit, and deleting
 * one keeps it deleted. A sample is only ever written once, the first time this version offers
 * it, and the ids already offered are remembered - otherwise every start would undo whatever
 * had been done to them, which is the one thing a shelf of examples must not do.
 */
public final class DesignSamples {
    private static final Logger LOG = LoggerFactory.getLogger(DesignSamples.class);

    /** The ids already written out, so a sample is offered once and not again. */
    private static final String KEY = "oepl_design_samples_offered";
    private static final String FOLDER = "designs";
    private static final int MOST_BYTES = 64 * 1024;

    /**
     * The samples, as the asset file name without its extension - which is also the design's
     * id, so that a second run recognises the one it wrote the first time.
     */
    private static final String[] IDS = {
            "sample_weather",
            "sample_forecast",
            "sample_rain",
            "sample_clock",
            "sample_today",
            "sample_agenda",
            "sample_notes",
            "sample_readings",
            "sample_status",
            "sample_doorplate",
            "sample_label",
            "sample_poster",
            "sample_photo",
            "sample_dial",
            "sample_curve",
            "sample_levels",
            "sample_night",
            "sample_week",
            "sample_hours",
            "sample_next",
            "sample_quarters",
            "sample_playing",
            "sample_headlines",
            "sample_ticker",
            "sample_coin",
            "sample_sunday",
            "sample_pollen",
            "sample_world",
            "sample_morning",
            "sample_frontpage",
            "sample_outside",
            "sample_wallboard",
            "sample_state",
    };

    /**
     * What each is called and what the note under it says, in the app's language.
     * <p>
     * In resources rather than in the files, because the files are English - they have to be,
     * the field names in the format are - and a person opening the Designs screen should not
     * be reading English headings in a German app. The two arrays run alongside {@link #IDS};
     * a test holds them to the same length.
     */
    @StringRes
    private static final int[] NAMES = {
            R.string.sample_weather,
            R.string.sample_forecast,
            R.string.sample_rain,
            R.string.sample_clock,
            R.string.sample_today,
            R.string.sample_agenda,
            R.string.sample_notes,
            R.string.sample_readings,
            R.string.sample_status,
            R.string.sample_doorplate,
            R.string.sample_label,
            R.string.sample_poster,
            R.string.sample_photo,
            R.string.sample_dial,
            R.string.sample_curve,
            R.string.sample_levels,
            R.string.sample_night,
            R.string.sample_week,
            R.string.sample_hours,
            R.string.sample_next,
            R.string.sample_quarters,
            R.string.sample_playing,
            R.string.sample_headlines,
            R.string.sample_ticker,
            R.string.sample_coin,
            R.string.sample_sunday,
            R.string.sample_pollen,
            R.string.sample_world,
            R.string.sample_morning,
            R.string.sample_frontpage,
            R.string.sample_outside,
            R.string.sample_wallboard,
            R.string.sample_state,
    };

    @StringRes
    private static final int[] NOTES = {
            R.string.sample_weather_note,
            R.string.sample_forecast_note,
            R.string.sample_rain_note,
            R.string.sample_clock_note,
            R.string.sample_today_note,
            R.string.sample_agenda_note,
            R.string.sample_notes_note,
            R.string.sample_readings_note,
            R.string.sample_status_note,
            R.string.sample_doorplate_note,
            R.string.sample_label_note,
            R.string.sample_poster_note,
            R.string.sample_photo_note,
            R.string.sample_dial_note,
            R.string.sample_curve_note,
            R.string.sample_levels_note,
            R.string.sample_night_note,
            R.string.sample_week_note,
            R.string.sample_hours_note,
            R.string.sample_next_note,
            R.string.sample_quarters_note,
            R.string.sample_playing_note,
            R.string.sample_headlines_note,
            R.string.sample_ticker_note,
            R.string.sample_coin_note,
            R.string.sample_sunday_note,
            R.string.sample_pollen_note,
            R.string.sample_world_note,
            R.string.sample_morning_note,
            R.string.sample_frontpage_note,
            R.string.sample_outside_note,
            R.string.sample_wallboard_note,
            R.string.sample_state_note,
    };

    private DesignSamples() {
    }

    /** How many the app brings with it, which is what the empty screen offers to put there. */
    public static int count() {
        return IDS.length;
    }

    /** Whether any of them is still waiting to be written. */
    public static boolean anythingToOffer(final Context context) {
        final Set<String> offered = offered();
        for (final String id : IDS) {
            if (!offered.contains(id)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Writes out whichever samples this phone has not been offered yet.
     *
     * @return how many were written
     */
    public static int install(final Context context) {
        final Set<String> offered = offered();
        final Set<String> now = new LinkedHashSet<>(offered);
        int written = 0;
        for (int i = 0; i < IDS.length; i++) {
            final String id = IDS[i];
            if (offered.contains(id)) {
                continue;
            }
            // Noted as offered either way. A sample that cannot be read is a sample that is
            // broken in this build, and trying it again on every start would only mean the
            // same warning in the log for ever.
            now.add(id);
            final DesignSpec design = read(context, id);
            if (design == null) {
                continue;
            }
            design.id = id;
            design.name = context.getString(NAMES[i]);
            design.note = context.getString(NOTES[i]);
            DesignStore.save(context, design);
            written++;
        }
        if (!now.equals(offered)) {
            App.getPrefs().edit().putStringSet(KEY, now).apply();
        }
        if (written > 0) {
            LOG.info("put {} of the app's own designs on the shelf", written);
        }
        return written;
    }

    /**
     * Offers all of them again, which is what somebody who has cleared the shelf and wants it
     * back is asking for. A sample that is still there is written over, so this also puts a
     * sample somebody has pulled apart back the way it came.
     */
    public static int installAgain(final Context context) {
        App.getPrefs().edit().remove(KEY).apply();
        return install(context);
    }

    @Nullable
    private static DesignSpec read(final Context context, final String id) {
        try (InputStream in = context.getAssets().open(FOLDER + "/" + id + ".json")) {
            final byte[] raw = Files.readAll(in, MOST_BYTES);
            if (raw == null) {
                return null;
            }
            return DesignSpec.fromJson(new String(raw, StandardCharsets.UTF_8));
        } catch (final Exception e) {
            LOG.warn("could not read the sample design {}", id, e);
            return null;
        }
    }

    private static Set<String> offered() {
        final SharedPreferences prefs = App.getPrefs();
        final Set<String> stored = prefs.getStringSet(KEY, null);
        return stored == null ? new HashSet<>() : new HashSet<>(stored);
    }
}
