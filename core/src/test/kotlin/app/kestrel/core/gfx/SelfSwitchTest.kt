package app.kestrel.core.gfx

import app.kestrel.core.a11y.PageA11y
import app.kestrel.core.livediag.DiagPolicy
import app.kestrel.core.livediag.DiagScrub
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * DSW1 (owner 2026-12-12: "I never changed drawing to the processor. It must have been either an auto tune test or update"; research/SELF_SWITCH_2026-12-12.md). Between the 00:08 and 06:31 UTC uploads
 * the tablet's saved lab_soft went false -> true, draw_trial 1 -> 0 and a11y_mode 2 -> 1: both start safety nets at once, told to nobody.
 */
class SelfSwitchTest {
    private val twoStarts = "two starts in a row with 'hardware drawing, fixes' ended while the app was in front, before the engine had drawn for 15 seconds, so it was switched off"

    @Test fun dsw1aTheTabletOf20261212GetsOneMessageForBothSwitchesAndTheButtonPutsBothBack() {
        val n = SelfSwitch.notice(labSoft = true, trial = 0, drawWhy = twoStarts, drawNote = "the graphics chip stopped drawing steadily ($twoStarts); ...", a11yMode = PageA11y.ON,
            a11yWhy = PageA11y.GAVE_UP_NOTE, switchedAt = 0L, toldKey = "")
        assertNotNull("the switch that happened under alpha155 (no time kept) is told too", n); n!!
        assertTrue(n.drawing && n.a11y)
        assertEquals("Kestrel changed two settings by itself", n.title)
        val text = n.lines.joinToString(" ")
        assertTrue("names the processor and what it costs", text.contains("PROCESSOR") && text.contains("33 against 64"))
        assertTrue("names the reason in Kestrel's own words", text.contains("Two starts in a row with 'hardware drawing, fixes' ended"))
        assertTrue("names the accessibility switch", text.contains("Always on") && text.contains("Two starts in a row with the engine's accessibility switched off"))
        val b = SelfSwitch.putBack(n, before = -1)
        assertEquals("drawing goes back to the graphics chip with the fixes", DrawGuard.Mode.FIXES, DrawGuard.mode(b.labSoft, b.trial))
        assertEquals("a choice from before alpha159 is not known: Automatic (switched off while no screen reader is on, like Always off here)", PageA11y.AUTO, b.a11yMode)
    }

    @Test fun dsw1aTheChoiceFromBeforeTheSwitchComesBackAndAlwaysOnIsNeverABefore() {
        val n = SelfSwitch.notice(false, 1, "", "", PageA11y.ON, PageA11y.GAVE_UP_NOTE, 5L, "")!!
        assertFalse("drawing did not switch", n.drawing)
        assertEquals("Kestrel changed a setting by itself", n.title)
        assertEquals(PageA11y.OFF, SelfSwitch.putBack(n, before = PageA11y.OFF).a11yMode)
        assertEquals(PageA11y.AUTO, SelfSwitch.putBack(n, before = PageA11y.ON).a11yMode)
        val d = SelfSwitch.notice(true, 0, twoStarts, "", PageA11y.OFF, "", 5L, "")!!
        assertNull("no accessibility switch: the button leaves that choice alone", SelfSwitch.putBack(d, PageA11y.OFF).a11yMode)
    }

    @Test fun dsw1aTheOwnersOwnChoicesAreNeverToldAsASwitch() {
        assertNull("the processor chosen in Settings (no reason kept)", SelfSwitch.notice(true, 0, "", "", PageA11y.OFF, "", 0L, ""))
        assertNull("Always on chosen in Settings", SelfSwitch.notice(false, 1, "", "", PageA11y.ON, "", 0L, ""))
        assertNull("the chip draws: an old reason or the leave-plain note is no switch to the processor", SelfSwitch.notice(false, 1, twoStarts, DrawGuard.LEFT_PLAIN_NOTE, PageA11y.AUTO, "", 0L, ""))
        assertNull("an old accessibility reason while the choice is not Always on", SelfSwitch.notice(false, 1, "", "", PageA11y.OFF, PageA11y.GAVE_UP_NOTE, 0L, ""))
    }

    @Test fun dsw1aAnAnsweredSwitchIsNotAskedAgainButALaterSwitchWithTheSameReasonIs() {
        val first = SelfSwitch.notice(true, 0, twoStarts, "", PageA11y.OFF, "", 1000L, "")!!
        assertNull(SelfSwitch.notice(true, 0, twoStarts, "", PageA11y.OFF, "", 1000L, first.key))
        val later = SelfSwitch.notice(true, 0, twoStarts, "", PageA11y.OFF, "", 2000L, first.key)
        assertNotNull(later); assertNotEquals(first.key, later!!.key)
    }

    @Test fun dsw1aTheTwoFingerTapFallBackIsToldWithItsNote() {
        val note = "you reported parts of pages missing twice in 3 days while the graphics chip drew, so Kestrel draws with the processor from the next start"
        val n = SelfSwitch.notice(true, 0, "", note, PageA11y.OFF, "", 7L, "")!!
        assertTrue(n.drawing && n.lines[0].contains("You reported parts of pages missing"))
    }

    @Test fun dsw1bTheUploadNamesTheChoicesAndWhyTheyChanged() {
        val l = SelfSwitch.diagLine(true, 0, twoStarts, "", PageA11y.ON, PageA11y.GAVE_UP_NOTE)
        assertTrue(l, l.startsWith("Choices: drawing=processor (switched by itself: two starts in a row") && l.contains("; page accessibility=on (switched by itself: two starts"))
        assertEquals("Choices: drawing=graphics chip with fixes; page accessibility=off", SelfSwitch.diagLine(false, 1, "", "", PageA11y.OFF, ""))
        assertNotNull("the scrubber keeps the line", DiagScrub.line("+1.000s " + l))
    }

    @Test fun dsw1bAutoTuneAndPaintFallBackLinesReachTheUploadButNotThePageAddresses() {
        for (e in listOf("restart", "finish", "start", "pause", "guard", "page-died", "wedged")) assertTrue("opt $e", DiagPolicy.allows("opt", e))
        assertTrue(DiagPolicy.allows("paint", "fallback")); assertTrue(DiagPolicy.allows("paint", "report"))
        assertFalse("the lab page loads stay out", DiagPolicy.allows("opt", "load")); assertFalse(DiagPolicy.allows("opt", "sample")); assertFalse(DiagPolicy.allows("opt", "view"))
        assertNotNull(DiagScrub.line("+12.345s opt restart round 2 of 8: stylo2 (s:lab_gcpar=1 layout.css.stylo-threads=2)"))
        assertNotNull(DiagScrub.line("+2.000s opt finish status=DONE final=s:draw_trial=1;s:lab_bytecode=1"))
    }

    private fun source(path: String): String = listOf(path, "../$path").map { File(it) }.first { it.exists() }.readText()

    @Test fun dsw1cAnOrdinaryEndIsNeverAFailedStart() {
        val life = source("app/src/main/kotlin/app/kestrel/browser/ProcessLife.kt")
        val exit = life.substring(life.indexOf("private fun exitIfIdle"), life.indexOf("Process.killProcess(Process.myPid())"))
        assertTrue("ProcessLife's own exit takes away the marks THIS process set, before the kill", exit.contains("endStartMarksNow(onlyThisProcess = true)"))
        assertTrue("and keeps the journal's last lines", exit.contains("LiveDiag.saveNow()"))
        val restart = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/ProcessRestart.kt")
        assertTrue("a restart on purpose writes the cleared marks to disk (commit)", restart.contains("endStartMarksNow()") && !restart.contains("p.drawTrialStart = 0L; p.a11yStart = 0L"))
        assertTrue(restart.contains("LiveDiag.saveNow(); Process.killProcess"))
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue(prefs.substring(prefs.indexOf("fun endStartMarksNow")).substringBefore("\n    }").contains(".commit()"))
        val runner = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt")
        assertTrue("the Auto-tune screen's drawn test page settles the start", runner.contains("GeckoPrefs.startSettled(prefs, \"the Auto-tune screen drew a test page\")"))
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        assertTrue("a self-switch saves its line at once and keeps the choice from before", gp.contains("p.a11yBefore = p.a11yMode") && gp.split("LiveDiag.saveSoon()").size >= 3)
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the browser asks once", act.contains("SelfSwitch.notice(prefs.labSoft, prefs.drawTrial, prefs.drawTrialWhy, prefs.drawNote, prefs.a11yMode, prefs.a11yWhy, prefs.selfSwitchAt, prefs.selfSwitchTold)"))
        assertTrue("LDR1: a run that only waits, with the person's settings back, does not keep the message away", gp.contains("OptimizerStore.load(ctx)?.holdsSettings == true"))
        assertTrue("not during an Auto-tune run", act.substring(act.indexOf("private fun maybeShowSelfSwitch")).substringBefore("val n =").contains("GeckoPrefs.autoTuneActive(applicationContext)"))
    }
}
