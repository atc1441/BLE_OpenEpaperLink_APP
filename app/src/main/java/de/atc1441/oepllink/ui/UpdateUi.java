package de.atc1441.oepllink.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.Notify;
import de.atc1441.oepllink.net.AppUpdates;
import de.atc1441.oepllink.service.UpdateDownload;

/**
 * The one dialog that says a newer app exists, shared by the screen that opens and the button in
 * the settings, so the two cannot drift apart.
 * <p>
 * It offers to fetch the file, because that is what somebody wants who has just been told there
 * is a new version. The release page stays one tap away for reading what changed, and it is the
 * only offer when a release has no file attached.
 */
final class UpdateUi {

    private UpdateUi() {
    }

    static void offer(final Activity activity, final AppUpdates.Release release) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        final boolean hasFile = release.file != null && !release.file.isEmpty();
        final MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.update_available_title)
                .setMessage(activity.getString(R.string.update_available_body, release.version,
                        AppUpdates.installedVersion(activity)))
                .setNegativeButton(R.string.update_later, (d, which) -> AppUpdates.snooze());
        if (hasFile) {
            dialog.setPositiveButton(R.string.update_download, (d, which) -> {
                AppUpdates.rememberHandling(release.version);
                fetch(activity, release);
            });
            dialog.setNeutralButton(R.string.update_open, (d, which) -> page(activity, release));
        } else {
            dialog.setPositiveButton(R.string.update_open, (d, which) -> {
                AppUpdates.rememberHandling(release.version);
                page(activity, release);
            });
        }
        dialog.show();
        AppUpdates.rememberShowing();
    }

    /**
     * Starts the download, after making sure Android will let the app hand the result to the
     * installer - asking for that afterwards, with the file already sitting there, would be a
     * worse moment to find out.
     */
    private static void fetch(final Activity activity, final AppUpdates.Release release) {
        if (!UpdateDownload.mayInstall(activity)) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.update_allow_title)
                    .setMessage(R.string.update_allow_body)
                    .setPositiveButton(R.string.update_allow_open, (d, which) -> {
                        try {
                            activity.startActivity(UpdateDownload.permissionScreen(activity));
                        } catch (final Exception e) {
                            Notify.toast(activity.getString(R.string.update_allow_missing),
                                    android.widget.Toast.LENGTH_LONG, Notify.WARN);
                        }
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
            return;
        }
        if (UpdateDownload.start(activity, release)) {
            Notify.toast(activity.getString(R.string.update_downloading, release.version),
                    android.widget.Toast.LENGTH_SHORT, Notify.INFO);
        } else {
            page(activity, release);
        }
    }

    private static void page(final Activity activity, final AppUpdates.Release release) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(release.page)));
        } catch (final Exception e) {
            Notify.toast(activity.getString(R.string.update_no_browser),
                    android.widget.Toast.LENGTH_LONG, Notify.WARN);
        }
    }
}
