package de.atc1441.oepllink.oepl;

/**
 * What the tag broadcasts without being asked:
 * version, hardware type, firmware, capabilities, battery, temperature and a counter.
 * <p>
 * Newer firmware adds what the panel is showing and why the display last woke, behind the
 * eleven bytes above and without touching the version byte - a receiver that knows only
 * those eleven reads them as it always did and ignores the rest, while one that knows these
 * finds them because the block is longer. So the length is what decides here, field by
 * field: the two were added one after the other, and a display may carry either.
 */
public class Advertisement {
    public static final int CAPABILITY_COMPRESSION = 0x02;
    /** The display says it broadcasts what it is showing and why it woke. */
    public static final int CAPABILITY_EXTENDED = 0x0200;

    public int version = -1;
    public int hardwareType = -1;
    public int firmwareVersion = -1;
    public int capabilities;
    public int batteryMillivolts = CardRenderer.NO_VALUE;
    public int temperature = CardRenderer.NO_VALUE;
    /** Signal strength of the advertisement we heard, in dBm; 0 when unknown. */
    public int rssi;
    public int counter = -1;
    /** The display's summary of the picture on the panel, or -1 when it does not say. */
    public int imageCrc = -1;
    /** Why it last woke and how often, as the one byte it is broadcast in, or -1. */
    public int wakeByte = -1;

    public boolean supportsCompression() {
        return (capabilities & CAPABILITY_COMPRESSION) != 0;
    }

    /** Whether this display says what it is showing at all. */
    public boolean saysWhatItShows() {
        return imageCrc >= 0;
    }

    /** Whether what it shows is the picture that was sent with the given dataVer. */
    public boolean shows(final long dataVersion) {
        return imageCrc >= 0 && dataVersion != 0
                && imageCrc == OEPLProtocol.imageCrc(dataVersion);
    }

    /** Whether the panel is showing a screen the display drew itself. */
    public boolean showsItsOwnScreen() {
        return imageCrc == OEPLProtocol.IMAGE_CRC_OWN_SCREEN;
    }

    /** Why it last woke, one of {@code OEPLProtocol.WOKE_*}, or -1 when it does not say. */
    public int wakeReason() {
        return wakeByte < 0 ? -1 : wakeByte & 0x0f;
    }

    /**
     * How many such events it has had since the last time one was dealt with. It is the
     * counter that makes the reason usable: the reason alone is a state that stays put, so
     * without it one tap cannot be told from the same tap still being reported.
     */
    public int wakeEvents() {
        return wakeByte < 0 ? -1 : (wakeByte >> 4) & 0x0f;
    }

    /** Whether it says it has started over, and so cannot still be showing our picture. */
    public boolean wokeFromRestart() {
        return wakeByte >= 0 && OEPLProtocol.wokeFromRestart(wakeReason());
    }

    public static Advertisement parse(final byte[] raw) {
        if (raw == null || raw.length < 11) {
            return null;
        }
        final Advertisement a = new Advertisement();
        a.version = raw[0] & 0xff;
        a.hardwareType = u16(raw, 1);
        a.firmwareVersion = u16(raw, 3);
        a.capabilities = u16(raw, 5);
        a.batteryMillivolts = u16(raw, 7);
        a.temperature = raw[9]; // signed, degrees celsius
        a.counter = raw[10] & 0xff;
        if (raw.length >= 13) {
            a.imageCrc = u16(raw, 11);
        }
        if (raw.length >= 14) {
            a.wakeByte = raw[13] & 0xff;
        }
        return a;
    }

    private static int u16(final byte[] b, final int at) {
        return (b[at] & 0xff) | ((b[at + 1] & 0xff) << 8);
    }
}
