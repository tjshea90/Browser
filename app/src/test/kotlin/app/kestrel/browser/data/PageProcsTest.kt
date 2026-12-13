package app.kestrel.browser.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** CPF1 F2 (owner 2026-12-13: "At times the entire browser stopped responding ... it stopped drawing pages like proton"; research/CPF1_CLAUDE_PROTON_FREEZE.md): two page processes unless the person chose One. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PageProcsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val p get() = Prefs.get(app)
    private fun raw(): android.content.SharedPreferences = Prefs::class.java.getDeclaredField("sp").also { it.isAccessible = true }.get(p) as android.content.SharedPreferences

    @Test fun aFreshInstallAndAnUpdateRunTwoPageProcesses() {
        raw().edit().clear().commit()
        assertEquals("0 = Two, the first entry of the Settings choice", 0, p.pageProcs)
    }

    @Test fun theChoiceOfOneIsKeptAndNonsenseIsClamped() {
        raw().edit().clear().commit()
        p.pageProcs = 1
        assertEquals(1, p.pageProcs)
        raw().edit().putInt("page_procs", 7).commit()        // a restored backup from a future build
        assertEquals(1, p.pageProcs)
        p.pageProcs = -3
        assertEquals(0, p.pageProcs)
    }

    @Test fun aBackupCarriesTheChoice() {
        raw().edit().clear().commit()
        p.pageProcs = 1
        assertEquals(1L, BackupManager.settingsSnapshot(raw())["page_procs"])
    }
}
