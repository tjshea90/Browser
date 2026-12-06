package app.kestrel.core.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageA11yTest {
    private fun snap(anyOn: Boolean = true, services: Int = 2, reader: Boolean = false) = PageA11y.Snapshot(anyOn, services, reader, windowContent = 2, allEvents = 2, readers = if (reader) 1 else 0)

    @Test fun theOwnersTabletAutomaticSwitchesTheEngineAccessibilityOff() {
        // two helper services on, touch exploration off (YT Lite's report head): the engine's accessibility is not needed and is switched off
        assertTrue(PageA11y.forceOff(PageA11y.AUTO, screenReader = false))
    }

    @Test fun aScreenReaderKeepsTheEngineAccessibilityOnInAutomatic() {
        assertFalse(PageA11y.forceOff(PageA11y.AUTO, screenReader = true))
    }

    @Test fun automaticSwitchesTheEngineAccessibilityOffEvenWhenNoServiceIsOnAtTheStart() {
        // AX1c (research/A11Y_REVIEWS_2026-12-03.md rows A2 and B5): GeckoView 161 follows Android's accessibility state LIVE, and the preference cannot be changed after the engine has started.
        // So a helper service switched on later (a call overlay used only while needed, a service Android restarted) would start the page accessibility mid-run if the start had left it free.
        // The rule therefore takes no "is any service on" input at all: there is nothing to pass, and nothing to get wrong.
        val rule = PageA11y::class.java.declaredMethods.filter { it.name == "forceOff" }
        assertEquals("one rule", 1, rule.size)
        assertEquals("inputs: the choice and whether a screen reader is on, nothing else", listOf(Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType), rule[0].parameterTypes.toList())
        assertTrue(PageA11y.forceOff(PageA11y.AUTO, screenReader = false))
    }

    @Test fun alwaysOnNeverAndAlwaysOffAlways() {
        for (reader in listOf(false, true)) {
            assertFalse("Always on writes nothing (reader=$reader)", PageA11y.forceOff(PageA11y.ON, reader))
            assertTrue("Always off always writes the preference (reader=$reader)", PageA11y.forceOff(PageA11y.OFF, reader))
        }
    }

    @Test fun aSavedNumberOutOfRangeIsReadAsTheNearestChoice() {
        assertEquals(PageA11y.AUTO, PageA11y.clamp(-5))
        assertEquals(PageA11y.OFF, PageA11y.clamp(9))
        assertEquals(PageA11y.CHOICES.size, PageA11y.MAX + 1)
        assertTrue("a wild saved mode behaves as a known one", PageA11y.forceOff(7, screenReader = true))   // 7 -> Always off
    }

    @Test fun theEnginePreferenceIsTheOneNamedInTheResearchNote() {
        assertEquals("accessibility.force_disabled", PageA11y.PREF)
    }

    @Test fun oneStartThatNeverSettledIsNotBlamedOnThePreference() {
        // start 1: wants the preference, no mark before it: in force, count 0
        val s1 = PageA11y.atStart(want = true, markLeft = false, fails = 0)
        assertTrue(s1.forceOff); assertEquals(0, s1.fails); assertFalse(s1.gaveUp)
        // start 2: start 1 left its mark (the first start after an install often ends by itself): still in force, count 1
        val s2 = PageA11y.atStart(want = true, markLeft = true, fails = s1.fails)
        assertTrue(s2.forceOff); assertEquals(1, s2.fails); assertFalse(s2.gaveUp)
        // start 3: start 2 settled (the mark is gone): the count starts again
        val s3 = PageA11y.atStart(want = true, markLeft = false, fails = s2.fails)
        assertTrue(s3.forceOff); assertEquals(0, s3.fails); assertFalse(s3.gaveUp)
    }

    @Test fun twoStartsInARowThatNeverSettledPutTheChoiceBackToAlwaysOn() {
        var fails = 0
        var plan = PageA11y.atStart(true, markLeft = false, fails = fails); fails = plan.fails
        plan = PageA11y.atStart(true, markLeft = true, fails = fails); fails = plan.fails      // start 2: start 1 left its mark
        assertTrue(plan.forceOff)
        plan = PageA11y.atStart(true, markLeft = true, fails = fails)                          // start 3: start 2 left its mark too
        assertTrue("it gave up", plan.gaveUp)
        assertFalse("and this start runs without the preference", plan.forceOff)
        assertEquals(0, plan.fails)
        assertEquals("a gave-up start is a start the person's browser can open", PageA11y.GIVE_UP_AFTER, 2)
    }

    @Test fun aStartThatDoesNotUseThePreferenceTestsNothingAboutIt() {
        val p = PageA11y.atStart(want = false, markLeft = true, fails = 1)
        assertFalse(p.forceOff); assertFalse(p.gaveUp); assertEquals(0, p.fails)
    }

    @Test fun anAbsurdSavedCountIsHandledAndNeverNegative() {
        val p = PageA11y.atStart(want = true, markLeft = true, fails = -9)
        assertEquals(1, p.fails); assertTrue(p.forceOff)
    }

    @Test fun theEngineStateWordsForTheUploadAndTheDigest() {
        assertEquals("off", PageA11y.engineState(anyOn = true, forcedOff = true))
        assertEquals("on", PageA11y.engineState(anyOn = true, forcedOff = false))
        assertEquals("none", PageA11y.engineState(anyOn = false, forcedOff = false))
        assertEquals("a forced start with no service is still 'off': the preference is in force", "off", PageA11y.engineState(anyOn = false, forcedOff = true))
    }

    @Test fun theDiagnosticsLineNamesCountsAndTheChoiceButNoService() {
        val text = PageA11y.healthText(PageA11y.AUTO, snap(), forcedOff = true, gaveUp = false)
        assertTrue(text, text.startsWith("mode=auto 2 accessibility services on"))
        assertTrue(text, text.contains("screen reader (touch exploration): no"))
        assertTrue(text, text.contains("engine accessibility OFF (accessibility.force_disabled=1)"))
        assertFalse("no names, no ids", text.contains("/") || text.contains("com.") || text.contains("@"))
        val reader = PageA11y.healthText(PageA11y.AUTO, snap(services = 1, reader = true), forcedOff = false, gaveUp = false)
        assertTrue(reader, reader.contains("1 accessibility service on") && reader.contains("touch exploration): yes") && reader.contains("engine accessibility ON"))
        val none = PageA11y.healthText(PageA11y.AUTO, snap(anyOn = false, services = 0), forcedOff = false, gaveUp = false)
        assertTrue(none, none.contains("no accessibility service is on") && none.contains("not needed"))
        val gave = PageA11y.healthText(PageA11y.ON, snap(), forcedOff = false, gaveUp = true)
        assertTrue(gave, gave.contains(PageA11y.GAVE_UP_NOTE))
    }

    @Test fun everyTextIsPlainAscii() {
        val texts = PageA11y.CHOICES + listOf(PageA11y.ABOUT, PageA11y.GAVE_UP_NOTE, PageA11y.PREF) +
            listOf(PageA11y.AUTO, PageA11y.ON, PageA11y.OFF).flatMap { m -> listOf(true, false).flatMap { off -> listOf(PageA11y.healthText(m, snap(), off, false), PageA11y.settingsNote(m, snap(), off)) } }
        for (t in texts) assertTrue("ASCII only: $t", t.all { it.code in 32..126 })
    }

    @Test fun settingsSaysWhatHappenedAndWhenAChangeTakesEffect() {
        val same = PageA11y.settingsNote(PageA11y.AUTO, snap(), runningOff = true)
        assertTrue(same, same.contains("started with its accessibility off") && !same.contains("Takes effect"))
        val changed = PageA11y.settingsNote(PageA11y.ON, snap(), runningOff = true)
        assertTrue("choosing Always on while it started off needs a restart: $changed", changed.contains("Takes effect the next time Kestrel starts"))
        // AX1c: Automatic with no service on and the engine started free (the choice was Always on, or a screen reader was on at the start): the preference is wanted now, so a restart is said
        val none = PageA11y.settingsNote(PageA11y.AUTO, snap(anyOn = false, services = 0), runningOff = false)
        assertTrue(none, none.contains("no accessibility service is on") && none.contains("started without the switch") && none.contains("Takes effect"))
        // and the common case after AX1c: no service on, the engine already started with the preference in force: nothing more to do
        val quiet = PageA11y.settingsNote(PageA11y.AUTO, snap(anyOn = false, services = 0), runningOff = true)
        assertTrue(quiet, quiet.contains("started with its accessibility off") && !quiet.contains("Takes effect"))
        // a screen reader at the start keeps Automatic from writing it, so a run that started off while one is on asks for a restart
        val reader = PageA11y.settingsNote(PageA11y.AUTO, snap(reader = true), runningOff = true)
        assertTrue(reader, reader.contains("Takes effect"))
    }

    /** VF2k (owner 2026-12-05: "it keeps showing i have 1 accessibility service on"): the Settings sentence names the service (on the screen only), says it is not Kestrel's and what it costs. */
    @Test fun settingsNamesTheServiceSaysItIsNotKestrelsAndWhatItCosts() {
        assertEquals("no service, no sentence", null, PageA11y.servicesNote(snap(anyOn = false, services = 0), emptyList(), true))
        val off = PageA11y.servicesNote(snap(services = 1), listOf("  Helper Button "), runningOff = true)!!
        assertTrue(off, off.contains("1 accessibility service switched on: Helper Button.") && off.contains("not part of Kestrel") && off.contains("cannot switch it off") && off.contains("costs the pages nothing"))
        val on = PageA11y.servicesNote(snap(services = 1), listOf("Helper Button"), runningOff = false)!!
        assertTrue(on, on.contains("costs processor time") && on.contains("Always off"))
        val many = PageA11y.servicesNote(snap(services = 7), listOf("A", "B", " ", "C", "D", "E", "F"), runningOff = true)!!
        assertTrue(many, many.contains("7 accessibility services switched on: A, B, C, D and 3 more."))
        val unnamed = PageA11y.servicesNote(snap(services = 2), emptyList(), runningOff = true)!!
        assertTrue("a service Android gave no label is counted, not named: $unnamed", unnamed.contains("2 accessibility services switched on. It is not part of Kestrel"))
        assertTrue("a long label is cut", PageA11y.servicesNote(snap(services = 1), listOf("x".repeat(200)), true)!!.contains("x".repeat(48) + "."))
    }

    @Test fun theSettingsTextAdmitsWhoLosesAndWhoKeeps() {
        assertTrue(PageA11y.ABOUT.contains("screen reader") && PageA11y.ABOUT.contains("Voice Access") && PageA11y.ABOUT.contains("Kestrel G only"))
        assertTrue("the faster choices say what they cost", PageA11y.CHOICES[PageA11y.OFF].contains("no screen reader can read pages"))
    }
}
