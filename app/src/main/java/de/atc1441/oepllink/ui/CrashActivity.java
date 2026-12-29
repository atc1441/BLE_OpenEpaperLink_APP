package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.CrashLog;

/**
 * What the app kept of its own crashes.
 * <p>
 * The point of this screen is that a crash in an app like this one happens where nobody can see
 * it: on an alarm at night, on the Bluetooth thread with the phone in a pocket. Android keeps
 * its own copy, which needs a cable and a shell to read and is gone in a few days. Here it can
 * be read, and sent on, by whoever noticed that the app "crashes sometimes".
 */
public class CrashActivity extends BaseActivity {

    private TextView summary;
    private TextView text;

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_crash);
        setScreenTitle(R.string.crash_title);

        summary = findViewById(R.id.crash_summary);
        text = findViewById(R.id.crash_text);
        findViewById(R.id.crash_share).setOnClickListener(v -> share());
        findViewById(R.id.crash_clear).setOnClickListener(v -> askToClear());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Looked at, so the health screen stops announcing it - the report itself stays.
        CrashLog.acknowledge(this);
        fill();
    }

    private void fill() {
        final String kept = CrashLog.read(this);
        if (kept.isEmpty()) {
            summary.setText(R.string.crash_empty);
            text.setText("");
            return;
        }
        summary.setText(getString(R.string.crash_summary,
                Ago.of(this, CrashLog.when(this))));
        text.setText(kept);
    }

    private void share() {
        final String kept = CrashLog.read(this);
        if (kept.isEmpty()) {
            return;
        }
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.crash_title))
                .putExtra(Intent.EXTRA_TEXT, kept),
                getString(R.string.crash_share)));
    }

    private void askToClear() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.crash_clear)
                .setMessage(R.string.crash_clear_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.crash_clear, (d, which) -> {
                    CrashLog.clear(this);
                    fill();
                })
                .show();
    }
}
