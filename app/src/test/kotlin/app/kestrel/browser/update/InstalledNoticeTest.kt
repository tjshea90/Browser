package app.kestrel.browser.update

import android.app.NotificationManager
import android.content.Context
import app.kestrel.browser.ProcessLife
import org.junit.After
import org.junit.Assert.assertEquals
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

/**
 * UPD1: when Android says the update this app installed itself is done (installer success, or Android's own MY_PACKAGE_REPLACED, whichever comes first), ONE notice says
 * "Kestrel <version> is installed - tap to open it". Never twice for one build, never for a build the app did not install itself, never while a screen of the app is open.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class InstalledNoticeTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)
    private fun sp() = ctx.getSharedPreferences("kestrel_update", Context.MODE_PRIVATE)

    @Before fun setUp() {
        val info = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0) } catch (e: Exception) { android.content.pm.PackageInfo().also { it.packageName = ctx.packageName } }
        info.packageName = ctx.packageName
        info.longVersionCode = 249L
        info.versionName = "0.3.0-alpha148"
        shadowOf(ctx.packageManager).installPackage(info)
        sp().edit().clear().commit()
        nm.cancelAll()
        ProcessLife.uiAlive = false
    }

    @After fun tearDown() { ProcessLife.cancel(); ProcessLife.uiAlive = false }

    private fun shown() = shadowOf(nm).getNotification(UpdateNotifier.ID_INSTALLED)

    @Test fun aud8EveryNotificationOfTheAppHasItsOwnNumber() {   // AUD8 A13 (AUD7e): the update notice and the download time-limit notice were both 4712, so one replaced or cancelled the other
        fun num(file: String, re: String) = Regex(re).find(java.io.File("../geckoapp/src/main/kotlin/app/kestrel/browser/$file").readText())!!.groupValues[1].toInt()
        val ids = mapOf(
            "update" to UpdateNotifier.ID, "installed" to UpdateNotifier.ID_INSTALLED,
            "download progress" to app.kestrel.browser.download.Notifier.ID_PROGRESS, "download time limit" to app.kestrel.browser.download.Notifier.ID_TIME_LIMIT,
            "keep-ready" to num("KeepReadyService.kt", "private const val ID = (\\d+)"), "restart" to num("optimizer/ProcessRestart.kt", "NOTE_ID = (\\d+)"),
        )
        assertEquals("one number each: $ids", ids.size, ids.values.toSet().size)
        assertTrue("finished downloads use 5000 and up: $ids", ids.values.all { it < 5000 || it > 7000 })
    }

    @Test fun theUpdateThisAppInstalledItselfIsAnnouncedOnceThoughBothMessengersArrive() {
        sp().edit().putLong("installing_code", 249L).commit()
        UpdateManager.announceInstalled(ctx, "installer")
        val n = shown()
        assertNotNull("the installer's success posts the notice", n)
        assertEquals("Kestrel 0.3.0-alpha148 is installed", shadowOf(n).contentTitle.toString())
        assertTrue("it opens the app", n!!.contentIntent != null)
        nm.cancel(UpdateNotifier.ID_INSTALLED)
        UpdateManager.announceInstalled(ctx, "replaced")
        assertNull("Android's own 'replaced' word for the same build posts nothing more", shown())
    }

    private fun offer(vc: Long) = "{\"tag\":\"kestrel-g-v0.3.0-alpha148\",\"vn\":\"0.3.0-alpha148\",\"vc\":$vc,\"apk\":\"kestrel-g-0.3.0-alpha148.apk\",\"url\":\"https://example.invalid/a.apk\",\"size\":100}"

    @Test fun aBuildThatThisAppDidNotInstallIsNotAnnounced() {
        UpdateManager.announceInstalled(ctx, "replaced")
        assertNull("no install of ours on record (a build put on by hand): nothing", shown())
        sp().edit().putLong("installing_code", 248L).putString("offer", offer(248L)).commit()
        UpdateManager.announceInstalled(ctx, "replaced")
        assertNull("our install and our offer were of another build: nothing", shown())
    }

    @Test fun anUpdateStartedByAnOlderBuildIsKnownByTheOfferItKept() {
        // the update FROM alpha147 TO alpha148: alpha147's install did not write installing_code, but the offer it downloaded and installed is still stored
        sp().edit().putString("offer", offer(249L)).commit()
        UpdateManager.announceInstalled(ctx, "installer")
        assertNotNull("the offer of this very build says the app installed it", shown())
    }

    @Test fun nothingIsPostedWhileAScreenOfTheAppIsOpenAndTheBrowserClearsTheNotice() {
        sp().edit().putLong("installing_code", 249L).commit()
        ProcessLife.uiAlive = true
        UpdateManager.announceInstalled(ctx, "installer")
        assertNull("the screen shows the new version anyway", shown())
        ProcessLife.uiAlive = false
        sp().edit().remove("announced_code").commit()
        UpdateManager.announceInstalled(ctx, "installer")
        assertNotNull(shown())
        UpdateNotifier.clearInstalled(ctx)
        assertNull("the browser's start answers the notice", shown())
    }
}
