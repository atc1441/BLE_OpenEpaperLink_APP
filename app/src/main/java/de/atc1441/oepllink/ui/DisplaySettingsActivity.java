package de.atc1441.oepllink.ui;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.OeplDisplay;

/**
 * One display's own settings, as a tree of screens.
 * <p>
 * The sub-screens are real screens rather than dialogs, because there are a lot of options and
 * only a few of them apply to any one card: what is on display here is already filtered down to
 * what the chosen card reads, and the menus that would be empty are not shown at all. See
 * {@link SettingsCustomizer}.
 */
public class DisplaySettingsActivity extends BaseActivity
        implements PreferenceFragmentCompat.OnPreferenceStartScreenCallback {

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        final OeplDisplay display = display();
        if (display == null) {
            finish();
            return;
        }
        setContentView(R.layout.activity_fragment_host);
        setTitle(getString(R.string.nav_settings));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle(display.getAliasOrName());
        }
        if (state == null) {
            show(DisplaySettingsFragment.of(display.getAddress(), null), false);
        }
        // a sub-screen is a step inside this one, so the toolbar offers the way back out of it
        getSupportFragmentManager().addOnBackStackChangedListener(() -> {
            final boolean deeper = getSupportFragmentManager().getBackStackEntryCount() > 0;
            showBackArrow(deeper);
            if (!deeper && getSupportActionBar() != null) {
                getSupportActionBar().setSubtitle(display.getAliasOrName());
            }
        });
    }

    private void show(final Fragment fragment, final boolean deeper) {
        final androidx.fragment.app.FragmentTransaction transaction =
                getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragment_host, fragment);
        if (deeper) {
            transaction.addToBackStack(null);
        }
        transaction.commit();
    }

    @Override
    public boolean onPreferenceStartScreen(final PreferenceFragmentCompat caller,
                                           final PreferenceScreen screen) {
        final OeplDisplay display = display();
        if (display == null) {
            return false;
        }
        show(DisplaySettingsFragment.of(display.getAddress(), screen.getKey()), true);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle(screen.getTitle());
        }
        return true;
    }
}
