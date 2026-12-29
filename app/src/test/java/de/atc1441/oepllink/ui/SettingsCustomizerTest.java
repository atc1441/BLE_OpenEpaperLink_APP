package de.atc1441.oepllink.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.Context;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The display settings threw the app out every time a display was showing one of the app's own
 * designs. A list that was told in the layout to say which entry it is on refuses to be given a
 * summary - {@code IllegalStateException: Preference already has a SummaryProvider set} - and a
 * design is not one of its entries, so the app had to write that line itself.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SettingsCustomizerTest {

    private ListPreference listThatSpeaksForItself() {
        final Context context = ApplicationProvider.getApplicationContext();
        final ListPreference list = new ListPreference(context);
        list.setKey("pref_oepl_weather_content");
        list.setEntries(new CharSequence[]{"Weather", "Calendar"});
        list.setEntryValues(new CharSequence[]{"oepl_4", "oepl_12"});
        list.setValue("oepl_4");
        // What app:useSimpleSummaryProvider="true" in the layout comes down to.
        list.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
        return list;
    }

    @Test
    public void suchAListStillTakesOurOwnText() {
        final ListPreference list = listThatSpeaksForItself();
        assertNotNull(list.getSummaryProvider());
        SettingsCustomizer.ownSummary(list, "Hamburg week");
        assertEquals("Hamburg week", list.getSummary());
        assertNull(list.getSummaryProvider());
    }

    @Test
    public void andGetsItsOwnVoiceBackWhenTheDesignIsGone() {
        final ListPreference list = listThatSpeaksForItself();
        SettingsCustomizer.ownSummary(list, "Hamburg week");
        SettingsCustomizer.listSummary(list);
        assertNotNull(list.getSummaryProvider());
        // Which entry it is on, not the design it used to show.
        assertEquals("Weather", list.getSummary());
    }

    @Test
    public void aPlainPreferenceIsUntouchedByAnyOfThis() {
        final Preference plain = new Preference(ApplicationProvider.getApplicationContext());
        SettingsCustomizer.ownSummary(plain, "every 30 min");
        assertEquals("every 30 min", plain.getSummary());
        SettingsCustomizer.listSummary(plain);
        assertNull(plain.getSummaryProvider());
        assertEquals("every 30 min", plain.getSummary());
    }

    @Test
    public void theSameTextTwiceIsStillFine() {
        final ListPreference list = listThatSpeaksForItself();
        SettingsCustomizer.ownSummary(list, "Hamburg week");
        SettingsCustomizer.ownSummary(list, "Hamburg week");
        SettingsCustomizer.ownSummary(list, "Night sky");
        assertEquals("Night sky", list.getSummary());
    }
}
