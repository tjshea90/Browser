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

    @Test fun aBuildThatThisAppDidNotInstallIsNotAnnounced() {
        UpdateManager.announceInstalled(ctx, "replaced")
        assertNull("no install of ours on record (a build put on by hand): nothing", shown())
        sp().edit().putLong("installing_code", 248L).commit()
        UpdateManager.announceInstalled(ctx, "replaced")
        assertNull("our install was of another build: nothing", shown())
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
