package app.kestrel.browser

import android.content.Context
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.shield.Engine
import app.kestrel.browser.shield.FetchResult
import app.kestrel.browser.shield.Fetcher
import app.kestrel.browser.shield.FilterSources
import app.kestrel.browser.shield.FilterUpdater
import app.kestrel.browser.shield.ListSource
import app.kestrel.core.filter.Category
import app.kestrel.core.filter.RequestType
import app.kestrel.core.filter.Verdict
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class FilterUpdaterTest {
    private lateinit var ctx: Context
    private lateinit var original: app.kestrel.core.filter.FilterSet

    private val sources = listOf(
        ListSource("big", "https://lists.example/big.txt", Category.ADS),
        ListSource("small", "https://lists.example/small.txt", Category.PRIVACY),
    )

    @Before
    fun setUp() {
        ctx = org.robolectric.RuntimeEnvironment.getApplication()
        Engine.start(ctx)
        original = Engine.filters()
        // Baseline = the tiny built-in seed set, so a 25k-rule download is a sane UPGRADE (against the real ~120k bundled set it would,
        // correctly, be refused as a suspiciously small download).
        Engine.swap(app.kestrel.core.filter.SeedLists.build(), "seed")
        File(ctx.filesDir, "filters").let { if (it.exists()) it.deleteRecursively() }
        Prefs.get(ctx).updateUnmeteredOnly = false
    }

    @After fun restore() { Engine.swap(original, "restored") }

    /** [trackers]: include the handful of real tracker hosts every genuine list blocks (the updater's canary check expects them to keep being blocked). */
    private fun listText(prefix: String, n: Int, trackers: Boolean = true) = buildString {
        append("! Title: test list\n[Adblock Plus 2.0]\n")
        if (trackers) for (t in listOf("googlesyndication.com", "doubleclick.net", "google-analytics.com", "facebook.net", "criteo.net", "taboola.com")) append("||").append(t).append("^\n")
        for (i in 0 until n) append("||").append(prefix).append(i).append(".example^\n")
    }

    private class FakeFetcher(val bodies: MutableMap<String, String>, val notModified: MutableSet<String> = HashSet(), val failing: MutableSet<String> = HashSet()) : Fetcher {
        var calls = 0
        override fun fetch(url: String, etag: String?, lastModified: String?, maxBytes: Long, out: File): FetchResult {
            calls++
            if (url in failing) return FetchResult.Fail("HTTP 503")
            if (url in notModified && etag != null) return FetchResult.NotModified
            val body = bodies[url] ?: return FetchResult.Fail("HTTP 404")
            out.writeText(body)
            return FetchResult.Ok("\"etag-${body.length}\"", "Mon, 01 Jan 2026 00:00:00 GMT", body.length.toLong())
        }
    }

    private fun fresh() = FakeFetcher(mutableMapOf("https://lists.example/big.txt" to listText("adhost", 25_000), "https://lists.example/small.txt" to listText("trk", 500)))

    private fun run(f: Fetcher, manual: Boolean = true, online: Boolean = true, metered: Boolean = true, src: List<ListSource> = sources) =
        FilterUpdater.run(ctx, manual, src, f, { online }, { metered })

    @Test
    fun firstRunDownloadsCompilesInstallsAndSwapsTheEngine() {
        val r = run(fresh())
        assertTrue(r.message, r is FilterUpdater.Result.Updated)
        assertTrue(File(ctx.filesDir, "filters/current.kfs").isFile)
        assertTrue(Verdict.isBlocked(Engine.filters().check("https://adhost7.example/x.js", "page.example", RequestType.SCRIPT)))
        assertEquals("updated list", Engine.sourceDescription)
    }

    @Test
    fun secondRunWithNothingNewIsACheapNoOp() {
        val f = fresh()
        assertTrue(run(f) is FilterUpdater.Result.Updated)
        val kfs = File(ctx.filesDir, "filters/current.kfs")
        val stamp = kfs.lastModified()
        f.notModified.addAll(sources.map { it.url })
        val r = run(f)
        assertTrue(r.message, r is FilterUpdater.Result.Unchanged)
        assertEquals("no recompile when nothing changed", stamp, kfs.lastModified())
    }

    @Test
    fun neverReplacesTheCurrentSetUnlessEverySourceIsAvailable() {
        val f = fresh(); f.failing.add("https://lists.example/small.txt")
        val r = run(f)
        assertTrue(r.message, r is FilterUpdater.Result.Failed)
        assertFalse("no partial set may be installed", File(ctx.filesDir, "filters/current.kfs").exists())
        assertFalse(Engine.sourceDescription == "updated list")
    }

    @Test
    fun aud9A11AnInstallMadeWhileAListFailedDoesNotCountAsTheUpdateOfThisInterval() {
        val f = fresh()
        assertTrue(run(f) is FilterUpdater.Result.Updated)
        Prefs.get(ctx).lastUpdateMs = 1L
        f.bodies["https://lists.example/big.txt"] = listText("adhost", 26_000)
        f.failing.add("https://lists.example/small.txt")                                   // its stored copy goes into the compile
        val r = run(f)
        assertTrue(r.message, r is FilterUpdater.Result.Updated && r.partial)
        assertEquals("the failed list is tried again at the next chance", 1L, Prefs.get(ctx).lastUpdateMs)
        f.failing.clear()
        f.bodies["https://lists.example/big.txt"] = listText("adhost", 26_500)
        val r2 = run(f)
        assertTrue(r2.message, r2 is FilterUpdater.Result.Updated && !r2.partial)
        assertTrue("a whole update counts", Prefs.get(ctx).lastUpdateMs > 1L)
    }

    @Test
    fun rejectsWebPagesPretendingToBeLists() {
        val f = fresh()
        f.bodies["https://lists.example/small.txt"] = "<!DOCTYPE html><html><body>" + "Rate limited. ".repeat(300) + "</body></html>"
        val r = run(f)
        assertTrue(r.message, r is FilterUpdater.Result.Failed && r.message.contains("web page"))
        assertFalse(File(ctx.filesDir, "filters/current.kfs").exists())
    }

    @Test
    fun aTruncatedOrPoisonedUpdateCannotWeakenProtection() {
        val f = fresh()
        assertTrue(run(f) is FilterUpdater.Result.Updated)
        val good = File(ctx.filesDir, "filters/current.kfs").readBytes()
        // the "big" list comes back with only 5 rules (plus padding to look list-sized): total drops far below 60 % of before
        f.bodies["https://lists.example/big.txt"] = listText("adhost", 5) + "! padding\n".repeat(400)
        val r = run(f)
        assertTrue(r.message, r is FilterUpdater.Result.Failed)
        assertTrue("the previous compiled set stays untouched", good.contentEquals(File(ctx.filesDir, "filters/current.kfs").readBytes()))
        assertTrue("and stays active", Verdict.isBlocked(Engine.filters().check("https://adhost7.example/x.js", "page.example", RequestType.SCRIPT)))
    }

    @Test
    fun aud6ARefusedSetIsNotCompiledAgainFromTheSameSourcesUntilOneChangesOrThePersonAsks() {
        val f = fresh()
        assertTrue(run(f) is FilterUpdater.Result.Updated)
        f.bodies["https://lists.example/big.txt"] = listText("adhost", 5) + "! padding\n".repeat(400)
        val first = run(f, manual = false, metered = false)
        assertTrue(first.message, first is FilterUpdater.Result.Failed && first.message.contains("incomplete"))
        f.notModified.addAll(sources.map { it.url })                                    // nothing new upstream: every list answers 304
        val again = run(f, manual = false, metered = false)
        assertTrue("the same refused sources are not compiled again by an automatic look: " + again.message, again is FilterUpdater.Result.Failed && again.message.contains("refused") && !again.message.contains("incomplete"))
        val asked = run(f, manual = true)
        assertTrue("Update now compiles (and checks) again: " + asked.message, asked is FilterUpdater.Result.Failed && asked.message.contains("incomplete"))
        f.notModified.clear(); f.bodies["https://lists.example/big.txt"] = listText("adhost", 25_000) + "||fixed.example^\n"
        val fixed = run(f, manual = false, metered = false)
        assertTrue("a changed list is tried at once: " + fixed.message, fixed is FilterUpdater.Result.Updated)
        assertFalse(File(ctx.filesDir, "filters/src/rejected").exists())
    }

    @Test
    fun respectsOfflineAndTheUnmeteredOnlySetting() {
        assertTrue(run(fresh(), online = false) is FilterUpdater.Result.Skipped)
        Prefs.get(ctx).updateUnmeteredOnly = true
        val f = fresh()
        val scheduled = run(f, manual = false, metered = true)
        assertTrue(scheduled.message, scheduled is FilterUpdater.Result.Skipped)
        assertEquals("a skipped scheduled run must not touch the network", 0, f.calls)
        assertTrue("the user tapping Update now overrides it", run(f, manual = true, metered = true) is FilterUpdater.Result.Updated)
    }

    @Test
    fun refusesNonHttpsSources() {
        val bad = listOf(ListSource("plain", "http://lists.example/big.txt", Category.ADS))
        val f = fresh(); f.bodies["http://lists.example/big.txt"] = listText("adhost", 25_000)
        val r = run(f, src = bad)
        assertTrue(r.message, r is FilterUpdater.Result.Failed)
        assertEquals("a cleartext source must never even be requested", 0, f.calls)
    }

    @Test
    fun defaultSourcesAreAllHttps() {
        assertTrue(FilterSources.DEFAULT.all { it.url.startsWith("https://") })
        assertEquals(FilterSources.DEFAULT.size, FilterSources.DEFAULT.map { it.id }.toSet().size)
    }

    // ------------------------------------------------------------------ independent security review: S4 (poisoned lists), C9 (forgotten failed compile)

    @Test
    fun aListThatWouldBlockAWellKnownSiteIsRefused() {
        val f = fresh()
        f.bodies["https://lists.example/small.txt"] = listText("trk", 500) + "||wikimedia.org^\n"
        val r = run(f)
        assertTrue(r.message, r is FilterUpdater.Result.Failed && r.message.contains("wikimedia"))
        assertFalse("nothing may be installed", File(ctx.filesDir, "filters/current.kfs").exists())
    }

    @Test
    fun aListThatStopsBlockingWellKnownTrackersIsRefused() {
        val b = app.kestrel.core.filter.FilterSetBuilder()
        b.addAbpList("base", Category.ADS, sequence {
            yield("||googlesyndication.com^"); yield("||doubleclick.net^"); yield("||google-analytics.com^"); yield("||facebook.net^")
            for (i in 0 until 21_000) yield("||base$i.example^")
        })
        Engine.swap(b.build(1L), "test baseline")
        val f = fresh()
        f.bodies["https://lists.example/big.txt"] = listText("adhost", 25_000, trackers = false)
        f.bodies["https://lists.example/small.txt"] = listText("trk", 500, trackers = false)
        val r = run(f) // 25.5k synthetic rules: big enough to pass the size check, but blocks none of the canary trackers
        assertTrue(r.message, r is FilterUpdater.Result.Failed && r.message.contains("trackers"))
        assertFalse(File(ctx.filesDir, "filters/current.kfs").exists())
    }

    @Test
    fun aRejectedCompileIsRetriedNextTimeInsteadOfBeingReportedAsUpToDate() {
        val f = fresh()
        assertTrue(run(f) is FilterUpdater.Result.Updated)
        f.bodies["https://lists.example/small.txt"] = listText("trk", 500) + "||wikimedia.org^\n" // next week's list is poisoned
        assertTrue(run(f) is FilterUpdater.Result.Failed)
        f.notModified.addAll(sources.map { it.url }) // the week after: the server answers 304 for everything (ETags were saved)
        val r = run(f)
        assertTrue("must retry and keep failing visibly, not say 'Up to date': ${r.message}", r is FilterUpdater.Result.Failed)
        assertTrue("the last good set is still active", Verdict.isBlocked(Engine.filters().check("https://adhost7.example/x.js", "page.example", RequestType.SCRIPT)))
    }

    // ---- RX3-B2: the extra tracker lists (AdGuard Tracking Protection sections + HaGeZi Light) and their Settings switch

    /** Every standard and extra list as a small canned list; the extras each block one host of their own. */
    private fun everyList(): FakeFetcher {
        val m = mutableMapOf<String, String>()
        for (s in FilterSources.DEFAULT) m[s.url] = listText(s.id.replace("-", ""), 4_000)
        for (s in FilterSources.EXTRA) m[s.url] = listText(s.id.replace("-", ""), 4_000) + "||only-in-" + s.id + ".example^\n"
        return FakeFetcher(m)
    }
    private fun blocked(host: String) = Verdict.isBlocked(Engine.filters().check("https://$host/x.js", "page.example", RequestType.SCRIPT))

    @Test
    fun theExtraTrackerListsAreFetchedCompiledAndOnByDefault() {
        assertTrue(Prefs.get(ctx).extraTrackerLists)
        val r = FilterUpdater.run(ctx, true, null, everyList(), { true }, { true })
        assertTrue(r.message, r is FilterUpdater.Result.Updated)
        for (s in FilterSources.EXTRA) assertTrue(s.id, blocked("only-in-${s.id}.example"))
    }

    @Test
    fun switchingTheExtraListsOffRebuildsWithoutThemEvenWhenEveryListAnswers304AndBackOnAgain() {
        val f = everyList()
        assertTrue(FilterUpdater.run(ctx, true, null, f, { true }, { true }) is FilterUpdater.Result.Updated)
        assertTrue(blocked("only-in-hagezi-light.example"))
        f.notModified.addAll(f.bodies.keys)
        Prefs.get(ctx).extraTrackerLists = false
        val off = FilterUpdater.run(ctx, true, null, f, { true }, { true })
        assertTrue(off.message, off is FilterUpdater.Result.Updated)                                    // the set of lists changed: compiled again although nothing was downloaded
        assertFalse(blocked("only-in-hagezi-light.example")); assertFalse(blocked("only-in-adguard-tracking-servers.example"))
        assertTrue("the standard lists still work", blocked("easylist0.example"))
        val offAgain = FilterUpdater.run(ctx, true, null, f, { true }, { true })
        assertTrue(offAgain.message, offAgain is FilterUpdater.Result.Unchanged)                         // nothing changed since: a cheap no-op
        Prefs.get(ctx).extraTrackerLists = true
        val on = FilterUpdater.run(ctx, true, null, f, { true }, { true })
        assertTrue(on.message, on is FilterUpdater.Result.Updated)
        assertTrue(blocked("only-in-hagezi-light.example"))
    }

    @Test
    fun theExtraListsAreNeverTrustedAndSmallEnoughForTheLimitsOfTheUpdater() {
        assertTrue(FilterSources.EXTRA.none { it.trusted })
        assertTrue(FilterSources.EXTRA.all { it.url.startsWith("https://raw.githubusercontent.com/") })
        val all = FilterSources.active(true) + FilterSources.active(false)
        assertEquals(FilterSources.DEFAULT.size + FilterSources.EXTRA.size + FilterSources.DEFAULT.size, all.size)
        assertEquals((FilterSources.DEFAULT + FilterSources.EXTRA).map { it.id }.toSet().size, FilterSources.DEFAULT.size + FilterSources.EXTRA.size)   // every id once
        assertFalse(FilterSources.EXTRA.any { it.url.contains("filters.adtidy.org") })                  // the 15 MB composite is over the updater's 14 MB cap
    }
}
