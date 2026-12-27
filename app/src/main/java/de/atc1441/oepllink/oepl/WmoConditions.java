package de.atc1441.oepllink.oepl;

import android.content.Context;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;

/**
 * What the sky is doing, in the user's language, from the WMO code Open-Meteo answers with.
 * <p>
 * The words are resources rather than literals because the line goes onto a panel in somebody's
 * hall: a hardcoded "light rain" would be English on a German wall. Codes the table does not
 * know fall back to nothing at all, which a card draws as an empty line rather than as a number.
 */
public final class WmoConditions {
    private WmoConditions() {
    }

    /** The resource for one code, or 0 when the table has no word for it. */
    public static int labelOf(final int wmo) {
        switch (wmo) {
            case 0: return R.string.wmo_clear;
            case 1: return R.string.wmo_mostly_clear;
            case 2: return R.string.wmo_partly_cloudy;
            case 3: return R.string.wmo_overcast;
            case 45: return R.string.wmo_fog;
            case 48: return R.string.wmo_rime_fog;
            case 51: return R.string.wmo_drizzle_light;
            case 53: return R.string.wmo_drizzle;
            case 55: return R.string.wmo_drizzle_heavy;
            case 56:
            case 57: return R.string.wmo_freezing_drizzle;
            case 61: return R.string.wmo_rain_light;
            case 63: return R.string.wmo_rain;
            case 65: return R.string.wmo_rain_heavy;
            case 66:
            case 67: return R.string.wmo_freezing_rain;
            case 71: return R.string.wmo_snow_light;
            case 73: return R.string.wmo_snow;
            case 75: return R.string.wmo_snow_heavy;
            case 77: return R.string.wmo_snow_grains;
            case 80: return R.string.wmo_showers_light;
            case 81: return R.string.wmo_showers;
            case 82: return R.string.wmo_showers_heavy;
            case 85: return R.string.wmo_snow_showers_light;
            case 86: return R.string.wmo_snow_showers;
            case 95: return R.string.wmo_thunderstorm;
            case 96:
            case 99: return R.string.wmo_thunderstorm_hail;
            default: return 0;
        }
    }

    /** The same, as the word itself; empty when nothing is known or no resources are around. */
    public static String describe(final int wmo) {
        final int label = labelOf(wmo);
        if (label == 0) {
            return "";
        }
        try {
            final Context context = App.getContext();
            if (context != null) {
                return context.getString(label);
            }
        } catch (final Throwable ignored) {
            // no resources, which is what a plain unit test looks like
        }
        return "";
    }
}
