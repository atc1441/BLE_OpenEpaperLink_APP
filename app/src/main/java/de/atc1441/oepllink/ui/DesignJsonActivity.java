package de.atc1441.oepllink.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.design.DesignJson;
import de.atc1441.oepllink.design.DesignSpec;
import de.atc1441.oepllink.design.DesignStore;

/**
 * The design as text, with room to work in.
 * <p>
 * This used to be a text field in a dialog, which was fine for reading a design and no good at
 * all for the thing it is actually for: taking what somebody - or something - wrote elsewhere
 * and getting it into the app. That arrives on the clipboard inside a code fence, with a
 * sentence either side of it, and when it did not go in, all the app said was that it was not
 * a design.
 * <p>
 * So: a whole screen, one button that puts the clipboard in it, one that tidies what is there,
 * and a line that says at every keystroke whether this is a design, how many elements it has,
 * and otherwise which line the trouble is on.
 */
public class DesignJsonActivity extends BaseActivity {
    /** The design going in, and the design coming back out. */
    public static final String EXTRA_JSON = "json";
    /** Long enough that typing is not fought over, short enough to feel like it is watching. */
    private static final long QUIET_MILLIS = 350;

    private EditText field;
    private TextView status;
    private TextView notes;
    private final Handler later = new Handler(Looper.getMainLooper());
    private final Runnable check = this::check;
    @Nullable
    private DesignJson.Reading reading;

    @Override
    protected void onCreate(@Nullable final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_design_json);
        setScreenTitle(R.string.editor_json_title);

        field = findViewById(R.id.json_text);
        status = findViewById(R.id.json_status);
        notes = findViewById(R.id.json_notes);
        // The line that explains what may be pasted steps aside while there is a keyboard in
        // the way. Lying across the bottom half of a phone held sideways, every line counts,
        // and by the time somebody is typing they have read it.
        final android.view.View about = findViewById(R.id.json_about);
        field.setOnFocusChangeListener((v, has) ->
                about.setVisibility(has ? android.view.View.GONE : android.view.View.VISIBLE));
        findViewById(R.id.json_paste).setOnClickListener(v -> paste());
        findViewById(R.id.json_copy).setOnClickListener(v -> copy());
        findViewById(R.id.json_tidy).setOnClickListener(v -> tidy());
        findViewById(R.id.json_take).setOnClickListener(v -> take());

        if (state == null) {
            final String json = getIntent().getStringExtra(EXTRA_JSON);
            field.setText(json == null ? "" : json);
        }
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(final CharSequence s, final int a, final int b,
                                          final int c) {
            }

            @Override
            public void onTextChanged(final CharSequence s, final int a, final int b,
                                      final int c) {
            }

            @Override
            public void afterTextChanged(final Editable s) {
                later.removeCallbacks(check);
                later.postDelayed(check, QUIET_MILLIS);
            }
        });
        check();
    }

    @Override
    protected void onDestroy() {
        later.removeCallbacks(check);
        super.onDestroy();
    }

    /** Reads what stands in the field and says so, in green or in red. */
    private void check() {
        reading = DesignJson.read(this, field.getText().toString());
        status.setText(DesignJson.summary(this, reading));
        status.setTextColor(reading.ok()
                ? ContextCompat.getColor(this, R.color.state_ok)
                : ContextCompat.getColor(this, R.color.state_warn));
        // The notes are their own colour: they belong to a design that reads perfectly well,
        // and an element kind this version cannot draw is still worth seeing in amber.
        final StringBuilder said = new StringBuilder();
        for (final String note : reading.notes) {
            said.append(said.length() == 0 ? "" : "\n").append(note);
        }
        notes.setText(said.toString());
        notes.setTextColor(ContextCompat.getColor(this, R.color.state_warn));
        notes.setVisibility(said.length() == 0 ? android.view.View.GONE
                : android.view.View.VISIBLE);
    }

    /**
     * Puts the clipboard in the field, whole.
     * <p>
     * Replacing rather than inserting at the cursor is the point: what is on the clipboard is a
     * design, not a word, and the thing people do here is bring a new one in. Nothing is lost
     * either way - leaving without "Use it" changes nothing.
     */
    private void paste() {
        final ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        final ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
        final CharSequence text = clip == null || clip.getItemCount() == 0
                ? null : clip.getItemAt(0).coerceToText(this);
        if (text == null || text.toString().trim().isEmpty()) {
            Notify.toast(getString(R.string.json_clipboard_empty), 2500, Notify.WARN);
            return;
        }
        field.setText(text.toString());
        field.setSelection(0);
        Notify.toast(getString(R.string.json_pasted), 2000, Notify.INFO);
        check();
    }

    private void copy() {
        final ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.editor_json_title),
                field.getText().toString()));
        Notify.toast(getString(R.string.json_copied), 2000, Notify.INFO);
    }

    /**
     * Writes what is there back the way the app writes it.
     * <p>
     * It goes through the app's own reader and writer, so what appears is exactly what would be
     * stored: the fence is gone, the comments are gone, and anything this version does not keep
     * has disappeared here, where it can still be seen.
     */
    private void tidy() {
        final String text = field.getText().toString();
        final String neat = DesignJson.tidy(this, text);
        if (neat.equals(text)) {
            check();
            return;
        }
        field.setText(neat);
        field.setSelection(0);
        check();
    }

    private void take() {
        check();
        if (reading == null || !reading.ok()) {
            Notify.toast(reading == null || reading.problem == null
                    ? getString(R.string.json_nothing_to_take) : reading.problem,
                    3000, Notify.WARN);
            goTo(reading == null ? 0 : reading.line);
            return;
        }
        final List<DesignSpec> designs = reading.designs;
        if (designs.size() == 1) {
            hand(designs.get(0));
            return;
        }
        // Several in one paste, which is what comes back when somebody was asked for a few
        // ideas. Take one into the editor, or put them all on the shelf at once.
        final String[] names = new String[designs.size()];
        for (int i = 0; i < designs.size(); i++) {
            names[i] = designs.get(i).name;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.json_pick_title, designs.size()))
                .setItems(names, (dialog, which) -> hand(designs.get(which)))
                .setNeutralButton(R.string.json_pick_all, (dialog, which) -> {
                    for (final DesignSpec design : designs) {
                        DesignStore.save(this, design);
                    }
                    Notify.toast(getString(R.string.designs_imported, designs.size()),
                            3000, Notify.INFO);
                    setResult(RESULT_CANCELED);
                    finish();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** Gives one design back to whoever opened this screen. */
    private void hand(final DesignSpec design) {
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_JSON, design.toPrettyJson()));
        finish();
    }

    /** Puts the cursor on the line the reader stopped at, so the eye lands there too. */
    private void goTo(final int line) {
        if (line <= 0) {
            return;
        }
        final String text = field.getText().toString();
        int at = 0;
        for (int seen = 1; seen < line && at >= 0; seen++) {
            at = text.indexOf('\n', at) + 1;
            if (at <= 0) {
                return;
            }
        }
        field.requestFocus();
        field.setSelection(Math.min(at, text.length()));
    }
}
