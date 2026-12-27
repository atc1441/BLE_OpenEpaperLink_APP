package de.atc1441.oepllink.service;

import android.app.DownloadManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.annotation.Nullable;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;
import de.atc1441.oepllink.net.AppUpdates;

/**
 * Fetches the new app and hands it to the installer.
 * <p>
 * The download goes through the system's own download manager rather than a thread in here, for
 * one reason that matters: a person who starts a download and then puts the phone away should
 * still get the file. The system shows its own progress, survives the app being closed, and
 * gives back a content URI the installer can read without this app having to become a file
 * provider for the occasion.
 * <p>
 * Installing is still the person's decision, twice over: Android asks before letting this app
 * install anything at all, and the installer asks again for the app itself. Nothing here
 * installs quietly, and nothing should.
 */
public final class UpdateDownload {
    private static final Logger LOG = LoggerFactory.getLogger(UpdateDownload.class);

    private static final String PENDING_ID = "oepl_update_download_id";
    private static final String PENDING_VERSION = "oepl_update_download_version";
    public static final int NOTIFICATION_ID = 4714;

    private UpdateDownload() {
    }

    /** Whether Android currently lets this app install one. */
    public static boolean mayInstall(final Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return true;
        }
        return context.getPackageManager().canRequestPackageInstalls();
    }

    /** The settings page where that is granted. */
    public static Intent permissionScreen(final Context context) {
        return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + context.getPackageName()));
    }

    /**
     * Starts the download. Returns false when the release has no file attached, which is when
     * the release page is all that can be offered.
     */
    public static boolean start(final Context context, final AppUpdates.Release release) {
        if (release.file == null || release.file.isEmpty()) {
            return false;
        }
        try {
            final DownloadManager manager = context.getSystemService(DownloadManager.class);
            if (manager == null) {
                return false;
            }
            forgetAnyEarlierOne(context, manager);
            final String name = release.fileName.isEmpty()
                    ? "update.apk" : release.fileName;
            final DownloadManager.Request request =
                    new DownloadManager.Request(Uri.parse(release.file))
                            .setTitle(context.getString(R.string.app_name))
                            .setDescription(context.getString(R.string.update_downloading,
                                    release.version))
                            .setNotificationVisibility(DownloadManager.Request
                                    .VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            .setDestinationInExternalFilesDir(context, "updates", name)
                            .setMimeType("application/vnd.android.package-archive");
            final long id = manager.enqueue(request);
            App.getPrefs().edit()
                    .putLong(PENDING_ID, id)
                    .putString(PENDING_VERSION, release.version)
                    .apply();
            LOG.info("fetching {} as download {}", release.version, id);
            return true;
        } catch (final Exception e) {
            LOG.warn("could not start the download", e);
            return false;
        }
    }

    /** Throws away a file fetched earlier, so they do not pile up in the app's own folder. */
    private static void forgetAnyEarlierOne(final Context context,
            final DownloadManager manager) {
        final long old = App.getPrefs().getLong(PENDING_ID, -1L);
        if (old >= 0) {
            try {
                manager.remove(old);
            } catch (final Exception ignored) {
                // it was already gone, which is the outcome wanted anyway
            }
        }
    }

    /** The intent that opens the installer for a file that has been fetched. */
    @Nullable
    public static Intent installer(final Context context, final Uri file) {
        if (file == null) {
            return null;
        }
        return new Intent(Intent.ACTION_VIEW)
                .setDataAndType(file, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /**
     * Hears the system say a download has finished. Declared in the manifest rather than
     * registered by a screen, because the usual case is that nothing of this app is open when
     * the file arrives.
     */
    public static class Finished extends BroadcastReceiver {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            final long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
            if (id < 0 || id != App.getPrefs().getLong(PENDING_ID, -2L)) {
                return; // somebody else's download
            }
            final DownloadManager manager = context.getSystemService(DownloadManager.class);
            if (manager == null) {
                return;
            }
            if (!finishedWell(manager, id)) {
                Notify.alert(context, context.getString(R.string.update_failed_title),
                        context.getString(R.string.update_failed_body));
                return;
            }
            final Uri file = manager.getUriForDownloadedFile(id);
            final Intent install = installer(context, file);
            if (install == null) {
                return;
            }
            final String version = App.getPrefs().getString(PENDING_VERSION, "");
            try {
                final PendingIntent pending = PendingIntent.getActivity(context, 0, install,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                Notify.say(context, NOTIFICATION_ID,
                        context.getString(R.string.update_ready_title),
                        context.getString(R.string.update_ready_body, version), pending);
                // and straight to the installer if somebody is looking at the phone anyway
                context.startActivity(install);
            } catch (final Exception e) {
                LOG.warn("could not open the installer", e);
            }
        }

        private boolean finishedWell(final DownloadManager manager, final long id) {
            try (Cursor cursor = manager.query(new DownloadManager.Query().setFilterById(id))) {
                if (cursor == null || !cursor.moveToFirst()) {
                    return false;
                }
                final int column = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
                return column >= 0 && cursor.getInt(column) == DownloadManager.STATUS_SUCCESSFUL;
            } catch (final Exception e) {
                LOG.warn("could not read how the download ended", e);
                return false;
            }
        }
    }
}
