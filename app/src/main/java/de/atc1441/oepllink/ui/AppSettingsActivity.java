package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.AppPrefs;
import de.atc1441.oepllink.net.ApClient;
import de.atc1441.oepllink.net.ApTransport;
import de.atc1441.oepllink.core.Permissions;
import de.atc1441.oepllink.service.NotificationBridge;
import de.atc1441.oepllink.service.OeplService;

/**
 * The settings that belong to the app rather than to one display.
 * <p>
 * Deliberately short: almost everything about what a panel shows is a property of that panel and
 * lives in its own settings. What is here is what cannot be - the unit temperatures are drawn in,
 * whether the app keeps itself alive in the background, and whether it is allowed to read the
 * phone's notifications at all.
 */
public class AppSettingsActivity extends BaseActivity {

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_fragment_host);
        setTitle(R.string.app_settings_title);
        if (state == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragment_host, new Fragment())
                    .commit();
        }
    }

    /** The preferences themselves. */
    public static class Fragment extends PreferenceFragmentCompat
            implements SharedPreferences.OnSharedPreferenceChangeListener {

        @Override
        public void onCreatePreferences(@Nullable final Bundle state,
                                        @Nullable final String rootKey) {
            setPreferencesFromResource(R.xml.app_settings, rootKey);

            final Preference health = findPreference("pref_app_health");
            if (health != null) {
                health.setOnPreferenceClickListener(p -> {
                    startActivity(new Intent(requireContext(), HealthActivity.class));
                    return true;
                });
            }
            final Preference check = findPreference("pref_app_ap_check");
            if (check != null) {
                check.setOnPreferenceClickListener(p -> {
                    askTheAccessPoint(check);
                    return true;
                });
            }

            final Preference notifications = findPreference(AppPrefs.PREF_READ_NOTIFICATIONS);
            if (notifications != null) {
                notifications.setOnPreferenceChangeListener((p, value) -> {
                    if (Boolean.TRUE.equals(value)
                            && !NotificationBridge.isGranted(requireContext())) {
                        // there is no permission to request for this one: Android only offers
                        // the list, and the app has to be ticked there by hand
                        Permissions.openNotificationAccess(requireContext());
                    }
                    return true;
                });
            }
        }

        /**
         * Says what is at the address that was typed in, on the line underneath it.
         * <p>
         * There is no other way to find out whether it was typed correctly: an address that is
         * wrong by one character behaves exactly like an access point that is switched off,
         * and the first a display would otherwise know of it is an update that never arrives.
         */
        private void askTheAccessPoint(final Preference row) {
            final ApClient client = ApTransport.client();
            if (!client.configured()) {
                row.setSummary(getString(R.string.ap_none));
                return;
            }
            row.setSummary(getString(R.string.ap_checking));
            final android.os.Handler handler = new android.os.Handler(
                    android.os.Looper.getMainLooper());
            final Thread thread = new Thread(() -> {
                final ApClient.Info info = client.info();
                final int tags = info == null ? 0 : client.tags().size();
                handler.post(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    row.setSummary(info == null
                            ? getString(R.string.ap_unreachable, client.base())
                            : getString(R.string.ap_found,
                                    info.alias.isEmpty() ? client.base() : info.alias,
                                    info.version, tags));
                });
            }, "oepl-ap-check");
            thread.setDaemon(true);
            thread.start();
        }

        @Override
        public void onResume() {
            super.onResume();
            getPreferenceManager().getSharedPreferences()
                    .registerOnSharedPreferenceChangeListener(this);
        }

        @Override
        public void onPause() {
            getPreferenceManager().getSharedPreferences()
                    .unregisterOnSharedPreferenceChangeListener(this);
            super.onPause();
        }

        @Override
        public void onSharedPreferenceChanged(final SharedPreferences prefs, final String key) {
            if (AppPrefs.PREF_BACKGROUND_SERVICE.equals(key)) {
                if (AppPrefs.backgroundService()) {
                    OeplService.start(requireContext());
                } else {
                    OeplService.stop(requireContext());
                }
            }
            if (AppPrefs.PREF_THEME.equals(key)) {
                requireActivity().recreate();
            }
        }
    }
}
