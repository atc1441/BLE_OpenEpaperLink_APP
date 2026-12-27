package de.atc1441.oepllink.ui;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import de.atc1441.oepllink.ble.TagSession;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.R;

import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.HomeAssistantClient;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.core.Notify;

/**
 * Picking the entities a display shows, out of what the instance actually has.
 * <p>
 * Entity ids are not something anybody knows by heart, and the alternative - copying them one
 * by one out of the Home Assistant web interface on another screen - is exactly the kind of
 * work that stops a feature from being used. So the list is fetched, grouped the way Home
 * Assistant groups it (by area, falling back to the domain where an instance has no areas),
 * and ticked off. The text field underneath stays: anything typed there by hand survives this
 * screen, including a label somebody wrote for an entity.
 */
public class OEPLHomeAssistantActivity extends BaseActivity {
    private static final Logger LOG = LoggerFactory.getLogger(OEPLHomeAssistantActivity.class);

    private OeplDisplay device;
    private TextView status;
    private EditText filter;
    private LinearLayout list;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile boolean stopped;

    /** Everything the instance has, as it came back. */
    private List<HomeAssistantClient.Listed> entities = new ArrayList<>();
    /** The ids that are ticked, in the order they were picked. */
    private final Set<String> chosen = new LinkedHashSet<>();
    /** The labels somebody typed for an entity, kept across a visit to this screen. */
    private final Map<String, String> labels = new LinkedHashMap<>();

    @Override
    protected void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_oepl_home_assistant);

        device = display();
        if (device == null) {
            finish();
            return;
        }
        setTitle(getString(R.string.oepl_ha_pick_for, device.getAliasOrName()));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle(R.string.pref_oepl_weather_screen_ha);
        }

        status = findViewById(R.id.oepl_ha_status);
        filter = findViewById(R.id.oepl_ha_filter);
        list = findViewById(R.id.oepl_ha_list);
        findViewById(R.id.oepl_ha_save).setOnClickListener(v -> save());
        filter.addTextChangedListener(new TextWatcher() {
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
                fill();
            }
        });

        readConfigured();
        load();
    }

    @Override
    protected void onDestroy() {
        stopped = true;
        super.onDestroy();
    }

    private SharedPreferences prefs() {
        return App.getDeviceSpecificSharedPrefs(device.getAddress());
    }

    /** What this display is set to show already, so those come back ticked. */
    private void readConfigured() {
        for (final HomeAssistantClient.Spec spec
                : HomeAssistantClient.parseEntities(OEPLPrefs.homeAssistantEntities(prefs()))) {
            chosen.add(spec.entityId);
            if (spec.label != null) {
                labels.put(spec.entityId, spec.label);
            }
        }
    }

    private void load() {
        final SharedPreferences prefs = prefs();
        final String url = OEPLPrefs.homeAssistantUrl(prefs);
        final String token = OEPLPrefs.homeAssistantToken(prefs);
        if (url.isEmpty() || token.isEmpty()) {
            status.setText(R.string.oepl_ha_not_configured);
            return;
        }
        status.setText(R.string.oepl_ha_loading);
        final Thread thread = new Thread(() -> {
            List<HomeAssistantClient.Listed> found = new ArrayList<>();
            String error = null;
            try {
                found = HomeAssistantClient.browse(url, token);
            } catch (final Exception e) {
                LOG.warn("could not read the entity list", e);
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            final List<HomeAssistantClient.Listed> result = found;
            final String message = error;
            handler.post(() -> {
                if (stopped || isFinishing()) {
                    return;
                }
                entities = result;
                if (message != null) {
                    status.setText(getString(R.string.oepl_ha_failed, message));
                    return;
                }
                filter.setVisibility(View.VISIBLE);
                fill();
            });
        }, "oepl-ha-browse");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * How many rows are drawn at once.
     * <p>
     * A real instance here answered with two thousand seven hundred entities, and a checkbox
     * for each is two thousand seven hundred views in one column: the screen takes many
     * seconds to appear and the phone may decide the app has hung. Nobody scrolls through
     * that anyway - they type two letters of what they are looking for. So the list is as
     * long as a person would read, and it says how many it is not showing.
     */
    private static final int MOST_ROWS = 150;

    /** Builds the list: a heading per area, a checkbox per entity, the chosen ones ticked. */
    private void fill() {
        list.removeAllViews();
        final String needle = filter.getText().toString().trim().toLowerCase(Locale.ROOT);
        String heading = null;
        int shown = 0;
        int matched = 0;
        for (final HomeAssistantClient.Listed entity : entities) {
            if (!needle.isEmpty()
                    && !entity.name.toLowerCase(Locale.ROOT).contains(needle)
                    && !entity.entityId.toLowerCase(Locale.ROOT).contains(needle)
                    && !entity.area.toLowerCase(Locale.ROOT).contains(needle)) {
                continue;
            }
            matched++;
            if (shown >= MOST_ROWS) {
                continue;
            }
            final String group = entity.area.isEmpty() ? entity.domain() : entity.area;
            if (!group.equals(heading)) {
                heading = group;
                list.addView(headingView(group));
            }
            list.addView(entityView(entity));
            shown++;
        }
        status.setText(matched > shown
                ? getString(R.string.oepl_ha_found_many, matched, shown, chosen.size(),
                        HomeAssistantClient.MAX_ENTITIES)
                : getString(R.string.oepl_ha_found, shown, chosen.size(),
                        HomeAssistantClient.MAX_ENTITIES));
    }

    private TextView headingView(final String text) {
        final TextView view = new TextView(this);
        view.setText(text.toUpperCase(Locale.getDefault()));
        view.setPadding(0, dp(12), 0, dp(2));
        view.setTextSize(12f);
        view.setGravity(Gravity.START);
        return view;
    }

    private CheckBox entityView(final HomeAssistantClient.Listed entity) {
        final CheckBox box = new CheckBox(this);
        // what it is called, and what it is doing right now - which is what tells two sensors
        // of the same name in two rooms apart
        // the state in the same words the card would use: a door reads open, not "on"
        box.setText(getString(R.string.oepl_ha_entity, entity.name,
                de.atc1441.oepllink.oepl.card.OeplReadings.inWords(
                        this, entity.state, entity.deviceClass)));
        box.setChecked(chosen.contains(entity.entityId));
        box.setOnCheckedChangeListener((view, checked) -> {
            if (checked) {
                if (chosen.size() >= HomeAssistantClient.MAX_ENTITIES) {
                    box.setChecked(false);
                    Notify.toast(getString(R.string.oepl_ha_too_many,
                            HomeAssistantClient.MAX_ENTITIES), 2500, Notify.WARN);
                    return;
                }
                chosen.add(entity.entityId);
            } else {
                chosen.remove(entity.entityId);
            }
            status.setText(getString(R.string.oepl_ha_found, list.getChildCount(),
                    chosen.size(), HomeAssistantClient.MAX_ENTITIES));
        });
        return box;
    }

    /** Writes the ticked entities back as the list the card reads, labels and all. */
    private void save() {
        final StringBuilder lines = new StringBuilder();
        for (final String id : chosen) {
            lines.append(id);
            final String label = labels.get(id);
            if (label != null && !label.isEmpty()) {
                lines.append(" | ").append(label);
            }
            lines.append('\n');
        }
        prefs().edit().putString(OEPLPrefs.PREF_HA_ENTITIES, lines.toString()).apply();
        TagSession.settingChanged(this, device, OEPLPrefs.PREF_HA_ENTITIES);
        Notify.toast(getString(R.string.oepl_ha_saved, chosen.size()), 2500, Notify.INFO);
        finish();
    }

    private int dp(final int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
