package app.kestrel.browser.data

import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** AUD4: the newest tablet upload had "Look for updates by itself" saved as OFF; the owner asked (2026-12-11) for updates by themselves at launch, so it is turned on ONCE and never again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class UpdateLooksOnceTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun fresh(): Prefs = Prefs::class.java.getDeclaredConstructor(Context::class.java).also { it.isAccessible = true }.newInstance(app)

    @Test fun aSavedOffIsTurnedOnOnceAndAnOffAfterThatStays() {
        app.getSharedPreferences("kestrel", Context.MODE_PRIVATE).edit().clear().putBoolean("app_upd_auto", false).commit()   // the tablet as it was
        val first = fresh()
        assertTrue("turned on once", first.autoUpdateCheck)
        first.autoUpdateCheck = false                                                                                         // the owner switches it off afterwards
        assertFalse("the next start respects that", fresh().autoUpdateCheck)
    }

    @Test fun aFreshInstallHasItOn() {
        app.getSharedPreferences("kestrel", Context.MODE_PRIVATE).edit().clear().commit()
        assertTrue(fresh().autoUpdateCheck)
    }
}
