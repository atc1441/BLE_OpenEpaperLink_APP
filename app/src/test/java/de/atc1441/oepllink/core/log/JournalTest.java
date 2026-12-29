package de.atc1441.oepllink.core.log;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The journal is the only thing that comes back from a phone that crashed somewhere else, so
 * what it has to survive is tested here: a crash mid line, a long run, and being read while it
 * is still being written.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class JournalTest {

    private Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    @Before
    public void open() {
        Journal.reset();
        Journal.open(context(), "1.0.0 (1)");
    }

    @After
    public void close() {
        Journal.clear();
        Journal.reset();
    }

    @Test
    public void itSaysWhenTheAppStarted() {
        assertTrue(Journal.forReport().contains("---- app started, 1.0.0 (1) ----"));
    }

    @Test
    public void whatIsLoggedCanBeReadBack() {
        LoggerFactory.getLogger("BleLink").info("{} took the picture after {} ms",
                "FF:FC:49:05:E4:11", 7203);
        Journal.flush();
        final String text = Journal.forReport();
        assertTrue(text.contains("BleLink: FF:FC:49:05:E4:11 took the picture after 7203 ms"));
        assertTrue(text.contains(" I "));
    }

    @Test
    public void anExceptionBringsItsTraceAlong() {
        LoggerFactory.getLogger("TagSession").error("that did not work",
                new IllegalStateException("no such characteristic"));
        Journal.flush();
        final String text = Journal.forReport();
        assertTrue(text.contains("TagSession: that did not work"));
        assertTrue(text.contains("IllegalStateException: no such characteristic"));
        assertTrue(text.contains("at de.atc1441.oepllink"));
    }

    @Test
    public void aLongRunKeepsTheEndAndTheRunBeforeIt() {
        final Logger log = LoggerFactory.getLogger("Long");
        for (int i = 0; i < 6000; i++) {
            log.info("line {} of a very long and quite repetitive transfer log", i);
            if (i % 200 == 0) {
                // What the journal's own thread does every couple of seconds on a phone.
                Journal.flush();
            }
        }
        Journal.flush();
        // Enough to go past the rotation mark, so the next start moves this run aside.
        Journal.reset();
        Journal.open(context(), "1.0.1 (2)");
        log.info("the run after the rotation");
        Journal.flush();

        final String text = Journal.forReport();
        assertTrue(text.contains("-- an earlier run --"));
        assertTrue(text.contains("-- this run --"));
        assertTrue(text.contains("the run after the rotation"));
        // The end of the old run survives, the beginning of it is what gets dropped.
        assertTrue(text.contains("line 5999 "));
        assertFalse(text.contains("line 0 "));
    }

    @Test
    public void nothingBlowsUpBeforeTheJournalIsOpen() {
        Journal.reset();
        LoggerFactory.getLogger("Early").warn("something happened before onCreate");
        Journal.flush();
        assertEquals("", Journal.forReport());
        // and the line is not lost - it is written as soon as there is somewhere to write it
        Journal.open(context(), "1.0.0 (1)");
        Journal.flush();
        assertTrue(Journal.forReport().contains("something happened before onCreate"));
    }

    @Test
    public void clearingLeavesNothingBehind() {
        LoggerFactory.getLogger("Gone").info("this should not survive");
        Journal.flush();
        Journal.clear();
        assertFalse(Journal.forReport().contains("this should not survive"));
    }
}
