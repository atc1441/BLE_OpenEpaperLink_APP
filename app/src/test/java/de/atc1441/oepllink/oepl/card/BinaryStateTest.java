package de.atc1441.oepllink.oepl.card;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Method;

import de.atc1441.oepllink.oepl.HomeAssistantClient;

/**
 * What a binary sensor's state says on the panel.
 * <p>
 * The thing worth a test here is one fact about Home Assistant that is easy to get wrong and
 * invisible until a real instance is on the other end: a binary sensor is <b>always</b> on or
 * off, whatever it is sensing. It never answers "open". Only its device class says what the
 * on means, and without that step a door standing open reads "on".
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class BinaryStateTest {

    private static String words(final String state, final String deviceClass) throws Exception {
        final Context context = ApplicationProvider.getApplicationContext();
        final HomeAssistantClient.Entity entity = new HomeAssistantClient.Entity(
                "binary_sensor.x", "X", state, "", deviceClass);
        final Method method = OeplReadings.class.getDeclaredMethod("stateText",
                Context.class, HomeAssistantClient.Entity.class);
        method.setAccessible(true);
        return (String) method.invoke(null, context, entity);
    }

    private static boolean alarming(final String state, final String deviceClass)
            throws Exception {
        final HomeAssistantClient.Entity entity = new HomeAssistantClient.Entity(
                "binary_sensor.x", "X", state, "", deviceClass);
        final Method method =
                OeplReadings.class.getDeclaredMethod("isAlarming",
                        HomeAssistantClient.Entity.class);
        method.setAccessible(true);
        return (Boolean) method.invoke(null, entity);
    }

    @Test
    public void aDoorIsOpenOrClosed() throws Exception {
        assertEquals("open", words("on", "door"));
        assertEquals("closed", words("off", "door"));
        assertEquals("open", words("on", "window"));
        assertEquals("open", words("on", "garage_door"));
    }

    @Test
    public void aLockIsLockedOrNot() throws Exception {
        assertEquals("unlocked", words("on", "lock"));
        assertEquals("locked", words("off", "lock"));
    }

    @Test
    public void theRestOfTheVocabulary() throws Exception {
        assertEquals("wet", words("on", "moisture"));
        assertEquals("detected", words("on", "motion"));
        assertEquals("alarm", words("on", "smoke"));
        assertEquals("low", words("on", "battery"));
        assertEquals("ok", words("off", "problem"));
    }

    @Test
    public void aPlugIsStillJustOnAndOff() throws Exception {
        assertEquals("on", words("on", ""));
        assertEquals("off", words("off", "plug"));
        assertEquals("on", words("on", "running"));
    }

    @Test
    public void whatIsWorthTheSecondColour() throws Exception {
        assertTrue("an open door is the whole point of the accent", alarming("on", "door"));
        assertTrue(alarming("on", "moisture"));
        assertTrue(alarming("on", "smoke"));
        assertTrue(alarming("on", "lock"));
        assertFalse("a lamp being on is not news", alarming("on", ""));
        assertFalse(alarming("off", "door"));
        // the words a lock or a cover reports directly, where some instances do use them
        assertTrue(alarming("open", ""));
        assertTrue(alarming("unlocked", ""));
    }

    @Test
    public void aMissingStateDrawsADash() throws Exception {
        assertEquals("-", words("unavailable", "door"));
        assertEquals("-", words("unknown", ""));
    }

    @Test
    public void thePickerSpeaksTheSameWords() {
        final Context context = ApplicationProvider.getApplicationContext();
        // the list you choose from and the card you end up with must not disagree about what
        // a door is doing
        assertEquals("open", OeplReadings.inWords(context, "on", "door"));
        assertEquals("closed", OeplReadings.inWords(context, "off", "door"));
        assertEquals("on", OeplReadings.inWords(context, "on", ""));
        assertEquals("21.4", OeplReadings.inWords(context, "21.4", "temperature"));
        assertEquals("-", OeplReadings.inWords(context, "unavailable", "door"));
    }
}
