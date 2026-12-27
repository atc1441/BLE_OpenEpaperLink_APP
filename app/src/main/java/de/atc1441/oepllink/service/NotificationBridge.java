package de.atc1441.oepllink.service;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import androidx.annotation.Nullable;

import java.util.List;

import de.atc1441.oepllink.core.MusicInfo;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.oepl.CardContentFactory;
import de.atc1441.oepllink.oepl.PhoneStateStore;
import de.atc1441.oepllink.ble.TagSession;

/**
 * What arrives on the phone, for the cards that show it.
 * <p>
 * This is the one permission in the app that reaches beyond the displays, so it is off until a
 * card is actually set to show notifications or what is playing - the screen that offers it says
 * as much, and nothing here runs until the user has gone and granted it.
 * <p>
 * Ongoing notifications are ignored: a download in progress, a navigation, the app's own service
 * bar. What a panel on a wall is for is the handful of things somebody would want to see from
 * across the room, and a progress bar is not one of them.
 */
public class NotificationBridge extends NotificationListenerService {
    private static final Logger LOG = LoggerFactory.getLogger(NotificationBridge.class);

    /** Whether the user has granted notification access to this app. */
    public static boolean isGranted(final Context context) {
        try {
            final String enabled = Settings.Secure.getString(context.getContentResolver(),
                    "enabled_notification_listeners");
            return enabled != null && enabled.contains(context.getPackageName());
        } catch (final Exception e) {
            return false;
        }
    }

    @Override
    public void onListenerConnected() {
        LOG.info("notification access granted, reading what is already there");
        readMusic();
        try {
            final StatusBarNotification[] active = getActiveNotifications();
            if (active != null) {
                for (final StatusBarNotification sbn : active) {
                    remember(sbn);
                }
            }
        } catch (final Exception e) {
            LOG.warn("could not read the notifications that were already there", e);
        }
    }

    @Override
    public void onNotificationPosted(final StatusBarNotification sbn) {
        if (!remember(sbn)) {
            return;
        }
        readMusic();
        TagSession.liveUpdate(getApplicationContext(), CardContentFactory.NOTIFICATIONS);
    }

    @Override
    public void onNotificationRemoved(final StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) {
            return;
        }
        final Bundle extras = sbn.getNotification().extras;
        PhoneStateStore.forget(appName(sbn.getPackageName()),
                text(extras, Notification.EXTRA_TITLE));
    }

    /** Writes one notification down, and says whether it was one worth keeping. */
    private boolean remember(@Nullable final StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) {
            return false;
        }
        final Notification notification = sbn.getNotification();
        if ((notification.flags & Notification.FLAG_ONGOING_EVENT) != 0) {
            return false;   // a progress bar is not news
        }
        if ((notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
            return false;   // the summary repeats what its children already said
        }
        if (getPackageName().equals(sbn.getPackageName())) {
            return false;   // our own service bar
        }
        final Bundle extras = notification.extras;
        final String title = text(extras, Notification.EXTRA_TITLE);
        String body = text(extras, Notification.EXTRA_TEXT);
        if (body == null) {
            body = text(extras, Notification.EXTRA_BIG_TEXT);
        }
        if (title == null && body == null) {
            return false;
        }
        PhoneStateStore.remember(sbn.getPostTime(), appName(sbn.getPackageName()), title, body);
        return true;
    }

    /** What is playing, taken from whichever session is the loudest about it. */
    private void readMusic() {
        if (readMusic(this)) {
            TagSession.liveUpdate(getApplicationContext(), CardContentFactory.MUSIC);
        }
    }

    /**
     * Reads what is playing right now, from anywhere in the app.
     * <p>
     * This used to happen only when a notification arrived or when the listener first
     * connected, and what the card drew was therefore whatever had been captured at one of
     * those two moments. A card drawn by the timer - which is nearly every card - showed the
     * track from the last notification, or "nothing playing" when the listener had connected
     * before the music started. So it is read again whenever a music card is about to be
     * drawn. The session list is readable by any context, as long as the component named is
     * an enabled notification listener, which is exactly the permission this card needs
     * anyway.
     *
     * @return true when something was found and stored
     */
    public static boolean readMusic(final Context context) {
        try {
            final MediaSessionManager sessions =
                    context.getSystemService(MediaSessionManager.class);
            if (sessions == null) {
                return false;
            }
            final List<MediaController> controllers = sessions.getActiveSessions(
                    new ComponentName(context, NotificationBridge.class));
            MediaController best = null;
            for (final MediaController controller : controllers) {
                final PlaybackState state = controller.getPlaybackState();
                if (state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                    best = controller;
                    break;
                }
                if (best == null) {
                    best = controller;
                }
            }
            if (best == null) {
                // nothing is holding a session: the card should say so rather than keep
                // showing a track that stopped an hour ago
                PhoneStateStore.setMusic(null, false);
                return false;
            }
            final MediaMetadata meta = best.getMetadata();
            if (meta == null) {
                return false;
            }
            final PlaybackState state = best.getPlaybackState();
            PhoneStateStore.setMusic(new MusicInfo(
                            meta.getString(MediaMetadata.METADATA_KEY_ARTIST),
                            meta.getString(MediaMetadata.METADATA_KEY_ALBUM),
                            meta.getString(MediaMetadata.METADATA_KEY_TITLE)),
                    state != null && state.getState() == PlaybackState.STATE_PLAYING);
            return true;
        } catch (final SecurityException e) {
            LOG.debug("not allowed to read the media sessions yet", e);
        } catch (final Exception e) {
            LOG.warn("could not read what is playing", e);
        }
        return false;
    }

    @Nullable
    private static String text(final Bundle extras, final String key) {
        if (extras == null) {
            return null;
        }
        final CharSequence value = extras.getCharSequence(key);
        return value == null || value.toString().trim().isEmpty() ? null : value.toString().trim();
    }

    /**
     * The app's own name rather than its package, because that is what goes on the panel.
     * <p>
     * Asking for the label needs the app to be visible to this one, which since Android 11 is
     * not a given - the manifest asks to see everything with a launcher entry, which covers
     * anything a person would recognise. What it does not cover falls back to the last piece of
     * the package name with a capital letter, because "Calendar" on a wall is still better than
     * "com.google.android.calendar".
     */
    private String appName(final String packageName) {
        try {
            final CharSequence label = getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(packageName, 0));
            if (label != null && label.length() > 0
                    && !label.toString().equals(packageName)) {
                return label.toString();
            }
        } catch (final Exception ignored) {
            // not visible to us; the name below is what is left
        }
        final int dot = packageName.lastIndexOf('.');
        final String last = dot < 0 ? packageName : packageName.substring(dot + 1);
        if (last.isEmpty()) {
            return packageName;
        }
        return Character.toUpperCase(last.charAt(0)) + last.substring(1);
    }
}
