package app.kestrel.core

import app.kestrel.core.clear.ClearDataFlow
import app.kestrel.core.clear.ClearKinds
import app.kestrel.core.clear.KeepSites
import app.kestrel.core.clear.KeepStore
import app.kestrel.core.clear.ProfileScan
import app.kestrel.core.clear.SiteClearer
import app.kestrel.core.filter.Psl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CLR1 + CLR2: what "Clear browsing data" asks the engine for, with and without sites to keep (fakes for the engine, the files, the history and the threads). */
class ClearDataFlowTest {
    private class Engine : SiteClearer {
        val all = ArrayList<Int>()
        val sites = ArrayList<Pair<String, Int>>()
        var answer = true
        val waiting = ArrayList<() -> Unit>()
        override fun all(kinds: Int, done: () -> Unit) { all.add(kinds); if (answer) done() else waiting.add(done) }
        override fun baseDomain(site: String, kinds: Int, done: () -> Unit) { sites.add(site to kinds); if (answer) done() else waiting.add(done) }
    }

    private class Store(override var kept: Set<String> = emptySet(), override var off: Set<String> = emptySet()) : KeepStore

    private class Rig(val engine: Engine = Engine(), val store: Store = Store(), scan: ProfileScan? = null) {
        val logs = ArrayList<String>()
        var wiped = 0
        val timers = ArrayList<() -> Unit>()
        val scanned = scan ?: ProfileScan(
            listOf("https+++claude.ai", "https+++mail.proton.me", "https+++tracker.example.net", "https+++js.hcaptcha.com^partitionKey=%28https%2Cclaude.ai%29", "moz-extension+++abc"),
            listOf(KeepSites.CookieRow(".claude.ai", "sessionKey", true, false), KeepSites.CookieRow(".doubleclick.net", "IDE", true, false), KeepSites.CookieRow(".proton.me", "AUTH-abc", true, false)),
            1, true)
        val flow = ClearDataFlow(store, engine, { scanned }, { mapOf("claude.ai" to 70, "proton.me" to 9, "news.example.org" to 3) }, { listOf("bank.example.com") },
            { listOf("claude.ai", "open-tab.example.com") }, { wiped++ }, { it() }, { it() }, { _, fn -> timers.add(fn) }, { Psl.FALLBACK }, { logs.add(it) })
        var said: String? = null; var saidCount = 0
        fun run(req: KeepSites.Request) { flow.perform(req) { said = it; saidCount++ } }
    }

    private fun req(history: Boolean = true, siteData: Boolean = true, cache: Boolean = true, permissions: Boolean = false, keep: Set<String> = emptySet(), offered: Set<String> = emptySet()) =
        KeepSites.Request(history, siteData, cache, permissions, keep, offered)

    @Test fun everythingTickedAndNothingKeptIsOneClearAllCallAndTheHistoryWipe() {
        val r = Rig()
        r.run(req(permissions = true))
        assertEquals(listOf(ClearKinds.EVERYTHING), r.engine.all)
        assertTrue(r.engine.sites.isEmpty())
        assertEquals(1, r.wiped)
        assertEquals(1, r.saidCount)
        assertEquals("Cleared: history, cookies, site data, permissions and cached files", r.said)
    }

    @Test fun keepingSitesClearsEveryOtherSiteOneByOneAndNeverTheKeptOnes() {
        val r = Rig()
        r.run(req(keep = setOf("claude.ai")))
        assertTrue("never a global clear of the cookies when sites are kept", r.engine.all.none { it and ClearKinds.EVERYTHING != 0 || it and ClearKinds.SITE_DATA != 0 })
        assertEquals(listOf(ClearKinds.CACHE), r.engine.all)
        val cleared = r.engine.sites.map { it.first }.toSet()
        assertFalse("claude.ai is kept", "claude.ai" in cleared)
        assertFalse("anthropic.com belongs with claude.ai", "anthropic.com" in cleared)
        assertEquals(setOf("proton.me", "doubleclick.net", "example.net", "hcaptcha.com", "example.org", "example.com").sorted(), cleared.sorted())
        assertTrue(r.engine.sites.all { it.second == ClearKinds.SITE_DATA })
        assertEquals(1, r.wiped)
        assertEquals(1, r.saidCount)
        assertEquals("Cleared: history, cookies and site data, cached files (kept 1 site)", r.said)
    }

    @Test fun theHistoryAndTheCacheAloneTouchNoSite() {
        val r = Rig()
        r.run(req(siteData = false, keep = setOf("claude.ai")))
        assertEquals(listOf(ClearKinds.CACHE), r.engine.all)
        assertTrue(r.engine.sites.isEmpty())
        assertEquals("Cleared: history, cached files", r.said)
    }

    @Test fun permissionsAreClearedPerSiteToo() {
        val r = Rig()
        r.run(req(history = false, siteData = false, cache = false, permissions = true, keep = setOf("claude.ai")))
        assertTrue(r.engine.all.isEmpty())
        assertTrue(r.engine.sites.isNotEmpty())
        assertTrue(r.engine.sites.all { it.second == ClearKinds.PERMISSIONS })
        assertEquals(0, r.wiped)
    }

    @Test fun withNothingToKeepTheCookiesGoInOneGlobalCall() {
        val r = Rig()
        r.run(req(history = false, cache = false))
        assertEquals(listOf(ClearKinds.SITE_DATA), r.engine.all)
        assertTrue(r.engine.sites.isEmpty())
        assertEquals("Cleared: cookies and site data", r.said)
    }

    @Test fun theAnswerComesOnceAfterTheLastEngineCallAnswered() {
        val r = Rig(engine = Engine().also { it.answer = false })
        r.run(req(keep = setOf("claude.ai")))
        assertEquals("the engine has not answered yet", 0, r.saidCount)
        val calls = r.engine.waiting.toList(); r.engine.waiting.clear()
        assertTrue(calls.size > 2)
        calls.dropLast(1).forEach { it() }
        assertEquals("one call is still out", 0, r.saidCount)
        calls.last()()
        assertEquals(1, r.saidCount)
        calls.first()() // a repeated answer changes nothing
        assertEquals(1, r.saidCount)
    }

    @Test fun anEngineCallThatNeverAnswersDoesNotKeepTheScreenWaiting() {
        val r = Rig(engine = Engine().also { it.answer = false })
        r.run(req(keep = setOf("claude.ai")))
        assertEquals(0, r.saidCount)
        repeat(3) { r.timers.last()() }                                 // the history wipe answered at once: one more wait, then it is over
        assertEquals(1, r.saidCount)
        r.engine.waiting.toList().forEach { it() }
        assertEquals("a late answer changes nothing", 1, r.saidCount)
    }

    @Test fun whileTheEngineIsStillAnsweringItIsNotSaidToBeDone() {   // AH3 F14
        val r = Rig(engine = Engine().also { it.answer = false })
        r.run(req(keep = setOf("claude.ai")))
        val calls = r.engine.waiting.toList(); assertTrue(calls.size > 2)
        for (c in calls.dropLast(1)) { c(); r.timers.last()(); assertEquals("an answer came within the wait: the rest gets its time again", 0, r.saidCount) }
        assertTrue(r.logs.none { it.startsWith("clear-late") })
        r.timers.last()()
        assertEquals("nothing more came", 1, r.saidCount); assertTrue(r.logs.any { it == "clear-late unanswered=1" })
        r.timers.toList().forEach { it() }; assertEquals("old timers change nothing", 1, r.saidCount)
    }

    @Test fun cookiesThatCouldNotBeReadAreNotCalledCleared() {   // AH3 F14
        val r = Rig(scan = ProfileScan(listOf("https+++news.example.org"), emptyList(), 1, false))
        r.run(req(keep = setOf("claude.ai")))
        assertTrue(r.said!!, r.said!!.contains("could not be read"))
    }

    @Test fun nothingTickedDoesNothing() {
        val r = Rig()
        r.run(req(history = false, siteData = false, cache = false, permissions = false))
        assertEquals("Nothing was ticked.", r.said)
        assertTrue(r.engine.all.isEmpty() && r.engine.sites.isEmpty())
        assertEquals(0, r.wiped)
    }

    @Test fun theKeepListIsRememberedAndAnUntickedSuggestionStaysOff() {
        val r = Rig(store = Store(kept = setOf("old.example.com")))
        r.run(req(keep = setOf("claude.ai", "typed.example"), offered = setOf("claude.ai", "proton.me", "old.example.com")))
        assertEquals(setOf("claude.ai", "typed.example"), r.store.kept)
        assertEquals("old.example.com was on the list and was un-ticked", setOf("proton.me", "old.example.com"), r.store.off)
    }

    @Test fun noSiteNameIsEverWrittenToTheLog() {
        val r = Rig()
        r.run(req(keep = setOf("claude.ai")))
        r.flow.loadSites { }
        assertTrue(r.logs.isNotEmpty())
        for (l in r.logs) for (name in listOf("claude", "proton", "doubleclick", "example", "hcaptcha")) assertFalse("$name in [$l]", l.contains(name))
    }

    @Test fun theListShowsTheSignedInSitesTickedAndTheTrackerUnticked() {
        val r = Rig()
        var list: List<KeepSites.Choice> = emptyList()
        r.flow.loadSites { list = it }
        val by = list.associateBy { it.site }
        assertTrue(by.getValue("claude.ai").ticked)
        assertEquals("claude.ai", list[0].site)
        assertTrue("proton.me has a sign-in cookie and was opened", by.getValue("proton.me").ticked)
        assertFalse(by.getValue("doubleclick.net").ticked)
        assertTrue("an open tab counts as an opened site", by.containsKey("example.com"))
    }

    @Test fun clearOnExitKeepsTheSavedSitesAndWithNoneClearsEverything() {
        val none = Rig()
        var done = 0
        none.flow.clearSiteDataKeepingSaved { done++ }
        assertEquals(listOf(ClearKinds.EVERYTHING), none.engine.all); assertEquals(1, done)
        val some = Rig(store = Store(kept = setOf("claude.ai")))
        some.flow.clearSiteDataKeepingSaved { done++ }
        assertTrue(some.engine.sites.none { it.first == "claude.ai" })
        assertTrue(some.engine.sites.isNotEmpty())
        assertEquals(2, done)
        assertEquals("the saved list is not rewritten by an exit clear", setOf("claude.ai"), some.store.kept)
    }

    @Test fun whenTheEnginesFolderCannotBeReadTheAnswerSaysSoAndKeptSitesAreStillNeverCleared() {
        val r = Rig(scan = ProfileScan(emptyList(), emptyList(), 0, false))
        r.run(req(keep = setOf("claude.ai")))
        assertTrue(r.said!!, r.said!!.contains("could not be read"))
        assertTrue(r.engine.sites.none { it.first == "claude.ai" })
        assertTrue("the history and the open tabs are still cleared", r.engine.sites.any { it.first == "proton.me" })
        val ok = Rig()
        ok.run(req(keep = setOf("claude.ai")))
        assertFalse(ok.said!!.contains("could not be read"))
    }
}
