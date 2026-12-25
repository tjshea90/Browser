package app.kestrel.browser

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import app.kestrel.browser.download.Notifier
import app.kestrel.browser.update.UpdateNotifier
import app.kestrel.core.download.Action
import app.kestrel.core.download.DlState
import app.kestrel.core.download.DownloadView
import app.kestrel.core.download.Reason
import app.kestrel.core.update.UpdateOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** SND2 (owner 2026-12-25): no notice of Kestrel makes a sound, also after the update of an app that already had the two sounding channels; every notice still shows as before; a channel that was off stays off. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class SilentNoticesTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)

    private val downloads = Notifier.CH_DONE to Notifier.CH_DONE_OLD
    private val updates = UpdateNotifier.CH_READY to UpdateNotifier.CH_READY_OLD

    @Before fun setUp() { nm.cancelAll() }

    private fun make() { Notifier.channels(ctx); UpdateNotifier.channels(ctx) }

    /** What alpha171 and every build before it made. */
    private fun oldInstall(downloadsAt: Int = NotificationManager.IMPORTANCE_DEFAULT, updatesAt: Int = NotificationManager.IMPORTANCE_HIGH, change: NotificationChannel.() -> Unit = {}) {
        nm.createNotificationChannel(NotificationChannel(Notifier.CH_DONE_OLD, "Finished downloads", downloadsAt).apply(change))
        nm.createNotificationChannel(NotificationChannel(UpdateNotifier.CH_READY_OLD, "App update ready to install", updatesAt).apply(change))
        assertNotNull("the old channels had a sound", nm.getNotificationChannel(Notifier.CH_DONE_OLD).sound)
    }

    private fun silent(c: NotificationChannel) = c.sound == null || c.importance < NotificationManager.IMPORTANCE_DEFAULT

    @Test fun aNewInstallShowsTheNoticesAsBeforeAndPlaysNothing() {
        make()
        val d = nm.getNotificationChannel(downloads.first); val u = nm.getNotificationChannel(updates.first)
        assertNull(d.sound); assertNull(u.sound)
        assertEquals("a finished download keeps its place in the shade", NotificationManager.IMPORTANCE_DEFAULT, d.importance)
        assertEquals("the update notice still pops up", NotificationManager.IMPORTANCE_HIGH, u.importance)
        assertFalse(d.shouldVibrate()); assertFalse(u.shouldVibrate())
        assertTrue("no channel of the app can play anything", nm.notificationChannels.all { silent(it) })
    }

    @Test fun anAppThatIsAlreadyInstalledGoesSilentWithTheUpdate() {
        oldInstall()
        make()
        for ((new, old) in listOf(downloads, updates)) { assertNull("the channel with the sound is gone: $old", nm.getNotificationChannel(old)); assertNull(nm.getNotificationChannel(new).sound) }
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, nm.getNotificationChannel(downloads.first).importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(updates.first).importance)
        assertTrue(nm.notificationChannels.all { silent(it) })
        make(); make()
        assertEquals("made once, then left alone", 4, nm.notificationChannels.size)
    }

    @Test fun aChannelThatWasSwitchedOffStaysOff() {
        oldInstall(downloadsAt = NotificationManager.IMPORTANCE_NONE)
        make(); make()
        assertEquals("off stays off", NotificationManager.IMPORTANCE_NONE, nm.getNotificationChannel(downloads.first).importance)
        assertEquals("the other one is not touched by it", NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(updates.first).importance)
    }

    @Test fun theOtherChoicesOfThePersonAreTakenOver() {
        oldInstall(downloadsAt = NotificationManager.IMPORTANCE_MIN, updatesAt = NotificationManager.IMPORTANCE_LOW) { setShowBadge(false); vibrationPattern = longArrayOf(0, 90); enableLights(true) }
        make()
        val d = nm.getNotificationChannel(downloads.first); val u = nm.getNotificationChannel(updates.first)
        assertEquals(NotificationManager.IMPORTANCE_MIN, d.importance); assertEquals(NotificationManager.IMPORTANCE_LOW, u.importance)
        for (c in listOf(d, u)) { assertFalse(c.canShowBadge()); assertTrue(c.shouldVibrate()); assertEquals(90L, c.vibrationPattern[1]); assertTrue(c.shouldShowLights()); assertNull(c.sound) }
    }

    @Test fun everyNoticeStillShowsAndIsSilent() {
        oldInstall()
        fun v(id: Long, state: DlState) = DownloadView(id, state, Reason.NONE, 0, "clip.mp4", null, "h", 100, 100, 0, -1, 0, false, null, 0, 0, listOf(Action.RETRY))
        val offer = UpdateOffer("kestrel-g-v0.3.0-alpha999", "0.3.0-alpha999", 999L, "a.apk", "https://example.invalid/a.apk", 100L, null, "", "")
        val posts = listOf<Pair<String, () -> Unit>>(
            "download finished" to { Notifier.finished(ctx, v(1, DlState.COMPLETED)) },
            "download failed" to { Notifier.finished(ctx, v(2, DlState.FAILED)) },
            "downloads paused by Android" to { Notifier.timeLimit(ctx) },
            "update available" to { UpdateNotifier.available(ctx, offer) },
            "update ready" to { UpdateNotifier.ready(ctx, offer) },
            "finish installing" to { UpdateNotifier.confirm(ctx, Intent("x")) },
            "update failed" to { UpdateNotifier.failed(ctx, "why") },
            "no space" to { UpdateNotifier.needsSpace(ctx, 5L) },
            "installed" to { UpdateNotifier.installed(ctx, "0.3.0-alpha999") },
        )
        for ((what, post) in posts) {
            nm.cancelAll()
            post()
            val n = shadowOf(nm).allNotifications.singleOrNull()
            assertNotNull("$what is shown", n)
            val c = nm.getNotificationChannel(n!!.channelId)
            assertNotNull("$what: its channel exists", c)
            assertTrue("$what is silent (channel ${c.id}: importance ${c.importance}, sound ${c.sound})", silent(c))
            @Suppress("DEPRECATION") assertTrue("$what asks for no sound itself", n.sound == null && n.defaults == 0)
        }
    }

    /** The other channels (downloads in progress, update status, keeping the page ready, restarts) were silent already: LOW or MIN. A new one that could sound must go through SilentChannel. */
    @Test fun noOtherPlaceInTheAppMakesAChannelOrANoticeThatSounds() {
        val roots = listOf("../app/src/main/kotlin", "../geckoapp/src/main/kotlin", "../shared-android/kotlin").map { java.io.File(it) }
        val files = roots.flatMap { r -> assertTrue("$r", r.isDirectory); r.walkTopDown().filter { it.extension == "kt" }.toList() }
        val made = files.flatMap { f -> f.readLines().filter { "NotificationChannel(NotificationChannel(" in it }.map { f.name to it } }
        assertEquals("the quiet four and the helper", 5, made.size)
        for ((f, line) in made) assertTrue("$f: $line", f == "SilentChannel.kt" || "IMPORTANCE_LOW" in line || "IMPORTANCE_MIN" in line)
        val sounding = Regex("RingtoneManager|SoundPool|ToneGenerator|MediaActionSound|\\.setDefaults\\(|\\.setSound\\((?!null, null\\))")
        for (f in files) assertFalse("${f.name} plays or asks for a sound", sounding.containsMatchIn(f.readText()))
    }
}
