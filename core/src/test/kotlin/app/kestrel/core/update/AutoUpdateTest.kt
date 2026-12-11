package app.kestrel.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoUpdateTest {
    private val h = 3600_000L
    private val m = 60_000L

    @Test fun aFirstEverLookIsDueAtOnce() {
        assertTrue(AutoUpdate.due(0L, 0L, 10 * h, AutoUpdate.LISTS_GAP_MS))
        assertTrue(AutoUpdate.due(0L, 0L, 10 * h, AutoUpdate.RELEASE_GAP_MS))
    }

    @Test fun aLookIsDueAfterThreeHoursNotBefore() {
        val ok = 100 * h
        assertFalse("1 hour after a good look", AutoUpdate.due(ok, 0L, ok + h, AutoUpdate.RELEASE_GAP_MS))
        assertFalse("2 h 59 min", AutoUpdate.due(ok, 0L, ok + 3 * h - m, AutoUpdate.LISTS_GAP_MS))
        assertTrue("3 hours", AutoUpdate.due(ok, 0L, ok + 3 * h, AutoUpdate.LISTS_GAP_MS))
        assertTrue("the old rule was a day (30 h for the lists): a look after 4 hours is new", AutoUpdate.due(ok, 0L, ok + 4 * h, AutoUpdate.RELEASE_GAP_MS))
    }

    @Test fun aFailedLookIsNotRepeatedEveryTimeTheAppComesToTheFront() {
        val ok = 100 * h; val now = ok + 10 * h
        assertFalse("the last good look is old but a try began 5 minutes ago", AutoUpdate.due(ok, now - 5 * m, now, AutoUpdate.LISTS_GAP_MS))
        assertTrue("30 minutes after the try", AutoUpdate.due(ok, now - 30 * m, now, AutoUpdate.LISTS_GAP_MS))
    }

    @Test fun aClockThatWentBackwardsDoesNotBlockLooksForever() {
        assertTrue(AutoUpdate.due(lastOkMs = 500 * h, lastTryMs = 0L, nowMs = 100 * h, gapMs = AutoUpdate.RELEASE_GAP_MS))
        assertTrue(AutoUpdate.due(lastOkMs = 0L, lastTryMs = 500 * h, nowMs = 100 * h, gapMs = AutoUpdate.RELEASE_GAP_MS))
    }

    @Test fun theNumbersAreWhatTheOwnersAskNeeds() {
        assertEquals(3 * h, AutoUpdate.RELEASE_GAP_MS); assertEquals(3 * h, AutoUpdate.LISTS_GAP_MS)
        assertTrue("the first page comes first: the list look waits a little, but not the old 90 s", AutoUpdate.LISTS_DELAY_MS in 5_000L..60_000L)
    }

    @Test fun agoSaysItInPlainWords() {
        val now = 10_000_000_000L
        assertEquals("never", AutoUpdate.ago(0L, now))
        assertEquals("just now", AutoUpdate.ago(now - 30_000L, now))
        assertEquals("just now", AutoUpdate.ago(now + 5_000L, now))
        assertEquals("12 min ago", AutoUpdate.ago(now - 12 * 60_000L, now))
        assertEquals("5 h ago", AutoUpdate.ago(now - 5 * 3_600_000L, now))
        assertEquals("2 d ago", AutoUpdate.ago(now - 49 * 3_600_000L, now))
    }

    @Test fun theDiagnosticsLineSaysWhatRanAndWhatIsSwitchedOff() {
        val now = 10_000_000_000L
        val on = AutoUpdate.line(now, now - 3_600_000L, now - 7_200_000L, "up to date", true, true, 0)
        assertTrue(on, on.contains("last good look 1 h ago") && on.contains("last looked 2 h ago") && on.contains("now: up to date") && on.contains("daily background job daily"))
        val off = AutoUpdate.line(now, 0L, 0L, "not looked yet", false, false, 2)
        assertTrue(off, off.contains("never") && off.contains("OFF in Settings") && off.contains("OFF (manual)"))
    }
}
