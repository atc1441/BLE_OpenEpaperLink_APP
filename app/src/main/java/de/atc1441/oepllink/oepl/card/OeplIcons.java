package de.atc1441.oepllink.oepl.card;

/**
 * Picks pictograms out of the Weather Icons face, keyed by the WMO weather codes that Open-Meteo
 * answers with. An OpenEPaperLink access point draws from the same face and makes the same
 * choices, so a card drawn here carries the symbols a user of that system already knows.
 */
public final class OeplIcons {

    // Weather Icons code points, named after what they depict.
    private static final char SUN = '';
    private static final char SUN_HAZE = '';
    private static final char SUN_CLOUD = '';
    private static final char CLOUDS = '';
    private static final char FOG = '';
    private static final char DRIZZLE = '';
    private static final char SLEET = '';
    private static final char RAIN = '';
    private static final char HAIL = '';
    private static final char SNOW = '';
    private static final char SNOW_GRAINS = '';
    private static final char SNOW_SHOWER = '';
    private static final char THUNDER = '';
    private static final char THUNDER_HAIL = '';
    private static final char MOON = '';
    private static final char MOON_HAZE = '';
    private static final char MOON_CLOUD = '';

    public static final char UMBRELLA = '';
    public static final char SUNRISE = '';
    public static final char SUNSET = '';
    public static final char THERMOMETER = '';
    public static final char RAINDROP = '';
    public static final char WIND = '';
    /** The first of the 28 moon phase glyphs; add the moon's age in days. */
    private static final char MOON_PHASE_FIRST = '';

    /** Eight arrows, starting at "coming from the north". */
    private static final char[] WIND_FROM = {
            '', '', '', '', '', '', '', ''};

    /** Upper bounds of the Beaufort scale in metres per second. */
    private static final float[] BEAUFORT = {
            0.3f, 1.5f, 3.3f, 5.5f, 8f, 10.8f, 13.9f, 17.2f, 20.8f, 24.5f, 28.5f, 32.7f};

    private OeplIcons() {
    }

    /**
     * The symbols of this face that a written design may ask for by name.
     * <p>
     * The shapes in {@link OeplGlyphs} are the things a dashboard needs - a battery, a door, a
     * lamp. This is the other half: sun, cloud, rain and the rest, which already sit in the
     * face the weather cards set from. Naming them costs nothing and doubles what somebody
     * laying out a panel can reach for, and the names are the words rather than code points,
     * so a design file stays readable.
     */
    public static final String[] NAMED = {
            "sun", "moon", "cloud", "cloudy", "suncloud", "mooncloud", "haze", "fog",
            "drizzle", "rain", "sleet", "hail", "snow", "snowshower", "storm", "stormhail",
            "sunrise", "sunset", "thermometer", "raindrop", "wind", "umbrella"};

    /** One of {@link #NAMED} as the face draws it, or null when the name is not one of them. */
    public static String named(final String name) {
        if (name == null) {
            return null;
        }
        switch (name.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "sun": return String.valueOf(SUN);
            case "moon": return String.valueOf(MOON);
            case "cloud":
            case "cloudy": return String.valueOf(CLOUDS);
            case "suncloud": return String.valueOf(SUN_CLOUD);
            case "mooncloud": return String.valueOf(MOON_CLOUD);
            case "haze": return String.valueOf(SUN_HAZE);
            case "fog": return String.valueOf(FOG);
            case "drizzle": return String.valueOf(DRIZZLE);
            case "rain": return String.valueOf(RAIN);
            case "sleet": return String.valueOf(SLEET);
            case "hail": return String.valueOf(HAIL);
            case "snow": return String.valueOf(SNOW);
            case "snowshower": return String.valueOf(SNOW_SHOWER);
            case "storm": return String.valueOf(THUNDER);
            case "stormhail": return String.valueOf(THUNDER_HAIL);
            case "sunrise": return String.valueOf(SUNRISE);
            case "sunset": return String.valueOf(SUNSET);
            case "thermometer": return String.valueOf(THERMOMETER);
            case "raindrop": return String.valueOf(RAINDROP);
            case "wind": return String.valueOf(WIND);
            case "umbrella": return String.valueOf(UMBRELLA);
            default: return null;
        }
    }

    /** The moon as it stands tonight, by its age in days; see {@link #moonAge}. */
    public static String moonFor(final int phaseDegrees) {
        return moonPhase(moonAge(phaseDegrees));
    }

    /**
     * The pictogram for a WMO weather code.
     *
     * @param wmoCode as Open-Meteo reports it: 0 clear, 3 overcast, 45 fog, 61 rain, 95 storm...
     * @param night   the clear and lightly clouded skies get a moon instead of a sun
     */
    public static String weather(final int wmoCode, final boolean night) {
        if (night) {
            switch (wmoCode) {
                case 0:
                    return String.valueOf(MOON);
                case 1:
                    return String.valueOf(MOON_HAZE);
                case 2:
                    return String.valueOf(MOON_CLOUD);
                default:
                    break;
            }
        }
        final char glyph;
        switch (wmoCode) {
            case 0:
                glyph = SUN;
                break;
            case 1:
                glyph = SUN_HAZE;
                break;
            case 2:
                glyph = SUN_CLOUD;
                break;
            case 3:
                glyph = CLOUDS;
                break;
            case 45:
            case 48:
                glyph = FOG;
                break;
            case 51:
            case 53:
            case 55:
                glyph = DRIZZLE;
                break;
            case 56:
            case 57:
                glyph = SLEET;
                break;
            case 61:
            case 63:
            case 65:
                glyph = RAIN;
                break;
            case 66:
            case 67:
                glyph = HAIL;
                break;
            case 71:
            case 73:
            case 75:
                glyph = SNOW;
                break;
            case 77:
                glyph = SNOW_GRAINS;
                break;
            case 80:
            case 81:
            case 82:
                glyph = DRIZZLE;
                break;
            case 85:
            case 86:
                glyph = SNOW_SHOWER;
                break;
            case 96:
                glyph = THUNDER_HAIL;
                break;
            case 95:
            case 99:
                glyph = THUNDER;
                break;
            default:
                glyph = CLOUDS;
                break;
        }
        return String.valueOf(glyph);
    }

    /** True for the codes that deserve the accent colour: the heavy and the dangerous ones. */
    public static boolean isSevere(final int wmoCode) {
        switch (wmoCode) {
            case 55:
            case 65:
            case 75:
            case 82:
            case 86:
            case 95:
            case 96:
            case 99:
                return true;
            default:
                return false;
        }
    }

    /** Anything from drizzle upwards earns the little umbrella. */
    public static boolean isWet(final int wmoCode) {
        return wmoCode >= 51;
    }

    /** An arrow pointing the way the wind blows, from the direction it comes from. */
    public static String windDirection(final int degrees) {
        int index = ((degrees % 360) + 360) % 360;
        index = (index + 22) / 45;
        if (index >= WIND_FROM.length) {
            index = 0;
        }
        return String.valueOf(WIND_FROM[index]);
    }

    /** One of the 28 moon glyphs, by the moon's age in days. */
    public static String moonPhase(final int ageInDays) {
        final int age = Math.max(0, Math.min(27, ageInDays));
        return String.valueOf((char) (MOON_PHASE_FIRST + age));
    }

    /** The moon's age in days, from a phase angle in degrees. */
    public static int moonAge(final int phaseDegrees) {
        final int deg = ((phaseDegrees % 360) + 360) % 360;
        return (int) Math.round(deg / 360.0 * 27.0);
    }

    public static int beaufort(final float metresPerSecond) {
        int scale = 0;
        for (int i = 0; i < BEAUFORT.length; i++) {
            if (metresPerSecond >= BEAUFORT[i]) {
                scale = i + 1;
            }
        }
        return scale;
    }
}
