package app.kestrel.core.gfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawTrialTest {
    @Test fun offWritesNothing() {
        assertTrue(DrawTrial.lines(0).isEmpty())
        assertTrue(DrawTrial.overrides(0).isEmpty())
        assertTrue(DrawTrial.lines(-3).isEmpty())
    }

    @Test fun levelOneTurnsTheMaliPathsOffAndNeverSwitchesOnCpuDrawing() {
        val m = DrawTrial.lines(1).toMap()
        assertEquals("false", m["gfx.webrender.use-optimized-shaders"])
        assertEquals("true", m["gfx.webrender.draw-calls-for-texture-copy"])
        assertEquals("false", m["gfx.webrender.program-binary-disk"])
        assertFalse(m.containsKey("gfx.webrender.software"))
        assertFalse(m.containsKey("layers.gpu-process.enabled"))
        assertTrue(DrawTrial.overrides(1).isEmpty())
    }

    @Test fun levelTwoAlsoDropsTheHelperProcessAndTheShaderPrecompile() {
        val m = DrawTrial.lines(2).toMap()
        assertEquals("false", m["layers.gpu-process.enabled"])
        assertEquals(setOf("gfx.webrender.use-optimized-shaders", "gfx.webrender.draw-calls-for-texture-copy", "gfx.webrender.program-binary-disk", "layers.gpu-process.enabled"), m.keys)
        assertEquals(listOf("gfx.webrender.precache-shaders" to "false"), DrawTrial.overrides(2))
        assertTrue(DrawTrial.lines(9).size == DrawTrial.lines(2).size)      // a number past the top acts as the top
    }

    @Test fun softwareDrawingCountsOnlyWhileNoTrialRuns() {
        assertTrue(DrawTrial.softwareDrawing(true, 0))
        assertFalse(DrawTrial.softwareDrawing(true, 1))
        assertFalse(DrawTrial.softwareDrawing(true, 2))
        assertFalse(DrawTrial.softwareDrawing(false, 0))
    }

    @Test fun oneStartThatLeftItsMarkNeverEndsTheTrialButTwoInARowDo() {
        // VF2h (owner 2026-12-05: "every time i restart kestrel, it goes back to processor mode"): the old rule ended the trial after ONE start that did not settle
        val first = DrawTrial.atStart(1, markLeft = true, fails = 0)
        assertFalse("one start that ended early is not a failed driver", first.switchOff)
        assertEquals(1, first.fails)
        val second = DrawTrial.atStart(1, markLeft = true, fails = first.fails)
        assertTrue("two in a row are", second.switchOff)
        assertEquals("the count starts again once it has acted", 0, second.fails)
        assertEquals("GIVE_UP_AFTER is the number the rule uses", 2, DrawTrial.GIVE_UP_AFTER)
    }

    @Test fun aCleanEndingBetweenTwoEarlyEndsResetsTheCount() {
        var fails = DrawTrial.atStart(1, markLeft = true, fails = 0).fails       // start 1 ended hard
        fails = DrawTrial.atStart(1, markLeft = false, fails = fails).fails      // start 2 found no mark: start 1 had ended in an ordinary way, or steadied
        assertEquals(0, fails)
        val third = DrawTrial.atStart(1, markLeft = true, fails = fails)         // start 3 found the mark of start 2
        assertFalse("a single hard end after clean ones does not end the trial", third.switchOff)
        assertEquals(1, third.fails)
    }

    @Test fun noTrialMeansNothingToEndAndNothingToCount() {
        val p = DrawTrial.atStart(0, markLeft = true, fails = 5)
        assertFalse(p.switchOff); assertEquals(0, p.fails)
        assertFalse(DrawTrial.atStart(1, markLeft = false, fails = 9).switchOff)       // a stale count never ends it without a mark
        assertEquals(1, DrawTrial.atStart(2, markLeft = true, fails = -7).fails)      // a wild saved count counts as none
    }

    @Test fun anEarlyCrashEndsTheTrialButALateOneDoesNot() {
        assertTrue(DrawTrial.crashEndsTrial(1, 20_000L))
        assertTrue(DrawTrial.crashEndsTrial(2, DrawTrial.EARLY_CRASH_MS - 1))
        assertFalse(DrawTrial.crashEndsTrial(1, DrawTrial.EARLY_CRASH_MS))
        assertFalse(DrawTrial.crashEndsTrial(0, 1_000L))
        assertFalse(DrawTrial.crashEndsTrial(1, -1L))   // an unknown start time never ends it
    }

    @Test fun everyNameIsListedOnceForTheReadBack() {
        assertEquals(DrawTrial.names.size, DrawTrial.names.toSet().size)
        assertTrue(DrawTrial.names.contains("gfx.webrender.precache-shaders"))
        assertTrue(DrawTrial.names.all { it.startsWith("gfx.webrender.") || it.startsWith("layers.") })
    }

    @Test fun labelsAreWords() {
        assertEquals("off", DrawTrial.label(0))
        assertTrue(DrawTrial.label(1).contains("hardware"))
        assertTrue(DrawTrial.label(2).contains("no helper"))
    }
}
