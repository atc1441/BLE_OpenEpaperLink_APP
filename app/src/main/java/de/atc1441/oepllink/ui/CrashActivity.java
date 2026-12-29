package de.atc1441.oepllink.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.CrashLog;
import de.atc1441.oepllink.core.Diagnostics;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Everything the app knows about how it has been stopping, in one text that can leave the phone.
 * <p>
 * This screen matters most on a phone that is not the developer's. There is no cable there and
 * no shell, so a crash is otherwise only ever reported as "it crashes sometimes" - and the one
 * thing that would say why, Android's own record of how the process ended, is unreachable from
 * the outside. Here it is a file that can be saved or sent in two taps.
 */
public class CrashActivity extends BaseActivity {
    private static final Logger LOG = LoggerFactory.getLogger(CrashActivity.class);

    private TextView summary;
    private TextView text;
    /** The built report, kept so that saving and sending use exactly what is on the screen. */
    private String report = "";

    /**
     * Where the report is written. A document rather than a share: on the phone that actually
     * has the problem the report has to survive being picked up later, from a file manager, a
     * cable or a cloud folder, and sharing a hundred kilobytes of text as a message fails in
     * most apps.
     */
    private final ActivityResultLauncher<String> saveTo = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/plain"), this::writeInto);

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_crash);
        setScreenTitle(R.string.crash_title);

        summary = findViewById(R.id.crash_summary);
        text = findViewById(R.id.crash_text);
        findViewById(R.id.crash_save).setOnClickListener(v -> saveTo.launch(Diagnostics.fileName()));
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

    /**
     * Builds the report off the main thread. It reads the app's own log back out of the phone,
     * which is a process launch and a few hundred kilobytes - not something to do while the
     * screen is waiting to be drawn.
     */
    private void fill() {
        summary.setText(R.string.crash_building);
        final Handler back = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            final String built;
            try {
                built = Diagnostics.build(getApplicationContext());
            } catch (final Exception | OutOfMemoryError e) {
                LOG.error("could not build the report", e);
                back.post(() -> summary.setText(R.string.crash_empty));
                return;
            }
            back.post(() -> {
                report = built;
                text.setText(built);
                if (CrashLog.has(this)) {
                    summary.setText(getString(R.string.crash_summary,
                            Ago.of(this, CrashLog.when(this))));
                } else {
                    summary.setText(R.string.crash_none_kept);
                }
            });
        }, "report").start();
    }

    private void writeInto(@Nullable final Uri where) {
        if (where == null) {
            return;
        }
        try (OutputStream out = getContentResolver().openOutputStream(where)) {
            if (out == null) {
                throw new java.io.IOException("nothing to write to");
            }
            out.write(report.getBytes(StandardCharsets.UTF_8));
            out.flush();
            Toast.makeText(this, R.string.crash_saved, Toast.LENGTH_SHORT).show();
        } catch (final Exception e) {
            LOG.error("could not write the report to {}", where, e);
            Toast.makeText(this, R.string.crash_save_failed, Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Sends the report on as a file where that works, and as text where it does not.
     * <p>
     * As a file on purpose: with the app's own log in it a report is a hundred kilobytes, and an
     * intent that size is refused by the system. It also arrives as an attachment rather than as
     * a wall of text in a message, which is how it gets read.
     */
    private void share() {
        if (report.isEmpty()) {
            return;
        }
        final Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.crash_title));
        final Uri file = asFile();
        if (file != null) {
            send.putExtra(Intent.EXTRA_STREAM, file)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            send.putExtra(Intent.EXTRA_TEXT, report);
        }
        startActivity(Intent.createChooser(send, getString(R.string.crash_share)));
    }

    /** Puts the report where another app may read it, under a name that says what it is. */
    @Nullable
    private Uri asFile() {
        try {
            final java.io.File dir = new java.io.File(getCacheDir(), "reports");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            final java.io.File[] older = dir.listFiles();
            if (older != null) {
                for (final java.io.File one : older) {
                    // One report at a time: the cache is not an archive, and what was sent on
                    // should not sit around afterwards.
                    //noinspection ResultOfMethodCallIgnored
                    one.delete();
                }
            }
            final java.io.File out = new java.io.File(dir, Diagnostics.fileName());
            try (OutputStream stream = new java.io.FileOutputStream(out)) {
                stream.write(report.getBytes(StandardCharsets.UTF_8));
            }
            return androidx.core.content.FileProvider.getUriForFile(this,
                    getPackageName() + ".files", out);
        } catch (final Exception e) {
            LOG.warn("could not put the report in a file, sending it as text", e);
            return null;
        }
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
