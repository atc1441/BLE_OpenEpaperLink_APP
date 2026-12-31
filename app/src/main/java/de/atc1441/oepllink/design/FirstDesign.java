package de.atc1441.oepllink.design;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.OEPLCardPreview;
import de.atc1441.oepllink.oepl.OEPLPrefs;

/**
 * What a display shows the first time, which is one of the designs on the shelf, drawn at
 * random.
 * <p>
 * A new display used to arrive showing the same weather card as every other one, and the only
 * way to find out that the app can do anything else was to go looking. A panel that comes up
 * with a different design each time says the opposite: here is a shelf, this is one off it,
 * and the one you get is worth changing. It is also the honest demonstration - a design drawn
 * with this display's own data on this display's own panel, rather than a picture in a list.
 * <p>
 * Random, but not blindly: a design that has an arrangement for this panel's shape comes first,
 * and of those the ones that can draw everything they show right now come first again. A
 * second display in the same flat therefore still gets a different design, but never one whose
 * subject is a calendar the app may not read - which would be a first impression of an empty
 * panel. See {@link DesignNeeds}.
 */
public final class FirstDesign {
    private static final Logger LOG = LoggerFactory.getLogger(FirstDesign.class);

    private static final Random DICE = new Random();

    private FirstDesign() {
    }

    /**
     * Gives a display that has never been told what to show one of the designs.
     * <p>
     * Only a display whose content was never set is touched, the same way a new display is
     * given the last place anybody picked - coming back to a display that was set to the
     * weather on purpose and finding a shelf label on it would be the app undoing a decision.
     *
     * @return the design it was given, or null when it already had one or there were none
     */
    @Nullable
    public static DesignSpec give(final Context context, final String address) {
        final SharedPreferences prefs = App.getDeviceSpecificSharedPrefs(address);
        if (prefs.contains(OEPLPrefs.PREF_CONTENT)) {
            return null;
        }
        final DesignSpec picked = pick(context, prefs);
        if (picked == null) {
            return null;
        }
        prefs.edit()
                .putString(OEPLPrefs.PREF_CONTENT, DesignStore.contentIdOf(picked))
                .apply();
        LOG.info("{} starts out showing {}", address, picked.id);
        return picked;
    }

    /** The design the dice came up with, over the shelf as it stands. */
    @Nullable
    private static DesignSpec pick(final Context context, final SharedPreferences prefs) {
        final List<DesignSpec> all = DesignStore.all(context);
        if (all.isEmpty()) {
            return null;
        }
        final int[] panel = OEPLCardPreview.panelSize(prefs);
        final boolean tall = panel[1] > panel[0];
        final List<DesignSpec> fits = new ArrayList<>();
        final List<DesignSpec> ready = new ArrayList<>();
        for (final DesignSpec design : all) {
            if (!design.has(tall)) {
                continue;
            }
            fits.add(design);
            if (DesignNeeds.missing(context, prefs, DesignNeeds.of(design)).isEmpty()) {
                ready.add(design);
            }
        }
        final List<DesignSpec> from = !ready.isEmpty() ? ready : (fits.isEmpty() ? all : fits);
        return from.get(DICE.nextInt(from.size()));
    }
}
