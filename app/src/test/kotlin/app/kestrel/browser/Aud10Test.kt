package app.kestrel.browser

import android.content.Context
import app.kestrel.browser.data.BrowserDb
import app.kestrel.browser.web.ExternalIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** AUD10 (AI Hub audit of 54fc204): the fixes that can be checked on the JVM; the rest are guarded by reading the source (the Gecko activity has no JVM test folder). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class Aud10Test {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun src(rel: String): String = File(rel).readText()
    private val gecko get() = src("../geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")

    /** F13: one helper per process. */
    @Test fun browserDbIsOnePerProcess() {
        assertSame(BrowserDb.get(ctx), BrowserDb.get(ctx))
        assertSame(BrowserDb.get(ctx), BrowserDb.get(ctx.applicationContext))
    }

    /** F10: a bookmark never keeps user:pass@, and it is still found and removed by the address the tab shows. */
    @Test fun bookmarksAreStoredWithoutCredentials() {
        val db = BrowserDb(ctx)
        db.addBookmark("https://u:p@h.example/x", "T")
        assertEquals(listOf("https://h.example/x"), db.bookmarks().map { it.url })
        assertTrue(db.isBookmarked("https://u:p@h.example/x"))
        assertTrue(db.isBookmarked("https://h.example/x"))
        db.removeBookmark("https://u:p@h.example/x")
        assertFalse(db.isBookmarked("https://h.example/x"))
        assertEquals(1, db.importBookmarks(listOf(app.kestrel.core.backup.Mark("https://a:b@i.example/", "I", 0L))))
        assertEquals(listOf("https://i.example/"), db.bookmarks().map { it.url })
        db.close()
    }

    /** F9: a failed replace keeps the good file. */
    @Test fun replaceFileKeepsTheOldFileWhenItCannotReplaceIt() {
        val d = File(ctx.filesDir, "aud10").also { it.mkdirs() }
        val dest = File(d, "session.txt").also { it.writeText("good") }
        assertFalse(Io.replaceFile(File(d, "missing.tmp"), dest))
        assertEquals("good", dest.readText())
        val tmp = File(d, "session.tmp").also { it.writeText("new") }
        assertTrue(Io.replaceFile(tmp, dest))
        assertEquals("new", dest.readText()); assertFalse(tmp.exists())
        // AH3 F2: a target the first rename cannot replace is not removed on the way to the second try (REPLACE_EXISTING deleted it first)
        val stuck = File(d, "stuck").also { it.mkdirs() }
        assertFalse(Io.replaceFile(File(d, "stuck.tmp").also { it.writeText("new") }, stuck))
        assertTrue(stuck.isDirectory); assertFalse(File(d, "stuck.tmp").exists())
        for (p in listOf("src/main/kotlin/app/kestrel/browser/shield/Shields.kt", "src/main/kotlin/app/kestrel/browser/data/TabStateStore.kt", "src/main/kotlin/app/kestrel/browser/download/StreamStoreFiles.kt", "src/main/kotlin/app/kestrel/browser/shield/FilterUpdater.kt"))
            assertFalse("$p: no delete-then-rename any more", src(p).contains(".delete(); tmp.renameTo("))
        assertFalse(gecko.contains("{ f.delete(); tmp.renameTo(f) }"))
    }

    /** F7: a blocked scheme stays blocked under a Turkish default locale ("I" lowercases to a dotless i there). */
    @Test fun blockedSchemesStayBlockedInTurkish() {
        val old = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("tr", "TR"))
            assertNull(ExternalIntents.plan(ctx, "FILE:///sdcard/x"))
            assertNull(ExternalIntents.plan(ctx, "JAVASCRIPT:alert(1)"))
        } finally { java.util.Locale.setDefault(old) }
    }

    /** F4: erase and save share one lock, so a save in flight cannot write the erased files back. */
    @Test fun liveDiagEraseIsSynchronizedWithSave() {
        val s = src("src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt")
        assertTrue(s.contains("@Synchronized fun erase()"))
        assertTrue(s.contains("@Synchronized private fun save()"))
    }

    /** F1, F3, F8, F12: the Gecko activity (read, it has no JVM tests). */
    @Test fun geckoActivityKeepsTheFixes() {
        val g = gecko
        assertTrue("F1 a link before restore is remembered", g.contains("else { linkBeforeRestore = it;"))
        assertTrue("F1 restore opens it", g.contains("val launch = first ?: early"))
        assertTrue("F3 the suggestion timers stop with the app", g.contains("typingTick, suggestLater, askGoogle)) Io.main.removeCallbacks(r)"))
        assertTrue("F8 a minute's window", g.contains("now - tab.lastCrash < 60_000"))
        assertTrue("F12 a tab switch re-decides the page yield", g.contains("syncPageYield()\n        if (prev != null && prev !== tab) silenceStraysSoon()"))
        assertTrue(src("src/webview/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("now - tab.lastCrash < 60_000"))
    }

    /** F2, F6: the downloads controller announces a download that ended between two snapshots, and counts store failures. */
    @Test fun downloadControllerAnnouncesFastDownloads() {
        val s = src("src/main/kotlin/app/kestrel/browser/download/DownloadController.kt")
        assertTrue(s.contains("val fresh = before == null && seeded && v.created >= initAtMs"))
        assertTrue(s.contains("if (wasRestored) seeded = true"))
        assertTrue(s.contains("Health.count(\"download.store.failed\")"))
    }

    /** F19 (WebView build): a wide favicon keeps its shape; F18: no Quit in a normal window's menu. */
    @Test fun webViewIconAndMenu() {
        assertEquals(32 to 16, app.kestrel.browser.web.BrowserChromeClient.iconSize(64, 32))
        assertEquals(32 to 32, app.kestrel.browser.web.BrowserChromeClient.iconSize(64, 64))
        assertEquals(40 to 20, app.kestrel.browser.web.BrowserChromeClient.iconSize(40, 20))
        val w = src("src/webview/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertFalse(w.contains("else \"Quit\""))
        assertTrue(w.contains("if (isPrivate) items.add(MenuItemSpec(M.QUIT, \"Close private window\"))"))
    }

    /** F14, F15, F16, F17. */
    @Test fun smallerApkCalmerHomeAndHonestTexts() {
        assertTrue(src("../geckoapp/build.gradle.kts").contains("\"!en.klx\", \"!swipe_encoder.bin\""))
        assertTrue(src("src/main/kotlin/app/kestrel/browser/ui/HomeView.kt").contains("if (key == statsKey && stats.text.isNotEmpty()) return"))
        val st = src("src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertFalse(st.contains("setCancelable(false)"))
        assertTrue(st.contains("Export what the old mini keyboard learned"))
        assertTrue(src("src/main/kotlin/app/kestrel/browser/ui/MiniNav.kt").contains("Old mini keyboard: retired"))
    }
}
