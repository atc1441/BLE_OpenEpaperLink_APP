package de.atc1441.oepllink.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Intent;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import de.atc1441.oepllink.ui.MainActivity;

/**
 * Where a tap on the "there is a newer build" notification ends up.
 * <p>
 * It used to end up on the release page in a browser, which is the one place the app cannot
 * help from: the person has to find the right file among the release's assets, let the browser
 * download it, and then answer the installer's questions without the app ever having been
 * involved. Since the app can fetch and hand over the file itself, the tap belongs in the app.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class UpdateTapTest {

    private Intent tap() {
        return UpdateCheck.tapIntent(ApplicationProvider.getApplicationContext());
    }

    @Test
    public void theTapOpensTheApp() {
        final ComponentName target = tap().getComponent();
        assertNotNull(target);
        assertEquals(MainActivity.class.getName(), target.getClassName());
    }

    @Test
    public void theTapIsNotSentToABrowser() {
        // The old behaviour: ACTION_VIEW on https://github.com/..., which left the app out of it
        assertNull(tap().getAction());
        assertNull(tap().getData());
    }

    @Test
    public void theAppIsToldWhyItWasOpened() {
        assertTrue(tap().getBooleanExtra(MainActivity.EXTRA_SHOW_UPDATE, false));
    }

    /**
     * The mark has to survive the ongoing notification being rebuilt, which happens every few
     * minutes. Two pending intents that point at the same screen are the same object when they
     * carry the same request code - extras are not part of what tells them apart - and the one
     * built later then overwrites the other's extras. Sharing a code with the ongoing
     * notification stripped the mark off the tap, which opened an ordinary list instead.
     */
    @Test
    public void theTapHasItsOwnRequestCode() {
        assertNotEquals(OeplService.OPEN_REQUEST, UpdateCheck.TAP_REQUEST);
        assertNotEquals(OeplService.UPDATE_ALL_REQUEST, UpdateCheck.TAP_REQUEST);
    }

    @Test
    public void theOfferComesToTheFrontOfWhateverIsOpen() {
        final int flags = tap().getFlags();
        assertTrue((flags & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
        assertTrue((flags & Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0);
    }
}
