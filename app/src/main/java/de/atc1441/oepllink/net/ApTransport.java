package de.atc1441.oepllink.net;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.AppPrefs;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.CardMaker;
import de.atc1441.oepllink.oepl.OEPLDisplayConfig;
import de.atc1441.oepllink.oepl.OEPLEventLog;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLStatusStore;
import de.atc1441.oepllink.oepl.OEPLTagTypes;

/**
 * Putting a card on a display that is reached through an access point rather than by radio.
 * <p>
 * A display added from an access point carries {@value #PREFIX} in front of its address, which
 * is both how it is told apart from one that is paired over Bluetooth and why the two can never
 * collide: a Bluetooth address is six bytes written with colons, and nothing that starts with
 * these three characters is one.
 * <p>
 * What happens here is deliberately short. There is no handshake, no block protocol and no
 * waiting for an acknowledgement, because none of that is ours any more - the access point owns
 * the radio link and will hand the picture over at the tag's next check-in, which may be a
 * minute away or an hour. A run that the access point accepted is therefore recorded as done,
 * and "done" here honestly means handed over, not displayed.
 */
public final class ApTransport {
    private static final Logger LOG = LoggerFactory.getLogger(ApTransport.class);

    /** What marks a display as living behind an access point. */
    public static final String PREFIX = "ap:";

    private ApTransport() {
    }

    public static boolean isAccessPoint(@Nullable final String address) {
        return address != null && address.startsWith(PREFIX);
    }

    /** The access point's own name for a tag, out of the address we keep it under. */
    public static String macOf(final String address) {
        return isAccessPoint(address) ? address.substring(PREFIX.length()) : address;
    }

    public static String addressOf(final String mac) {
        return PREFIX + mac.toUpperCase(java.util.Locale.ROOT);
    }

    public static ApClient client() {
        return new ApClient(AppPrefs.accessPointUrl());
    }

    /**
     * Draws this display's card and hands it to the access point.
     *
     * @return true when the access point took it
     */
    public static boolean push(final Context context, final OeplDisplay display,
                               final String reason) {
        final String address = display.getAddress();
        final String mac = macOf(address);
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        final ApClient client = client();
        if (!client.configured()) {
            LOG.info("no access point address set, cannot reach {}", address);
            OEPLEventLog.note(address, OEPLEventLog.HELD, "no access point address set");
            OEPLStatusStore.recordFailure(address, "no access point");
            return false;
        }

        final OEPLDisplayConfig panel = panelOf(prefs, client);
        if (panel == null) {
            LOG.warn("the size of {} is not known, so there is nothing to draw", address);
            OEPLEventLog.note(address, OEPLEventLog.HELD, "the panel size is not known");
            OEPLStatusStore.recordFailure(address, "unknown panel");
            return false;
        }

        final long started = System.currentTimeMillis();
        OEPLStatusStore.recordAttempt(address);
        OEPLEventLog.note(address, OEPLEventLog.LINK, "handing it to the access point");
        // No automatic turn here, only one that was asked for by hand. The picture goes out at
        // the size the access point publishes for this tag type, and the access point turns it
        // into the panel's buffer itself; turning it here as well would land it sideways.
        final int turn = Math.max(0, OEPLPrefs.rotation(prefs));
        final Bitmap card = CardMaker.render(context, display, prefs, panel, turn);
        CardMaker.flatten(card, prefs, panel);
        OEPLStatusStore.storePreview(context, address, card, 0);

        final ApClient.Result result = client.upload(mac, card);
        if (result.ok) {
            LOG.info("the access point took the card for {} ({})", address, reason);
            // the same mark the Bluetooth path sets when a panel takes a picture, so that the
            // list and the overview can say when this display was last given one without
            // caring which way it got there
            prefs.edit().putLong(OEPLPrefs.LAST_UPDATE_MILLIS, System.currentTimeMillis())
                    .apply();
            OEPLEventLog.note(address, OEPLEventLog.SENT,
                    "handed to the access point, ", panel.bufferWidth, "x", panel.bufferHeight);
            OEPLStatusStore.recordTransfer(address, card.getWidth() * card.getHeight(),
                    0, false, System.currentTimeMillis() - started,
                    OEPLPrefs.contentType(prefs));
            display.sendDeviceUpdateIntent(context);
            return true;
        }
        final String said = result.status == 409
                ? "the access point is busy"
                : (result.status > 0 ? "the access point said " + result.status
                : "the access point could not be reached");
        LOG.warn("{} for {}: {}", said, address, result.message);
        OEPLEventLog.note(address, OEPLEventLog.FAIL, said);
        OEPLStatusStore.recordFailure(address, said);
        // Both ways out say so. A display served over the network has no link whose coming and
        // going the list could follow, so without this the card in front of somebody keeps the
        // state it had when the screen was opened - including a mark for a silence that has
        // just ended, which is the one thing a mark must never do.
        display.sendDeviceUpdateIntent(context);
        return false;
    }

    /**
     * The panel behind this display, as the access point wants it drawn.
     * <p>
     * This is <b>not</b> the buffer geometry the Bluetooth path uses. The catalogue states a
     * panel the way it is read and how many quarter turns its buffer is away from that, and
     * for Bluetooth the turn is ours to make. Here it is not: the access point looks the same
     * tag type up and turns the picture into the buffer itself, so what it must be handed is
     * the panel as published - 296 by 128, not 128 by 296. Hand it the buffer instead and the
     * picture arrives turned twice, which is to say sideways and cropped.
     */
    @Nullable
    public static OEPLDisplayConfig panelOf(final SharedPreferences prefs,
                                            final ApClient client) {
        final int type = prefs.getInt(OEPLPrefs.DETECTED_HARDWARE_TYPE, -1);
        if (type < 0) {
            return null;
        }
        final OEPLTagTypes.TagType known = OEPLTagTypes.byHardwareType(type);
        if (known != null) {
            final OEPLDisplayConfig panel = new OEPLDisplayConfig();
            panel.hardwareType = type;
            panel.bufferWidth = known.width;
            panel.bufferHeight = known.height;
            panel.colors = Math.max(1, known.colorCount - 1);
            panel.blackInvert = true;
            panel.fromCatalogue = true;
            panel.valid = true;
            return panel;
        }
        final int[] told = client.panelOf(type);
        if (told != null) {
            final OEPLDisplayConfig panel = new OEPLDisplayConfig();
            panel.hardwareType = type;
            panel.bufferWidth = told[0];
            panel.bufferHeight = told[1];
            panel.colors = Math.max(1, told[2] - 1);
            panel.blackInvert = true;
            panel.fromCatalogue = true;
            panel.valid = true;
            return panel;
        }
        return null;
    }
}
