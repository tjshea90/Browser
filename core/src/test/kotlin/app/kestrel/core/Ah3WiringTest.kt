package app.kestrel.core

import app.kestrel.core.media.MediaKind
import app.kestrel.core.media.MediaSniff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** AH3 (research/AIHUB_AUDIT_2026-12-31.md): the Android side of the fixes, which only the build on GitHub compiles. */
class Ah3WiringTest {
    private fun source(path: String): String = listOf(path, "../$path").map { File(it) }.first { it.exists() }.readText()
    private val activity by lazy { source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt") }

    @Test fun forgettingTheKeyboardDeletesItsFileWithAndWithoutThePanel() {   // F15
        val body = activity.substring(activity.indexOf("override fun forgetGlide()")).substringBefore("toast(")
        assertTrue(body, body.contains("if (::miniNav.isInitialized) miniNav.forgetLearned()\n"))
        assertTrue(body, body.contains("\n            Io.exec { try { java.io.File(applicationContext.filesDir, \"glide_personal.txt\").delete()"))
    }

    @Test fun theRestartNotificationIsRemovedUnlessAutoTuneRuns() {   // F26
        assertTrue(activity.contains("Io.exec { if (!GeckoPrefs.autoTuneActive(applicationContext)) app.kestrel.browser.optimizer.ProcessRestart.clearFallback(applicationContext) }"))
    }

    @Test fun aPressedStreamAddressIsAStream() {   // F22
        assertEquals(MediaKind.HLS, pressed("https://v.example/a/master.m3u8"))
        assertEquals(MediaKind.DASH, pressed("https://v.example/a/film.mpd?x=1"))
        assertEquals(MediaKind.FILE, pressed("https://v.example/a/film.mp4"))
        assertEquals(MediaKind.FILE, pressed("https://v.example/a/play"))
        assertTrue(source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt").contains("MediaCandidate(direct, MediaSniff.classify(direct, null) ?: MediaKind.FILE,"))
    }

    private fun pressed(url: String) = MediaSniff.classify(url, null) ?: MediaKind.FILE
}
