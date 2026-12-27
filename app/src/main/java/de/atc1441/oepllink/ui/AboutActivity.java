package de.atc1441.oepllink.ui;

import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.InputStreamReader;

import de.atc1441.oepllink.BuildConfig;
import de.atc1441.oepllink.R;

/** What the app is, who wrote it, and the licences of the two fonts it carries. */
public class AboutActivity extends BaseActivity {

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_about);
        setTitle(R.string.about_title);

        ((TextView) findViewById(R.id.about_version)).setText(
                getString(R.string.about_version, BuildConfig.VERSION_NAME));
        ((TextView) findViewById(R.id.about_fonts_text)).setText(fontLicences());
    }

    /** Read from the asset rather than copied into a string, so the two cannot drift apart. */
    private String fontLicences() {
        final StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("oepl/FONTS_LICENSE.txt")))) {
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line).append('\n');
            }
        } catch (final Exception e) {
            return "";
        }
        return text.toString().trim();
    }
}
