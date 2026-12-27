package de.atc1441.oepllink.core;

import java.util.zip.CRC32;

/** The CRC32 a picture is identified by, which is what makes an unchanged picture skippable. */
public final class CheckSums {
    private CheckSums() {
    }

    public static int getCRC32(final byte[] data) {
        final CRC32 crc = new CRC32();
        crc.update(data);
        return (int) crc.getValue();
    }

    public static long getCRC(final byte[] data) {
        final CRC32 crc = new CRC32();
        crc.update(data);
        return crc.getValue();
    }
}
