package app.kestrel.core.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollBoostTest {
    private val t0 = 100_000L

    @Test fun offByDefaultMeansNothingRuns() {
        assertFalse(ScrollBoostRule.wanted(enabled = false, now = t0, since = t0, fingerDown = true, lastActive = t0, constrained = false))
    }

    @Test fun aFingerDraggingKeepsItRunning() {
        assertTrue(ScrollBoostRule.wanted(true, t0 + 5_000, t0, fingerDown = true, lastActive = t0 + 4_900, constrained = false))
        assertTrue("a finger held still on the glass is still a finger down", ScrollBoostRule.wanted(true, t0 + 9_000, t0, true, t0 + 1_000, false))
    }

    @Test fun theGlideAfterTheFingerLiftsIsCoveredForOneAndAHalfSecondsOnly() {
        assertTrue(ScrollBoostRule.wanted(true, t0 + 3_000, t0, fingerDown = false, lastActive = t0 + 2_000, constrained = false))
        assertTrue(ScrollBoostRule.wanted(true, t0 + 2_000 + ScrollBoostRule.FLING_MS, t0, false, t0 + 2_000, false))
        assertFalse(ScrollBoostRule.wanted(true, t0 + 2_001 + ScrollBoostRule.FLING_MS, t0, false, t0 + 2_000, false))
    }

    @Test fun noScrollInProgressMeansNothing() {
        assertFalse(ScrollBoostRule.wanted(true, t0, since = 0L, fingerDown = true, lastActive = t0, constrained = false))
    }

    @Test fun aHeldFingerCannotKeepACoreSpinningPastTheCap() {
        assertTrue(ScrollBoostRule.wanted(true, t0 + ScrollBoostRule.CAP_MS - 1, t0, true, t0 + ScrollBoostRule.CAP_MS - 5, false))
        assertFalse(ScrollBoostRule.wanted(true, t0 + ScrollBoostRule.CAP_MS, t0, true, t0 + ScrollBoostRule.CAP_MS - 5, false))
    }

    @Test fun batterySaverAndHeatStopIt() {
        assertFalse(ScrollBoostRule.wanted(true, t0 + 100, t0, true, t0 + 100, constrained = true))
        assertTrue(ScrollBoostRule.constrained(powerSave = true, thermalStatus = 0))
        assertTrue(ScrollBoostRule.constrained(powerSave = false, thermalStatus = ScrollBoostRule.THERMAL_STOP))
        assertTrue(ScrollBoostRule.constrained(powerSave = false, thermalStatus = 4))
        assertFalse("light thermal status (1) is not warm enough to stop it", ScrollBoostRule.constrained(powerSave = false, thermalStatus = 1))
        assertFalse(ScrollBoostRule.constrained(powerSave = false, thermalStatus = 0))
    }

    @Test fun theClockStatsAverageAndSeparateTheTwoGroups() {
        val s = ScrollClockStats()
        assertEquals("nothing read yet", 0, s.total()); assertTrue(s.numbers().isEmpty()); assertTrue(s.line().contains("no scroll start was read yet"))
        assertTrue(s.add(false, 850_000, 1_100_000, 2_001_000))
        assertTrue(s.add(false, 1_350_000, 1_300_000, 2_001_000))
        assertTrue(s.add(true, 2_001_000, 2_001_000, 2_001_000))
        assertEquals(3, s.total())
        val n = s.numbers()
        assertEquals(2L, n["scrollClkN"]); assertEquals(1100L, n["scrollClkStart"]); assertEquals(1200L, n["scrollClkLater"]); assertEquals(1L, n["scrollClkSlow"])   // 850 MHz is under 60 % of 2001 (1200 MHz); 1350 is not
        assertEquals(1L, n["scrollClkOnN"]); assertEquals(2001L, n["scrollClkOnStart"]); assertEquals(0L, n["scrollClkOnSlow"]); assertEquals(2001L, n["scrollClkTop"])
    }

    @Test fun readingsThatMakeNoSenseAreDropped() {
        val s = ScrollClockStats()
        assertFalse(s.add(false, 0, 1_000_000, 2_000_000)); assertFalse(s.add(false, 1_000_000, 0, 2_000_000)); assertFalse(s.add(false, 1_000_000, 1_000_000, 0))
        assertFalse("a clock far above the chip's top clock is a wrong read", s.add(false, 9_000_000, 1_000_000, 2_000_000))
        assertEquals(0, s.total())
    }

    @Test fun theLineSaysOnlyWhatWasRead() {
        val s = ScrollClockStats()
        s.add(false, 1_000_000, 1_200_000, 2_000_000)
        val one = s.line()
        assertTrue(one, one.contains("experiment off: 1 scroll, the clock at the first move 1000 MHz on average") && !one.contains("experiment on"))
        s.add(true, 2_000_000, 2_000_000, 2_000_000)
        val two = s.line()
        assertTrue(two, two.contains("experiment on: 1 scroll") && two.contains("the chip's top clock is 2000 MHz"))
        assertTrue("ASCII only", two.all { it.code in 32..126 })
    }
}
