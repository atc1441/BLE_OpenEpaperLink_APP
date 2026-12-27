package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.AppPrefs;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.net.AppUpdates;
import de.atc1441.oepllink.service.UpdateCheck;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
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

            final Preference updates = findPreference("pref_app_check_now");
            if (updates != null) {
                sayWhenItLastLooked(updates);
                updates.setOnPreferenceClickListener(p -> {
                    lookNow(updates);
                    return true;
                });
            }
            final Preference updateSwitch = findPreference(AppPrefs.PREF_CHECK_FOR_UPDATES);
            if (updateSwitch != null) {
                updateSwitch.setOnPreferenceChangeListener((p, value) -> {
                    // the job is armed or dropped straight away, not at the next start
                    p.getSharedPreferences().edit()
                            .putBoolean(AppPrefs.PREF_CHECK_FOR_UPDATES,
                                    Boolean.TRUE.equals(value)).apply();
                    UpdateCheck.schedule(requireContext());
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
        /** Which version is installed, and when the release page was last asked. */
        private void sayWhenItLastLooked(final Preference entry) {
            final long last = AppUpdates.lastCheck();
            final String version = AppUpdates.installedVersion(requireContext());
            final String newest = AppUpdates.lastSeenVersion();
            if (last <= 0) {
                entry.setSummary(getString(R.string.pref_app_check_now_never, version));
            } else if (newest.isEmpty()) {
                entry.setSummary(getString(R.string.pref_app_check_now_summary, version,
                        Ago.of(requireContext(), last)));
            } else {
                entry.setSummary(getString(R.string.pref_app_check_now_newest, version,
                        Ago.of(requireContext(), last), newest));
            }
        }

        /** Looks right now, because somebody asked, and says what came back either way. */
        private void lookNow(final Preference entry) {
            // Asking by hand means wanting to be told, so anything snoozed wakes up.
            AppUpdates.askAgain();
            entry.setSummary(R.string.pref_app_check_now_running);
            new Thread(() -> {
                final AppUpdates.Release release = AppUpdates.check(requireContext());
                final android.app.Activity activity = getActivity();
                if (activity == null) {
                    return;
                }
                activity.runOnUiThread(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    sayWhenItLastLooked(entry);
                    if (release == null) {
                        Notify.toast(getString(R.string.update_none),
                                android.widget.Toast.LENGTH_SHORT, Notify.INFO);
                        return;
                    }
                    UpdateUi.offer(activity, release);
                });
            }, "update-check-now").start();
        }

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
