package app.kestrel.browser

import android.content.Context
import app.kestrel.browser.data.Accounts
import app.kestrel.browser.data.BrowserDb
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.web.TimedHosts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.concurrent.thread

/** AH3 (research/AIHUB_AUDIT_2026-12-31.md): F20, F25, F33. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class Ah3Test {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    @Test fun anAccountListSavedIsNotReplacedByAnOlderOne() {   // F20
        val app = ctx
        Prefs.get(app).siteAccounts = ""; Accounts.reload()
        var writing = true
        var failed: Throwable? = null
        val reader = thread { try { while (writing) { Accounts.reload(); Accounts.get(app) } } catch (e: Throwable) { failed = e } }
        try { for (i in 1..60) { Accounts.set(app, Accounts.get(app).adopt("a%011x".format(i), "a.example")); assertEquals(i, Accounts.get(app).added.size) } }
        finally { writing = false; reader.join() }
        assertNull(failed)
        assertEquals(60, Accounts.get(app).added.size)
        Prefs.get(app).siteAccounts = ""; Accounts.reload()
    }

    @Test fun aBookmarkThatIsAlsoInTheHistoryLeavesNoEmptySlot() {   // F25
        val db = BrowserDb(ctx)
        db.addBookmark("https://s0.example/", "match")
        for (i in 0..5) db.recordVisit("https://s$i.example/", "match")
        repeat(3) { db.recordVisit("https://s0.example/", "match") }
        val got = db.suggest("match", 4).map { it.url }
        assertEquals(got.toString(), 4, got.size)
        assertEquals(got.toString(), 4, got.distinct().size)
        assertEquals("https://s0.example/", got[0])
    }

    @Test fun theAllowedHostsSurviveTwoThreads() {   // F33
        val h = TimedHosts()
        var failed: Throwable? = null
        val ts = (0..1).map { n -> thread { try { for (i in 0 until 3000) { h.add("h$n-$i.example"); h.contains("h${1 - n}-$i.example") } } catch (e: Throwable) { failed = e } } }
        ts.forEach { it.join() }
        assertNull(failed)
        for (n in 0..1) for (i in 0 until 3000) assertTrue("h$n-$i.example" in h)
    }
}
