package app.kestrel.browser.data

import app.kestrel.core.gfx.DrawGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** VF2f-1 (owner 2026-12-05: "Make the graphics card the default"): what a fresh install draws with, and what an older saved choice keeps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DrawDefaultTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val p get() = Prefs.get(app)
    // Prefs is a process-wide singleton that keeps the SharedPreferences of the first application a test run created: the test edits the very object it reads from
    private fun raw(): android.content.SharedPreferences = Prefs::class.java.getDeclaredField("sp").also { it.isAccessible = true }.get(p) as android.content.SharedPreferences

    @Test fun aFreshInstallDrawsWithTheGraphicsChipWithTheFixes() {
        raw().edit().clear().commit()
        assertFalse(p.labSoft)
        assertEquals(1, p.drawTrial)
        assertEquals(DrawGuard.Mode.FIXES, DrawGuard.mode(p.labSoft, p.drawTrial))
        assertEquals("Settings shows the graphics chip", 1, DrawGuard.choiceOf(p.labSoft, p.drawTrial))
    }

    @Test fun anOlderInstallThatSavedTheProcessorKeepsTheProcessor() {
        raw().edit().clear().putBoolean("lab_soft", true).commit()   // the old Software drawing switch wrote only this
        assertEquals(0, p.drawTrial)
        assertEquals(DrawGuard.Mode.PROCESSOR, DrawGuard.mode(p.labSoft, p.drawTrial))
    }

    @Test fun aSavedChoiceWinsOverTheDefault() {
        raw().edit().clear().commit()
        val (soft, trial) = DrawGuard.valuesOf(0)       // the Settings choice "The processor"
        p.labSoft = soft; p.drawTrial = trial
        assertEquals(DrawGuard.Mode.PROCESSOR, DrawGuard.mode(p.labSoft, p.drawTrial))
        val (soft1, trial1) = DrawGuard.valuesOf(1)     // and back to the graphics chip
        p.labSoft = soft1; p.drawTrial = trial1
        assertEquals(DrawGuard.Mode.FIXES, DrawGuard.mode(p.labSoft, p.drawTrial))
        // a trial that switched itself off lands on the processor and stays there until the person chooses again
        p.drawTrial = 0; p.labSoft = DrawGuard.TRIAL_FALLBACK_SOFT
        assertEquals(DrawGuard.Mode.PROCESSOR, DrawGuard.mode(p.labSoft, p.drawTrial))
    }

    @Test fun lighterMotionIsOffUntilTheOwnerTurnsItOn() {
        raw().edit().clear().commit()
        assertFalse(p.lightMotion)
        p.lightMotion = true
        assertEquals(true, p.lightMotion)
    }
}
