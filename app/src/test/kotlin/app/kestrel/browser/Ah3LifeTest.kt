package app.kestrel.browser

import android.content.Context
import android.content.Intent
import android.os.Looper
import app.kestrel.browser.data.BrowserDb
import app.kestrel.browser.diag.Health
import app.kestrel.browser.download.DownloadService
import app.kestrel.core.backup.Visit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/** AH3 (research/AIHUB_AUDIT_2026-12-31.md): F1, F7, F13, F16. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class Ah3LifeTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    @After fun off() { ProcessLife.cancel(); ProcessLife.browserScreens = 0; ProcessLife.uiAlive = false }
    private fun src(p: String) = listOf(p, "../$p").map { File(it) }.first { it.exists() }.readText()

    @Test fun aBrowserThatStillExistsKeepsTheProcess() {   // F1: getting past the check would end this test's own process
        ProcessLife.uiAlive = false; ProcessLife.browserScreens = 1
        ProcessLife.maybeExit(10); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertEquals(1, ProcessLife.browserScreens)
        for (f in listOf("app/src/webview/kotlin/app/kestrel/browser/BrowserActivity.kt", "geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")) {
            val s = src(f)
            assertEquals("counted up once in $f", 1, Regex("ProcessLife\\.browserScreens\\+\\+").findAll(s).count())
            assertEquals("and down once", 1, Regex("ProcessLife\\.browserScreens = maxOf\\(0, ProcessLife\\.browserScreens - 1\\)").findAll(s).count())
            assertTrue(s.indexOf("browserScreens++") > s.indexOf("override fun onCreate(")); assertTrue(s.indexOf("browserScreens - 1") > s.indexOf("override fun onDestroy("))
        }
    }

    @Test fun theServiceStaysWhenANewerStartIsOnItsWay() {   // F7
        val c = Robolectric.buildService(DownloadService::class.java, Intent()).create()
        try {
            val s = c.get(); s.onStartCommand(Intent(), 0, 4); s.onStartCommand(Intent(), 0, 5)
            repeat(8) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) }
            assertEquals("it asks to stop with the number of the last start it saw", 5, shadowOf(s).stopSelfResultId)
            assertFalse("never the stop that ignores a newer start", shadowOf(s).isStoppedBySelf && shadowOf(s).stopSelfResultId == 0)
        } finally { c.destroy() }
        val t = src("app/src/main/kotlin/app/kestrel/browser/download/DownloadService.kt")
        assertTrue(t.contains("if (stopSelfResult(lastStartId)) {") && t.contains("else idleTicks = 0"))
        assertTrue("noted before anything else", t.substringAfter("override fun onStartCommand(").substringAfter("{").trimStart().startsWith("lastStartId = startId"))
    }

    @Test fun clearingTheHistoryAlsoForgetsWhatTheTabsRemember() {   // F13
        val b = src("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").substringAfter("private fun wipeHistoryLocal()").substringBefore("\n    }\n")
        for (w in listOf("removeCallbacks(saveRunnable)", "g.state = null", "purgeHistory()", "Io.fast { TabStateStore.wipe(appCtx) }", "scheduleSave()")) assertTrue(w, b.contains(w))
        assertTrue("the new save comes last", b.indexOf("scheduleSave()") > b.indexOf("TabStateStore.wipe"))
    }

    @Test fun aNameAndPasswordInAnAddressAreNotBroughtBackOrLogged() {   // F16
        val db = BrowserDb(ctx)
        db.importHistory(listOf(Visit("https://user:secret@h.example/x", "t", 1, 1_000L)))
        val got = db.suggest("h.example", 5).map { it.url }
        assertEquals(listOf("https://h.example/x"), got)
        val w = Health.where(false, "https://user:secret@h.example/x?q=1#f"); assertFalse(w, w.contains("secret")); assertEquals("https://h.example/x", w)
    }
}
