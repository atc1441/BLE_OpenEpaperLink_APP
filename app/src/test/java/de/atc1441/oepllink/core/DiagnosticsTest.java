package de.atc1441.oepllink.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.ApplicationExitInfo;
import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * What the report has to contain, because it is the only thing that comes back from a phone
 * that is not here.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DiagnosticsTest {

    private Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    @Test
    public void theReportSaysWhatItIsAndWhatIsRunning() {
        final String report = Diagnostics.build(context());
        assertTrue(report.contains("BLE OpenEPaperLink diagnostic report"));
        assertTrue(report.contains("written: "));
        assertTrue(report.contains("app: "));
        assertTrue(report.contains("android: "));
        assertTrue(report.contains("phone: "));
        assertTrue(report.contains("bluetooth: "));
        assertTrue(report.contains("== how earlier runs of the app ended"));
        assertTrue(report.contains("== crashes the app recorded"));
        assertTrue(report.contains("== the app's own log"));
    }

    @Test
    public void aKeptCrashTravelsInTheReport() {
        CrashLog.clear(context());
        CrashLog.record(context(), Thread.currentThread(),
                new IllegalStateException("the display went away"));
        final String report = Diagnostics.build(context());
        assertTrue(report.contains("the display went away"));
        assertTrue(report.contains("IllegalStateException"));
        CrashLog.clear(context());
    }

    @Test
    public void withNoCrashTheReportStillStands() {
        CrashLog.clear(context());
        final String report = Diagnostics.build(context());
        assertTrue(report.contains("== crashes the app recorded (newest first) ==\nnone."));
        // The point of the whole thing: a report exists even when nothing threw, because the
        // way this app disappears most often throws nothing at all.
        assertTrue(report.length() > 300);
    }

    @Test
    public void theFileNameSaysWhatItIsAndWhen() {
        final String name = Diagnostics.fileName();
        assertTrue(name.startsWith("ble-openepaperlink-"));
        assertTrue(name.endsWith(".report.txt"));
        assertFalse(name.contains(" "));
    }

    @Test
    public void anOrdinaryStopIsNotWorthTelling() {
        final Diagnostics.Exit updated = new Diagnostics.Exit(1L,
                ApplicationExitInfo.REASON_PACKAGE_UPDATED, 0, 100, "app updated");
        assertFalse(updated.wentWrong());
        assertFalse(updated.worthTelling());

        final Diagnostics.Exit asked = new Diagnostics.Exit(1L,
                ApplicationExitInfo.REASON_USER_REQUESTED, 0, 125, "force stop");
        assertFalse(asked.worthTelling());
    }

    @Test
    public void aKillWhileTheAppWasWorkingIsWorthTelling() {
        // This is the one from the 29th: SIGKILL while the foreground service was up, which is
        // what the person sees as the app vanishing on its own.
        final Diagnostics.Exit killed = new Diagnostics.Exit(1L,
                ApplicationExitInfo.REASON_SIGNALED, 9, 125, null);
        assertTrue(killed.wentWrong());
        assertTrue(killed.worthTelling());
        assertTrue(killed.summary().contains("SIGKILL"));
        assertTrue(killed.summary().contains("foreground service"));
    }

    @Test
    public void aKilledCachedProcessIsJustHowThePhoneWorks() {
        final Diagnostics.Exit cached = new Diagnostics.Exit(1L,
                ApplicationExitInfo.REASON_OTHER, 0, 400, "empty for 30 minutes");
        assertTrue(cached.wentWrong());
        assertFalse(cached.worthTelling());
    }

    @Test
    public void aCrashIsWorthTellingWhateverTheAppWasDoing() {
        final Diagnostics.Exit crash = new Diagnostics.Exit(1L,
                ApplicationExitInfo.REASON_CRASH, 1, 400, "crash");
        assertTrue(crash.worthTelling());
        final Diagnostics.Exit anr = new Diagnostics.Exit(1L,
                ApplicationExitInfo.REASON_ANR, 0, 125, "Input dispatching timed out");
        assertTrue(anr.worthTelling());
        assertTrue(anr.summary().contains("not responding"));
        final Diagnostics.Exit memory = new Diagnostics.Exit(1L,
                ApplicationExitInfo.REASON_LOW_MEMORY, 0, 400, null);
        assertTrue(memory.worthTelling());
    }
}
