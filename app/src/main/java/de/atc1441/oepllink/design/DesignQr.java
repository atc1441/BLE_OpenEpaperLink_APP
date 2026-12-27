package de.atc1441.oepllink.design;

import androidx.annotation.Nullable;

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;
import com.google.zxing.qrcode.encoder.QRCode;

import java.util.EnumMap;
import java.util.Map;

import com.google.zxing.EncodeHintType;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * A QR code as a grid of modules, without a margin.
 * <p>
 * The modules rather than a bitmap, because a design places the code in a box of its own and
 * the only way a code survives a two colour panel is to be drawn in whole pixels per module -
 * a scaled bitmap leaves every edge grey and the quantiser then decides what the code says.
 */
final class DesignQr {
    private static final Logger LOG = LoggerFactory.getLogger(DesignQr.class);

    private DesignQr() {
    }

    @Nullable
    static boolean[][] encode(final String content) {
        try {
            final Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            final QRCode code = Encoder.encode(content, ErrorCorrectionLevel.M, hints);
            final ByteMatrix matrix = code.getMatrix();
            if (matrix == null) {
                return null;
            }
            final boolean[][] bits = new boolean[matrix.getHeight()][matrix.getWidth()];
            for (int y = 0; y < matrix.getHeight(); y++) {
                for (int x = 0; x < matrix.getWidth(); x++) {
                    bits[y][x] = matrix.get(x, y) == 1;
                }
            }
            return bits;
        } catch (final Exception e) {
            LOG.warn("could not encode a QR code", e);
            return null;
        }
    }
}
