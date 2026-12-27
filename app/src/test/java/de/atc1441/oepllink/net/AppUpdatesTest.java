package de.atc1441.oepllink.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The two things in the update check that can be wrong without anybody noticing: which of two
 * versions is newer, and what is made of the answer the release page sends.
 * <p>
 * A version comparison done by string would call 1.0.9 newer than 1.0.10, and an app that
 * believes that stops offering updates the moment the tenth build appears - silently, which is
 * the worst way for it to fail.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class AppUpdatesTest {

    @Test
    public void tenIsNewerThanNine() {
        assertTrue(AppUpdates.compare("1.0.10", "1.0.9") > 0);
        assertTrue(AppUpdates.compare("1.0.9", "1.0.10") < 0);
        assertTrue(AppUpdates.compare("2.0.0", "1.9.9") > 0);
    }

    @Test
    public void theLeadingVeeIsIgnored() {
        assertEquals(0, AppUpdates.compare("v1.2.3", "1.2.3"));
        assertEquals(0, AppUpdates.compare("V1.2.3", "v1.2.3"));
    }

    @Test
    public void aMissingPartCountsAsZero() {
        assertEquals(0, AppUpdates.compare("1.1", "1.1.0"));
        assertTrue(AppUpdates.compare("1.1.1", "1.1") > 0);
    }

    @Test
    public void aSuffixDoesNotMakeAVersionEnormous() {
        // "1.2.3-rc1" must not read as three followed by something huge
        assertEquals(0, AppUpdates.compare("1.2.3-rc1", "1.2.3"));
        assertTrue(AppUpdates.compare("1.2.4", "1.2.3-rc1") > 0);
    }

    @Test
    public void nonsenseIsNotNewerThanAnything() {
        assertTrue(AppUpdates.compare("", "1.0.0") < 0);
        assertEquals(0, AppUpdates.compare("", ""));
        assertTrue(AppUpdates.compare("nonsense", "0.0.0") == 0);
    }

    @Test
    public void theReleasePageIsRead() {
        final String json = "{\"tag_name\":\"v1.0.7\",\"name\":\"v1.0.7\","
                + "\"html_url\":\"https://example.invalid/releases/tag/v1.0.7\","
                + "\"body\":\"what changed\",\"assets\":[{\"name\":\"app.apk\","
                + "\"browser_download_url\":\"https://example.invalid/app.apk\"}]}";
        final AppUpdates.Release release = AppUpdates.parse(json);
        assertNotNull(release);
        assertEquals("v1.0.7", release.version);
        assertEquals("what changed", release.notes);
        assertEquals("https://example.invalid/releases/tag/v1.0.7", release.page);
    }

    @Test
    public void anAnswerWithoutATagIsNothing() {
        // what a private repository sends back, among other things
        assertNull(AppUpdates.parse("{\"message\":\"Not Found\"}"));
        assertNull(AppUpdates.parse("not json at all"));
        assertNull(AppUpdates.parse(""));
    }

    @Test
    public void theAppIsPickedOutOfTheAssets() {
        // a release carries the source archives too, and handing one of those to the installer
        // would be a puzzle
        final String json = "{\"tag_name\":\"v1.0.7\",\"html_url\":\"https://example.invalid/t\","
                + "\"assets\":["
                + "{\"name\":\"Source code (zip)\",\"browser_download_url\":\"https://x/s.zip\"},"
                + "{\"name\":\"BLE_OpenEPaperLink-1.0.7.apk\","
                + "\"browser_download_url\":\"https://x/app.apk\"}]}";
        final AppUpdates.Release release = AppUpdates.parse(json);
        assertNotNull(release);
        assertEquals("https://x/app.apk", release.file);
        assertEquals("BLE_OpenEPaperLink-1.0.7.apk", release.fileName);
    }

    @Test
    public void anAssetWithoutAFileIsNotOffered() {
        final AppUpdates.Release release = AppUpdates.parse(
                "{\"tag_name\":\"v1.0.7\",\"assets\":[{\"name\":\"notes.txt\","
                        + "\"browser_download_url\":\"https://x/n.txt\"}]}");
        assertNotNull(release);
        assertNull(release.file);
    }

    @Test
    public void aReleaseWithoutAnAssetStillCounts() {
        // a tag published by hand has no file attached, and the page is still worth opening
        final AppUpdates.Release release = AppUpdates.parse(
                "{\"tag_name\":\"v2.0.0\",\"html_url\":\"https://example.invalid/t\"}");
        assertNotNull(release);
        assertEquals("v2.0.0", release.version);
    }
}
