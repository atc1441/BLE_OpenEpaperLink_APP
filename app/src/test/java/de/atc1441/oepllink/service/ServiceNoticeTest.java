package de.atc1441.oepllink.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import de.atc1441.oepllink.R;
import de.atc1441.oepllink.core.App;
import de.atc1441.oepllink.core.OeplDisplay;
import de.atc1441.oepllink.oepl.OEPLPrefs;
import de.atc1441.oepllink.oepl.OEPLStatusStore;

/**
 * What the ongoing notification says, checked without a phone.
 * <p>
 * The figures are the point: how many panels have gone quiet, in which order they are named,
 * and that the line folded up in the shade leads with the complaint rather than with the time
 * of the next update. The wording itself is only checked where it carries a number.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ServiceNoticeTest {

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;

    private Context context;
    private long now;
    private final List<OeplDisplay> displays = new ArrayList<>();

    @Before
    public void emptyFlat() {
        context = ApplicationProvider.getApplicationContext();
        now = System.currentTimeMillis();
        displays.clear();
    }

    /** A display that was last heard from a given while ago. */
    private OeplDisplay display(final String name, final long heardAgo) {
        final String address = "AA:BB:CC:00:00:0" + displays.size();
        final OeplDisplay display = new OeplDisplay(address, name);
        App.getDeviceSpecificSharedPrefs(address).edit()
                .clear()
                .putLong(OEPLStatusStore.LAST_ADVERT_MILLIS, now - heardAgo)
                .commit();
        displays.add(display);
        return display;
    }

    private ServiceNotice notice() {
        return ServiceNotice.of(displays);
    }

    @Test
    public void nothingToReportWhenEveryPanelIsBeingHeard() {
        display("Flur", 5 * MINUTE);
        display("Kueche", 20 * MINUTE);
        final ServiceNotice notice = notice();
        assertEquals(2, notice.total);
        assertEquals(2, notice.fine);
        assertFalse(notice.anySilent());
        assertTrue(notice.silent.isEmpty());
    }

    @Test
    public void theQuietOnesAreCounted() {
        display("Flur", 5 * MINUTE);
        display("Kueche", 7 * HOUR);
        display("Garage", 4 * DAY);
        final ServiceNotice notice = notice();
        assertEquals(1, notice.fine);
        assertEquals(1, notice.quiet);
        assertEquals(1, notice.lost);
        assertTrue(notice.anyLost());
    }

    @Test
    public void theFoldedLineLeadsWithHowManyAreOffline() {
        display("Flur", 5 * MINUTE);
        display("Kueche", 7 * HOUR);
        display("Garage", 4 * DAY);
        final String line = notice().line(context);
        assertTrue(line, line.startsWith(context.getString(R.string.service_offline, 1)));
        assertTrue(line, line.contains(context.getString(R.string.service_quiet, 1)));
    }

    @Test
    public void withEverythingHeardTheLineIsJustTheState() {
        display("Flur", 5 * MINUTE);
        assertEquals(context.getString(R.string.service_idle), notice().line(context));
    }

    @Test
    public void theOpenedNoticeNamesTheQuietPanelsWorstFirst() {
        display("Flur", 5 * MINUTE);
        display("Kueche", 7 * HOUR);
        display("Garage", 4 * DAY);
        final String detail = notice().detail(context);
        assertTrue(detail, detail.contains("Garage"));
        assertTrue(detail, detail.contains("Kueche"));
        assertTrue(detail, detail.indexOf("Garage") < detail.indexOf("Kueche"));
        assertFalse(detail, detail.contains("Flur"));
    }

    @Test
    public void theOpenedNoticeCountsThemAsWell() {
        display("Flur", 5 * MINUTE);
        display("Kueche", 7 * HOUR);
        assertTrue(notice().detail(context)
                .contains(context.getString(R.string.service_counts, 1, 1, 0)));
    }

    @Test
    public void withNothingQuietThereIsNoCountToRead() {
        display("Flur", 5 * MINUTE);
        display("Kueche", 20 * MINUTE);
        final String detail = notice().detail(context);
        assertFalse(detail, detail.contains(context.getString(R.string.service_counts, 2, 0, 0)));
        assertTrue(detail, detail.startsWith(context.getString(R.string.service_idle)));
    }

    @Test
    public void pastFourNamesTheRestIsANumber() {
        for (int i = 0; i < 6; i++) {
            display("Panel" + i, (4 + i) * DAY);
        }
        final String detail = notice().detail(context);
        assertTrue(detail, detail.contains(context.getString(R.string.service_more, 2)));
    }

    @Test
    public void aPanelBeingWorkedOnRightNowIsNotAQuietOne() {
        final OeplDisplay working = display("Garage", 4 * DAY);
        working.setBusyTask("sending");
        final ServiceNotice notice = notice();
        assertFalse(notice.anySilent());
        assertEquals("Garage", notice.busyName);
        assertTrue(notice.line(context).contains("Garage"));
    }

    @Test
    public void theNextUpdateIsStillInThere() {
        display("Flur", 5 * MINUTE);
        App.getDeviceSpecificSharedPrefs(displays.get(0).getAddress()).edit()
                .putLong(OEPLStatusStore.NEXT_DUE_MILLIS, now + HOUR).commit();
        assertEquals(now + HOUR, notice().nextDue);
        assertTrue(notice().detail(context)
                .contains(context.getString(R.string.service_next, "").trim()));
    }

    @Test
    public void theSoonestOfSeveralIsTheOneShown() {
        display("Flur", MINUTE);
        display("Kueche", MINUTE);
        App.getDeviceSpecificSharedPrefs(displays.get(0).getAddress()).edit()
                .putLong(OEPLStatusStore.NEXT_DUE_MILLIS, now + 3 * HOUR).commit();
        App.getDeviceSpecificSharedPrefs(displays.get(1).getAddress()).edit()
                .putLong(OEPLStatusStore.NEXT_DUE_MILLIS, now + HOUR).commit();
        assertEquals(now + HOUR, notice().nextDue);
    }

    @Test
    public void theNewestPictureIsTheOneReported() {
        display("Flur", MINUTE);
        display("Kueche", MINUTE);
        App.getDeviceSpecificSharedPrefs(displays.get(0).getAddress()).edit()
                .putLong(OEPLPrefs.LAST_UPDATE_MILLIS, now - 3 * HOUR).commit();
        App.getDeviceSpecificSharedPrefs(displays.get(1).getAddress()).edit()
                .putLong(OEPLPrefs.LAST_UPDATE_MILLIS, now - 10 * MINUTE).commit();
        assertEquals(now - 10 * MINUTE, notice().lastPicture);
        assertTrue(notice().detail(context).contains(
                context.getString(R.string.service_last_picture, "").trim()));
    }

    @Test
    public void anEmptyCellIsWorthAWordToo() {
        display("Flur", MINUTE);
        App.getDeviceSpecificSharedPrefs(displays.get(0).getAddress()).edit()
                .putInt(OEPLPrefs.LAST_BATTERY_MV, 2300).commit();
        final ServiceNotice notice = notice();
        assertEquals(1, notice.lowBattery);
        assertTrue(notice.detail(context).contains(context.getResources()
                .getQuantityString(R.plurals.service_battery_low, 1, 1)));
    }

    @Test
    public void aFullCellIsNotReported() {
        display("Flur", MINUTE);
        App.getDeviceSpecificSharedPrefs(displays.get(0).getAddress()).edit()
                .putInt(OEPLPrefs.LAST_BATTERY_MV, 3000).commit();
        assertEquals(0, notice().lowBattery);
    }

    @Test
    public void theColourFollowsTheWorstPanel() {
        display("Flur", 5 * MINUTE);
        assertEquals(R.color.mark_working, notice().colour());
        display("Kueche", 7 * HOUR);
        assertEquals(R.color.mark_watch, notice().colour());
        display("Garage", 4 * DAY);
        assertEquals(R.color.mark_failing, notice().colour());
    }

    @Test
    public void noDisplaysAtAllIsNotAComplaint() {
        final ServiceNotice notice = ServiceNotice.of(Arrays.<OeplDisplay>asList());
        assertEquals(0, notice.total);
        assertFalse(notice.anySilent());
        assertEquals(context.getString(R.string.service_idle), notice.line(context));
        assertEquals(context.getString(R.string.service_idle), notice.detail(context));
    }
}
