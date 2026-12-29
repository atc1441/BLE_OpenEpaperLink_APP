package de.atc1441.oepllink.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.pm.ApplicationInfo;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import de.atc1441.oepllink.design.DesignSpec;
import de.atc1441.oepllink.design.DesignStore;
import de.atc1441.oepllink.oepl.OEPLPrefs;

/**
 * The app's own backup, which is what replaced Android's.
 * <p>
 * Android's backup is switched off on purpose: it binds the running app as the agent that hands
 * its files over and then kills the process it bound, which took the open screens and a transfer
 * in progress with it and looked exactly like a crash. So the app carries its own, and what has
 * to hold is that a setup written out and read back is the same setup - the displays, the
 * per display settings with their types intact, and the designs - and that a file from outside
 * cannot talk the app into writing somewhere else.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class BackupTest {

    private static final String ONE = "AA:BB:CC:00:00:01";
    private static final String TWO = "AA:BB:CC:00:00:02";

    private Context context;

    @Before
    public void aSetupToSave() {
        context = App.getContext();
        App.getPrefs().edit().clear().apply();
        Displays.load(context);
        Displays.add(context, ONE, "Kitchen");
        Displays.add(context, TWO, "Hallway");
        App.getPrefs().edit().putBoolean(AppPrefs.PREF_FAHRENHEIT, true).apply();

        App.getDeviceSpecificSharedPrefs(ONE).edit()
                .putString(OEPLPrefs.PREF_CONTENT, "weather")
                .putInt("pref_oepl_test_number", 7)
                .putLong("pref_oepl_test_long", 1234567890123L)
                .putFloat("pref_oepl_test_float", 1.5f)
                .putBoolean("pref_oepl_test_flag", true)
                .apply();
    }

    @Test
    public void androidsOwnBackupIsOff() {
        // The whole reason this class exists: if this flag ever comes back, the backup does
        // too, and with it the kill that looked like a crash.
        assertEquals(0, context.getApplicationInfo().flags & ApplicationInfo.FLAG_ALLOW_BACKUP);
    }

    @Test
    public void whatIsWrittenSaysWhatItIs() throws Exception {
        final JSONObject json = new JSONObject(Backup.write(context));
        assertEquals(Backup.FORMAT, json.optString("format"));
        assertEquals(2, json.optInt("displays"));
        assertNotNull(json.optJSONObject("settings"));
    }

    @Test
    public void aSetupSurvivesBeingWrittenAndReadBack() {
        final String saved = Backup.write(context);

        // the phone it goes back onto knows nothing at all
        App.getPrefs().edit().clear().apply();
        App.forgetDeviceSpecificPrefs(ONE);
        App.forgetDeviceSpecificPrefs(TWO);
        Displays.load(context);
        assertEquals(0, Displays.count());

        final Backup.Result result = Backup.restore(context, saved);
        assertTrue(result.problem, result.ok);
        assertEquals(2, result.displays);
        assertEquals(2, Displays.count());
        assertNotNull(Displays.byAddress(ONE));
        assertEquals("Kitchen", Displays.byAddress(ONE).getName());
        assertTrue(AppPrefs.fahrenheit());

        // and the types come back as the types they were, not all as text
        assertEquals("weather",
                App.getDeviceSpecificSharedPrefs(ONE).getString(OEPLPrefs.PREF_CONTENT, ""));
        assertEquals(7,
                App.getDeviceSpecificSharedPrefs(ONE).getInt("pref_oepl_test_number", 0));
        assertEquals(1234567890123L,
                App.getDeviceSpecificSharedPrefs(ONE).getLong("pref_oepl_test_long", 0L));
        assertEquals(1.5f,
                App.getDeviceSpecificSharedPrefs(ONE).getFloat("pref_oepl_test_float", 0f),
                0.0001f);
        assertTrue(App.getDeviceSpecificSharedPrefs(ONE)
                .getBoolean("pref_oepl_test_flag", false));
    }

    @Test
    public void theDesignsTravelTooWhichAndroidsBackupNeverDid() {
        final DesignSpec design = new DesignSpec();
        design.id = "test_design";
        design.name = "Test design";
        final DesignSpec.Element element = new DesignSpec.Element();
        element.text = "hello";
        design.elements.add(element);
        DesignStore.save(context, design);

        final String saved = Backup.write(context);
        DesignStore.delete(context, "test_design");
        assertEquals(null, DesignStore.byId(context, "test_design"));

        final Backup.Result result = Backup.restore(context, saved);
        assertTrue(result.ok);
        assertTrue(result.designs > 0);
        final DesignSpec back = DesignStore.byId(context, "test_design");
        assertNotNull(back);
        assertEquals("Test design", back.name);
    }

    @Test
    public void anythingElseIsRefused() {
        assertFalse(Backup.restore(context, "not json at all").ok);
        assertFalse(Backup.restore(context, "{\"format\":\"oepl-design/1\"}").ok);
    }

    @Test
    public void aFileCannotNameAnySettingsItLikes() {
        // A backup arrives from outside the app. It says which settings file each block belongs
        // in, and a hand written one could name a file that is not the app's business at all.
        final String evil = "{\"format\":\"" + Backup.FORMAT + "\",\"settings\":{"
                + "\"../../shared_prefs/elsewhere\":{\"k\":{\"type\":\"string\",\"value\":\"x\"}},"
                + "\"something_else\":{\"k\":{\"type\":\"string\",\"value\":\"x\"}}}}";
        final Backup.Result result = Backup.restore(context, evil);
        assertTrue(result.ok);
        assertEquals(0, result.settings);
    }
}
