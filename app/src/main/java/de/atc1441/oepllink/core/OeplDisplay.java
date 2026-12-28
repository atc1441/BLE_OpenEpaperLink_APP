package de.atc1441.oepllink.core;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.Nullable;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * One e-paper display the app knows about: its address, the name it is shown under, and what the
 * link to it is doing at this moment.
 * <p>
 * A display is not a device that stays connected. It is asleep between two advertisements and a
 * connection costs it dearly, so the state here is mostly {@link State#NOT_CONNECTED} and
 * everything worth showing about it - battery, temperature, what is on the panel - lives in its
 * settings file rather than in this object.
 */
public class OeplDisplay {
    /** What the link is doing. The order matters: {@link #equalsOrHigherThan} reads it. */
    public enum State {
        NOT_CONNECTED,
        WAITING_FOR_RECONNECT,
        CONNECTING,
        CONNECTED,
        INITIALIZING,
        INITIALIZED;

        public boolean equalsOrHigherThan(final State other) {
            return ordinal() >= other.ordinal();
        }
    }

    /** Broadcast whenever anything about a display changes, so every open screen can follow. */
    public static final String ACTION_CHANGED = "de.atc1441.oepllink.DISPLAY_CHANGED";
    public static final String EXTRA_ADDRESS = "address";

    private final String address;
    private String name;
    @Nullable
    private String alias;
    private boolean favourite;
    @Nullable
    private volatile String tieBreaker;
    private volatile State state = State.NOT_CONNECTED;
    private volatile int batteryLevel = -1;
    private volatile float batteryVoltage = -1f;
    @Nullable
    private volatile String busyTask;

    public OeplDisplay(final String address, final String name) {
        this.address = address;
        this.name = name == null || name.trim().isEmpty() ? address : name.trim();
    }

    public String getAddress() {
        return address;
    }

    public String getName() {
        return name;
    }

    public void setName(final String name) {
        if (name != null && !name.trim().isEmpty()) {
            this.name = name.trim();
        }
    }

    @Nullable
    public String getAlias() {
        return alias;
    }

    public void setAlias(@Nullable final String alias) {
        this.alias = alias == null || alias.trim().isEmpty() ? null : alias.trim();
    }

    /**
     * Whether this one is pinned to the top of the list. With a handful of panels in a flat
     * list the one that matters is as easy to miss as any other; marking it puts it first,
     * in the list and in the menu, whatever the sorting says about the rest.
     */
    public boolean isFavourite() {
        return favourite;
    }

    public void setFavourite(final boolean favourite) {
        this.favourite = favourite;
    }

    /**
     * The name as it was given: the user's own, or failing that the one the display announces.
     * This is what a rename field starts from, and what {@link Displays} compares to find two
     * displays that would be shown under the same name.
     */
    public String getPlainName() {
        return alias != null ? alias : name;
    }

    /**
     * The piece of the address that tells this display apart from the others sharing its name,
     * or null while the name is its own.
     */
    @Nullable
    public String getTieBreaker() {
        return tieBreaker;
    }

    void setTieBreaker(@Nullable final String tieBreaker) {
        this.tieBreaker = tieBreaker;
    }

    /**
     * What the user calls this display, falling back to what it calls itself.
     * <p>
     * A tag names itself after the last three bytes of its address, so two of them can
     * perfectly well arrive under the same name - two cards both reading ATC_05E411, and
     * nothing in the list to say which is which. Where that happens the name carries the piece
     * of the address that separates them, worked out in {@link Displays}: ATC_05E411 (49)
     * beside ATC_05E411 (4F). Nothing is added while a name is already its own, which is
     * almost always.
     */
    public String getAliasOrName() {
        final String shown = getPlainName();
        return tieBreaker == null ? shown : shown + " (" + tieBreaker + ")";
    }

    public State getState() {
        return state;
    }

    public void setState(final State state) {
        this.state = state;
    }

    public boolean isConnected() {
        return state.equalsOrHigherThan(State.CONNECTED);
    }

    public boolean isInitialized() {
        return state == State.INITIALIZED;
    }

    public boolean isBusy() {
        return busyTask != null;
    }

    @Nullable
    public String getBusyTask() {
        return busyTask;
    }

    public void setBusyTask(@Nullable final String task) {
        busyTask = task;
    }

    public void unsetBusyTask() {
        busyTask = null;
    }

    /** The last battery level worked out from the display's voltage, or -1. */
    public int getBatteryLevel() {
        return batteryLevel;
    }

    public void setBattery(final int percent, final float volts) {
        batteryLevel = percent;
        batteryVoltage = volts;
    }

    public float getBatteryVoltage() {
        return batteryVoltage;
    }

    /** Tells every open screen that something about this display has moved. */
    public void sendDeviceUpdateIntent(final Context context) {
        if (context == null) {
            return;
        }
        LocalBroadcastManager.getInstance(context).sendBroadcast(
                new Intent(ACTION_CHANGED).putExtra(EXTRA_ADDRESS, address));
    }

    JSONObject toJson() throws JSONException {
        final JSONObject json = new JSONObject();
        json.put("address", address);
        json.put("name", name);
        if (alias != null) {
            json.put("alias", alias);
        }
        if (favourite) {
            json.put("favourite", true);
        }
        return json;
    }

    static OeplDisplay fromJson(final JSONObject json) {
        final OeplDisplay display = new OeplDisplay(json.optString("address"),
                json.optString("name"));
        final String alias = json.optString("alias", null);
        if (alias != null && !alias.isEmpty()) {
            display.setAlias(alias);
        }
        display.setFavourite(json.optBoolean("favourite", false));
        return display;
    }

    @Override
    public String toString() {
        return getAliasOrName() + " (" + address + ")";
    }
}
