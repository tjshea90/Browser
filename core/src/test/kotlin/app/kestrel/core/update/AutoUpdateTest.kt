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
}
