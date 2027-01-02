package de.atc1441.oepllink.net;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.AppPrefs;
import de.atc1441.oepllink.core.Files;
import de.atc1441.oepllink.core.log.Logger;
import de.atc1441.oepllink.core.log.LoggerFactory;

/**
 * Asks the release page whether a newer build of the app has been published.
 * <p>
 * An app installed from a file has nobody to tell it that it has aged: there is no store behind
 * it and no update ever arrives on its own. So it asks, rarely - a few times a day and once when
 * it is opened if the last answer is old - and when there is something newer it says so, once,
 * and leaves the decision alone. Nothing is downloaded and nothing is installed in here; that is
 * {@link de.atc1441.oepllink.service.UpdateDownload}'s part, and it starts with a tap on the
 * offer rather than with this.
 * <p>
 * No credential is involved and none could be: a token shipped inside an app is a token given
 * away. That means the release page has to be readable without one. While it is not - a private
 * repository answers 404 to a stranger - the check simply finds nothing and says nothing, which
 * is the right way for a feature nobody asked to be bothered by to fail.
 */
public final class AppUpdates {
    private static final Logger LOG = LoggerFactory.getLogger(AppUpdates.class);

    /** Where the releases are published. */
    public static final String RELEASES =
            "https://api.github.com/repos/atc1441/BLE_OpenEpaperLink_APP/releases/latest";
    /** The page a person is sent to, which is readable in a browser they are signed into. */
    public static final String RELEASE_PAGE =
            "https://github.com/atc1441/BLE_OpenEpaperLink_APP/releases/latest";

    /** How long an answer stays good enough not to ask again. */
    public static final long GOOD_FOR_MILLIS = 5L * 60 * 60 * 1000;

    private static final int TIMEOUT_MILLIS = 8000;
    private static final int MOST_BYTES = 256 * 1024;

    static final String LAST_CHECK_MILLIS = "oepl_update_last_check";
    static final String LAST_SEEN_VERSION = "oepl_update_last_seen";
    static final String LAST_SEEN_PAGE = "oepl_update_last_page";
    static final String LAST_SEEN_FILE = "oepl_update_last_file";
    static final String LAST_SEEN_NAME = "oepl_update_last_name";
    static final String TOLD_ABOUT_VERSION = "oepl_update_told_about";
    static final String HANDLED_VERSION = "oepl_update_handled";
    static final String SNOOZED_UNTIL = "oepl_update_snoozed_until";

    private AppUpdates() {
    }

    /** What the release page says, or null when it says nothing useful. */
    public static final class Release {
        public final String version;
        public final String title;
        public final String notes;
        public final String page;
        /** The file itself, when the release has one attached; null when it does not. */
        @Nullable
        public final String file;
        /** What the file is called, for the download the system shows. */
        public final String fileName;

        Release(final String version, final String title, final String notes, final String page,
                @Nullable final String file, final String fileName) {
            this.version = version;
            this.title = title;
            this.notes = notes;
            this.page = page;
            this.file = file;
            this.fileName = fileName;
        }
    }

    /** The version this build carries, as three numbers in a string. */
    public static String installedVersion(final Context context) {
        try {
            final PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            return info.versionName == null ? "0" : info.versionName;
        } catch (final Exception e) {
            LOG.warn("could not read the app's own version", e);
            return "0";
        }
    }

    /**
     * Compares two versions the way a person reads them: 1.0.10 is newer than 1.0.9, and a
     * missing part counts as zero, so 1.1 and 1.1.0 are the same. Anything that is not a number
     * is ignored rather than guessed at, which keeps a tag like "v1.2.3-rc1" from being read as
     * something enormous.
     */
    public static int compare(final String left, final String right) {
        final String[] a = clean(left).split("\\.");
        final String[] b = clean(right).split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            final int result = Integer.compare(number(a, i), number(b, i));
            if (result != 0) {
                return result;
            }
        }
        return 0;
    }

    private static String clean(@Nullable final String version) {
        if (version == null) {
            return "";
        }
        final String trimmed = version.trim();
        return trimmed.startsWith("v") || trimmed.startsWith("V")
                ? trimmed.substring(1) : trimmed;
    }

    private static int number(final String[] parts, final int index) {
        if (index >= parts.length) {
            return 0;
        }
        final StringBuilder digits = new StringBuilder();
        for (int i = 0; i < parts[index].length(); i++) {
            final char c = parts[index].charAt(i);
            if (c < '0' || c > '9') {
                break; // "3-rc1" is three, not a riddle
            }
            digits.append(c);
        }
        try {
            return digits.length() == 0 ? 0 : Integer.parseInt(digits.toString());
        } catch (final Exception e) {
            return 0;
        }
    }

    /** Reads what the release page answered. Package private so a test can hand it a string. */
    static Release parse(final String json) {
        try {
            final JSONObject object = new JSONObject(json);
            final String tag = object.optString("tag_name", "");
            if (tag.isEmpty()) {
                return null;
            }
            final String page = object.optString("html_url", RELEASE_PAGE);
            // The file to fetch is the one asset that is an app; a release also carries the
            // source archives, and handing one of those to the installer would be a puzzle.
            String file = null;
            String fileName = "";
            final JSONArray assets = object.optJSONArray("assets");
            for (int i = 0; assets != null && i < assets.length(); i++) {
                final JSONObject asset = assets.optJSONObject(i);
                if (asset == null) {
                    continue;
                }
                final String name = asset.optString("name", "");
                final String url = asset.optString("browser_download_url", "");
                if (name.toLowerCase(Locale.ROOT).endsWith(".apk") && !url.isEmpty()) {
                    file = url;
                    fileName = name;
                    break;
                }
            }
            return new Release(tag, object.optString("name", tag),
                    object.optString("body", ""), page, file, fileName);
        } catch (final Exception e) {
            LOG.debug("the release page answered with something unreadable", e);
            return null;
        }
    }

    /**
     * Asks, and gives back the release when it is newer than what is installed. Runs on whatever
     * thread calls it, which is never the main one.
     */
    @Nullable
    public static Release check(final Context context) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(RELEASES).openConnection();
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            // A generic name, because who is asking is nobody's business but the asker's.
            connection.setRequestProperty("User-Agent", "oepl-app");
            connection.setRequestProperty("Connection", "close");
            final int status = connection.getResponseCode();
            prefs().edit().putLong(LAST_CHECK_MILLIS, System.currentTimeMillis()).apply();
            if (status != HttpURLConnection.HTTP_OK) {
                // 404 is the ordinary answer while the repository is private, and it is not
                // worth a word on screen: there is nothing the person could do about it.
                LOG.debug("the release page answered HTTP {}", status);
                return null;
            }
            final Release release = parse(read(connection.getInputStream()));
            if (release == null) {
                return null;
            }
            prefs().edit()
                    .putString(LAST_SEEN_VERSION, release.version)
                    .putString(LAST_SEEN_PAGE, release.page)
                    .putString(LAST_SEEN_FILE, release.file == null ? "" : release.file)
                    .putString(LAST_SEEN_NAME, release.fileName)
                    .apply();
            return compare(release.version, installedVersion(context)) > 0 ? release : null;
        } catch (final Exception e) {
            LOG.debug("could not reach the release page: {}", e.getMessage());
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * What the last answer said, when it was about something newer than this build and has not
     * been waved away. Costs nothing and asks nobody, so a screen can use it the moment it
     * opens: an app that already knows there is a newer version should say so straight away
     * rather than wait for the next time it is allowed to ask.
     */
    @Nullable
    public static Release pending(final Context context) {
        final String version = prefs().getString(LAST_SEEN_VERSION, "");
        if (version.isEmpty() || compare(version, installedVersion(context)) <= 0) {
            return null;
        }
        final String file = prefs().getString(LAST_SEEN_FILE, "");
        return new Release(version, version, "",
                prefs().getString(LAST_SEEN_PAGE, RELEASE_PAGE),
                file.isEmpty() ? null : file, prefs().getString(LAST_SEEN_NAME, ""));
    }

    /** Whether enough time has passed to ask again. */
    public static boolean worthAsking() {
        if (!AppPrefs.checkForUpdates()) {
            return false;
        }
        final long last = prefs().getLong(LAST_CHECK_MILLIS, 0L);
        return System.currentTimeMillis() - last > GOOD_FOR_MILLIS;
    }

    public static long lastCheck() {
        return prefs().getLong(LAST_CHECK_MILLIS, 0L);
    }

    /** The newest version the release page has named, whether or not it is newer than this. */
    public static String lastSeenVersion() {
        return prefs().getString(LAST_SEEN_VERSION, "");
    }

    /**
     * Whether this version has already been put in the status bar. A new build is worth one
     * notification, not one every five hours until it is installed.
     */
    public static boolean alreadyMentioned(final String version) {
        return version.equals(prefs().getString(TOLD_ABOUT_VERSION, ""));
    }

    public static void rememberMentioning(final String version) {
        prefs().edit().putString(TOLD_ABOUT_VERSION, version).apply();
    }

    /** How long "not now" lasts. Long enough not to nag, short enough not to be a refusal. */
    private static final long SNOOZE_MILLIS = 24L * 60 * 60 * 1000;

    /** Set once a launch, so the dialog cannot appear twice while somebody is using the app. */
    private static volatile boolean shownThisLaunch;

    /**
     * Whether the dialog should stay out of the way for this version. Three things keep it
     * quiet, and all three are the person's own doing: they have already started the download
     * or opened the page for this version, they said "not now" within the last day, or they
     * have seen the dialog already since the app was started.
     * <p>
     * The notification keeps its own separate mark, because one raised while the app was shut
     * can be swiped away without ever being read - and somebody who then opens the app would
     * otherwise never learn that there is anything.
     */
    public static boolean quietAbout(final String version) {
        if (shownThisLaunch) {
            return true;
        }
        if (version.equals(prefs().getString(HANDLED_VERSION, ""))) {
            return true;
        }
        return System.currentTimeMillis() < prefs().getLong(SNOOZED_UNTIL, 0L);
    }

    /** Remembers that the dialog has been put in front of somebody this launch. */
    public static void rememberShowing() {
        shownThisLaunch = true;
    }

    /** They went for it: this version needs no further mention. */
    public static void rememberHandling(final String version) {
        prefs().edit().putString(HANDLED_VERSION, version).apply();
    }

    /** They said not now, which means not now rather than never. */
    public static void snooze() {
        prefs().edit()
                .putLong(SNOOZED_UNTIL, System.currentTimeMillis() + SNOOZE_MILLIS)
                .apply();
    }

    /** Asking by hand means wanting to be told, so it clears what has gone quiet. */
    public static void askAgain() {
        shownThisLaunch = false;
        prefs().edit().remove(SNOOZED_UNTIL).remove(HANDLED_VERSION).apply();
    }

    private static SharedPreferences prefs() {
        return App.getPrefs();
    }

    private static String read(@Nullable final InputStream in) throws Exception {
        if (in == null) {
            return "";
        }
        try (InputStream buffered = new BufferedInputStream(in)) {
            return new String(Files.readAll(buffered, MOST_BYTES), StandardCharsets.UTF_8);
        }
    }
}
