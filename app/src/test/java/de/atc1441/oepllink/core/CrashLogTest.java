package de.atc1441.oepllink.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The copy the app keeps of its own crashes.
 * <p>
 * A crash in an app that works in the background happens where nobody is looking, and Android's
 * own copy of it needs a cable to read and is thrown away after a few days. So the app keeps its
 * own, and what has to hold is that the trace is in it, that it says which thread and which
 * version, that the newest one is first, and that the file cannot grow without end.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CrashLogTest {

    private Context context;

    @Before
    public void nothingKeptYet() {
        context = App.getContext();
        CrashLog.clear(context);
        assertFalse(CrashLog.has(context));
    }

    @Test
    public void aCrashIsKeptWithEnoughToActOnIt() {
        final Throwable thrown = new IllegalStateException("something gave way");
        CrashLog.record(context, new Thread("ble-AA:BB:CC:00:00:01"), thrown);

        assertTrue(CrashLog.has(context));
        final String kept = CrashLog.read(context);
        assertTrue(kept, kept.contains("IllegalStateException"));
        assertTrue(kept, kept.contains("something gave way"));
        assertTrue(kept, kept.contains("ble-AA:BB:CC:00:00:01"));
        assertTrue(kept, kept.contains("android:"));
        assertTrue(kept, kept.contains("app:"));
        assertTrue(CrashLog.when(context) > 0);
    }

    @Test
    public void theNewestOneIsRead() {
        CrashLog.record(context, Thread.currentThread(), new RuntimeException("the older one"));
        CrashLog.record(context, Thread.currentThread(), new RuntimeException("the newer one"));
        final String kept = CrashLog.read(context);
        assertTrue(kept.contains("the older one"));
        assertTrue(kept.indexOf("the newer one") < kept.indexOf("the older one"));
    }

    @Test
    public void aCrashIsAnnouncedUntilItHasBeenLookedAt() {
        CrashLog.record(context, Thread.currentThread(), new RuntimeException("look at me"));
        assertFalse(CrashLog.acknowledged(context));
        CrashLog.acknowledge(context);
        assertTrue(CrashLog.acknowledged(context));
        // and the report itself stays, which is what makes it worth sending on later
        assertTrue(CrashLog.has(context));
    }

    @Test
    public void theFileDoesNotGrowWithoutEnd() {
        for (int i = 0; i < 400; i++) {
            CrashLog.record(context, Thread.currentThread(),
                    new RuntimeException("crash number " + i));
        }
        final String kept = CrashLog.read(context);
        assertTrue(kept.length() + " bytes", kept.length() <= 64 * 1024);
        // the newest is still the one at the top
        assertTrue(kept.contains("crash number 399"));
        assertFalse(kept.contains("crash number 0\n"));
    }

    @Test
    public void clearingItLeavesNothingBehind() {
        CrashLog.record(context, Thread.currentThread(), new RuntimeException("gone soon"));
        CrashLog.clear(context);
        assertFalse(CrashLog.has(context));
        assertEquals("", CrashLog.read(context));
        assertEquals(0, CrashLog.when(context));
    }
}
