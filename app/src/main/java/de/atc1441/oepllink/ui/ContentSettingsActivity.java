package de.atc1441.oepllink.ui;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.MultiSelectListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.oepl.ContentSources;
import de.atc1441.oepllink.oepl.MarketsClient;
import de.atc1441.oepllink.oepl.PollenClient;
import de.atc1441.oepllink.oepl.PollsClient;
import de.atc1441.oepllink.oepl.card.OeplRssClient;

/**
 * Content: the things a panel shows that are not about that panel.
 * <p>
 * The headlines, the prices, the polls and the pollen are set here once and every design on
 * every display draws on them. That is what makes a design worth sending to somebody else - it
 * asks for "the first headline" rather than for one particular newspaper - and it is what keeps
 * a watch list from having to be typed into six panels in turn.
 * <p>
 * Every section ends in a button that fetches the thing once and says what came back. A feed
 * that has moved and a symbol with a letter missing both look exactly like a working setting
 * until a panel on a wall comes out half empty, and the panel is the worst place to find out.
 */
public class ContentSettingsActivity extends BaseActivity {

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_fragment_host);
        setTitle(R.string.content_title);
        if (state == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragment_host, new Fragment())
                    .commit();
        }
    }

    /** The preferences themselves. */
    public static class Fragment extends PreferenceFragmentCompat
            implements SharedPreferences.OnSharedPreferenceChangeListener {

        /** One thread for the four buttons, so two taps cannot race each other. */
        private final java.util.concurrent.ExecutorService asking =
                Executors.newSingleThreadExecutor(runnable -> {
                    final Thread thread = new Thread(runnable, "oepl-content-test");
                    thread.setDaemon(true);
                    return thread;
                });
        private final Handler onScreen = new Handler(Looper.getMainLooper());

        @Override
        public void onCreatePreferences(@Nullable final Bundle state,
                                        @Nullable final String rootKey) {
            setPreferencesFromResource(R.xml.content_settings, rootKey);

            // Picking from a list writes into the field under it rather than being read on its
            // own. One place a thing is kept, and the list is a way of filling it in: that way
            // somebody who then edits the address by hand does not end up with a screen that
            // says one thing and a panel that shows another.
            fills(ContentSources.PREF_NEWS_PICK, ContentSources.PREF_NEWS_URL);
            fills(ContentSources.PREF_MARKET_PICK, ContentSources.PREF_MARKET_SYMBOLS);
            // Nothing has been typed in yet, so the field is empty while the app is quietly
            // using the one it ships with. Opening it on an empty line invites retyping a
            // feed address by hand; opening it on the address in use invites editing it.
            startsOn(ContentSources.PREF_NEWS_URL, ContentSources::newsUrl);
            startsOn(ContentSources.PREF_MARKET_SYMBOLS, ContentSources::marketSymbols);

            asks("pref_content_news_test", () -> {
                OeplRssClient.invalidate();
                OeplRssClient.refreshIfStale(ContentSources.newsUrl());
                final List<OeplRssClient.Item> got = OeplRssClient.cached();
                return got.isEmpty() ? null : getString(R.string.content_news_got,
                        got.size(), got.get(0).title);
            });
            asks("pref_content_market_test", () -> {
                MarketsClient.invalidate();
                MarketsClient.refreshIfStale(ContentSources.marketSymbols());
                final List<MarketsClient.Quote> got = MarketsClient.cached();
                return got.isEmpty() ? null : getString(R.string.content_market_got,
                        got.size(), got.get(0).label,
                        got.get(0).price() + " " + got.get(0).percent());
            });
            asks("pref_content_poll_test", () -> {
                PollsClient.invalidate();
                PollsClient.refreshIfStale(ContentSources.pollParliament());
                final PollsClient.Poll poll = PollsClient.cached();
                if (poll == null) {
                    return null;
                }
                final StringBuilder said = new StringBuilder();
                for (int i = 0; i < Math.min(4, poll.shares.size()); i++) {
                    if (said.length() > 0) {
                        said.append(", ");
                    }
                    said.append(poll.shares.get(i).party).append(' ')
                            .append(poll.shares.get(i).percent());
                }
                return getString(R.string.content_poll_got, poll.institute, poll.date, said);
            });
            asks("pref_content_pollen_test", () -> {
                PollenClient.invalidate();
                if (!PollenClient.refreshIfStale(ContentSources.pollenPlace(somePanel()))) {
                    return null;
                }
                final PollenClient.Pollen pollen = PollenClient.cached();
                if (pollen == null) {
                    return null;
                }
                final String worst = pollen.worst();
                return getString(R.string.content_pollen_got,
                        pollen.place.isEmpty() ? ContentSources.pollenPlace(somePanel())
                                : pollen.place,
                        worst.isEmpty() ? getString(R.string.content_pollen_quiet)
                                : ContentSources.allergenName(requireContext(), worst) + " "
                                        + PollenClient.bandName(requireContext(),
                                                pollen.worstBand()));
            });
            sayWhatIsSet();
        }

        /**
         * The place a pollen count falls back to when none is set here: the first display's
         * own, because every panel in a flat hangs in the same town.
         */
        @Nullable
        private SharedPreferences somePanel() {
            for (final de.atc1441.oepllink.core.OeplDisplay display
                    : de.atc1441.oepllink.core.Displays.all()) {
                final SharedPreferences prefs =
                        de.atc1441.oepllink.core.App.getDeviceSpecificSharedPrefs(
                                display.getAddress());
                if (!de.atc1441.oepllink.oepl.OEPLPrefs.weatherLocation(prefs).isEmpty()) {
                    return prefs;
                }
            }
            return null;
        }

        /**
         * Fills an empty field's dialog with the value the app is using anyway, without
         * writing it down: a change is still a change, and leaving it alone leaves it alone.
         */
        private void startsOn(final String key, final java.util.concurrent.Callable<String> in
                              ) {
            final Preference field = findPreference(key);
            if (!(field instanceof EditTextPreference)) {
                return;
            }
            ((EditTextPreference) field).setOnBindEditTextListener(edit -> {
                if (edit.getText().length() > 0) {
                    return;
                }
                try {
                    edit.setText(in.call());
                } catch (final Exception ignored) {
                    return;
                }
                edit.setSelection(edit.getText().length());
            });
        }

        /** Wires a list of ready-made answers to the field that holds the answer. */
        private void fills(final String listKey, final String fieldKey) {
            final Preference list = findPreference(listKey);
            final Preference field = findPreference(fieldKey);
            if (!(list instanceof ListPreference) || !(field instanceof EditTextPreference)) {
                return;
            }
            list.setOnPreferenceChangeListener((p, value) -> {
                final String picked = value == null ? "" : String.valueOf(value);
                if (!picked.isEmpty()) {
                    ((EditTextPreference) field).setText(picked);
                }
                onScreen.post(this::sayWhatIsSet);
                return true;
            });
        }

        /** Wires one of the buttons that fetches a source once and says what came back. */
        private void asks(final String key, final Question question) {
            final Preference button = findPreference(key);
            if (button == null) {
                return;
            }
            button.setOnPreferenceClickListener(p -> {
                SettingsCustomizer.ownSummary(button, getString(R.string.content_working));
                asking.submit(() -> {
                    String answer;
                    try {
                        answer = question.ask();
                    } catch (final Exception e) {
                        answer = null;
                    }
                    final String said = answer;
                    onScreen.post(() -> {
                        if (!isAdded()) {
                            return;
                        }
                        SettingsCustomizer.ownSummary(button, said == null
                                ? getString(R.string.content_nothing) : said);
                    });
                });
                return true;
            });
        }

        /** What one of the buttons asks, off the main thread; null when nothing came back. */
        private interface Question {
            @Nullable
            String ask() throws Exception;
        }

        /**
         * The lines under the settings that hold a list or an address, which the preference
         * framework does not write for itself.
         */
        private void sayWhatIsSet() {
            final Preference newsPick = findPreference(ContentSources.PREF_NEWS_PICK);
            if (newsPick != null) {
                SettingsCustomizer.ownSummary(newsPick, named(R.array.content_news_feeds,
                        R.array.content_news_feeds_values, ContentSources.newsUrl(),
                        R.string.content_news_pick_own));
            }
            final Preference newsUrl = findPreference(ContentSources.PREF_NEWS_URL);
            if (newsUrl != null) {
                final String own = ContentSources.newsUrl();
                SettingsCustomizer.ownSummary(newsUrl, own.isEmpty()
                        ? getString(R.string.content_news_url_summary) : own);
            }
            final Preference basket = findPreference(ContentSources.PREF_MARKET_PICK);
            if (basket != null) {
                SettingsCustomizer.ownSummary(basket, named(R.array.content_market_baskets,
                        R.array.content_market_baskets_values, ContentSources.marketSymbols(),
                        R.string.content_market_pick_own));
            }
            final Preference symbols = findPreference(ContentSources.PREF_MARKET_SYMBOLS);
            if (symbols != null) {
                final List<MarketsClient.Spec> specs =
                        MarketsClient.parseSymbols(ContentSources.marketSymbols());
                final StringBuilder said = new StringBuilder();
                for (final MarketsClient.Spec spec : specs) {
                    if (said.length() > 0) {
                        said.append(", ");
                    }
                    said.append(spec.label == null ? spec.symbol : spec.label);
                }
                SettingsCustomizer.ownSummary(symbols, said.length() == 0
                        ? getString(R.string.content_not_set) : said);
            }
            final Preference allergies = findPreference(ContentSources.PREF_ALLERGIES);
            if (allergies instanceof MultiSelectListPreference) {
                final List<String> names = new ArrayList<>();
                for (final String one : ContentSources.allergies()) {
                    names.add(ContentSources.allergenName(requireContext(), one));
                }
                SettingsCustomizer.ownSummary(allergies, android.text.TextUtils.join(", ",
                        names));
            }
            final Preference place = findPreference(ContentSources.PREF_POLLEN_PLACE);
            if (place != null) {
                final String own = ContentSources.pollenPlace(somePanel());
                SettingsCustomizer.ownSummary(place, own.isEmpty()
                        ? getString(R.string.content_pollen_place_summary) : own);
            }
        }

        /** Which entry of a list this value is, by name, or the value itself when it is none. */
        private CharSequence named(final int entries, final int values, final String value,
                                   final int own) {
            final String[] names = getResources().getStringArray(entries);
            final String[] all = getResources().getStringArray(values);
            for (int i = 0; i < all.length && i < names.length; i++) {
                if (!all[i].isEmpty() && all[i].equals(value)) {
                    return names[i];
                }
            }
            return value.isEmpty() ? getString(R.string.content_not_set) : getString(own);
        }

        @Override
        public void onResume() {
            super.onResume();
            final SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
            if (prefs != null) {
                prefs.registerOnSharedPreferenceChangeListener(this);
            }
            sayWhatIsSet();
        }

        @Override
        public void onPause() {
            final SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
            if (prefs != null) {
                prefs.unregisterOnSharedPreferenceChangeListener(this);
            }
            super.onPause();
        }

        @Override
        public void onSharedPreferenceChanged(final SharedPreferences prefs, final String key) {
            // a source that was changed has to be asked again rather than answered from the
            // copy of the old one
            if (ContentSources.PREF_NEWS_URL.equals(key)) {
                OeplRssClient.invalidate();
            } else if (ContentSources.PREF_MARKET_SYMBOLS.equals(key)) {
                MarketsClient.invalidate();
            } else if (ContentSources.PREF_POLL_PARLIAMENT.equals(key)) {
                PollsClient.invalidate();
            } else if (ContentSources.PREF_POLLEN_PLACE.equals(key)) {
                PollenClient.invalidate();
            }
            sayWhatIsSet();
        }
    }
}
