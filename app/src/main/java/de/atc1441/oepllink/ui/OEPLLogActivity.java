package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.List;

import de.atc1441.oepllink.R;

import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.OEPLEventLog;
import de.atc1441.oepllink.core.Notify;

/**
 * What has happened to one display, newest first.
 * <p>
 * The overview above it answers "how is it", which is a state; this answers "why did it do
 * that", which is a sequence - when it was heard and with how much voltage, what asked for a
 * refresh, what was held back and by what, how long the transfer took. See
 * {@link OEPLEventLog}.
 */
public class OEPLLogActivity extends BaseActivity {

    /** As many as anybody scrolls through, and few enough to put in a text view at once. */
    private static final int MOST_LINES = 2000;

    private OeplDisplay device;
    private TextView summary;
    private TextView text;

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_oepl_log);

        device = display();
        if (device == null) {
            finish();
            return;
        }
        setScreenTitle(R.string.nav_log);

        summary = findViewById(R.id.oepl_log_summary);
        text = findViewById(R.id.oepl_log_text);

        findViewById(R.id.oepl_log_share).setOnClickListener(v -> share());
        findViewById(R.id.oepl_log_clear).setOnClickListener(v -> {
            OEPLEventLog.clear(this, device.getAddress());
            fill();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        fill();
    }

    private void fill() {
        final List<String> lines = OEPLEventLog.read(this, device.getAddress(), MOST_LINES);
        if (lines.isEmpty()) {
            summary.setText(R.string.oepl_log_empty);
            text.setText("");
            return;
        }
        summary.setText(getString(R.string.oepl_log_summary, lines.size(),
                OEPLEventLog.bytes(this, device.getAddress()) / 1024));
        text.setText(android.text.TextUtils.join("\n", lines));
    }

    /**
     * Hands the log to whatever the phone shares text with. As text rather than as the file
     * itself: it is a few kilobytes, it is meant to be read in a message or a bug report, and
     * sharing the file would need a provider and a permission for no gain.
     */
    private void share() {
        final List<String> lines = OEPLEventLog.read(this, device.getAddress(), MOST_LINES);
        if (lines.isEmpty()) {
            Notify.toast(getString(R.string.oepl_log_empty), 2000, Notify.INFO);
            return;
        }
        final StringBuilder all = new StringBuilder(device.getName())
                .append(" ").append(device.getAddress()).append("\n");
        for (final String line : lines) {
            all.append(line).append("\n");
        }
        final Intent intent = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, device.getAliasOrName())
                .putExtra(Intent.EXTRA_TEXT, all.toString());
        startActivity(Intent.createChooser(intent, getString(R.string.oepl_log_share)));
    }
}
