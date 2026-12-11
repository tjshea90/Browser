package app.kestrel.core.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UPD1: when is a start "inside the install" (Android will stop the app when it is done)? Numbers are the tablet's own (Kestrel-Private diag/, alpha114 to alpha146). */
class InstallWaitTest {
    private val installAt = 1_796_958_737_000L                       // 2026-12-11 03:12:17 UTC, alpha146's install
    private fun s(committed: Boolean, progress: Float) = InstallWait.Session(committed, progress)

    @Test fun theTabletsOwnFirstStartIsInsideTheInstall() {
        // alpha146: started 9 s after the install, `inst{id=2083649365 active=false committed=true progress=90%}`, ended 10 s later
        assertTrue(InstallWait.finishing(installAt + 9_000, installAt, listOf(s(true, 0.9f))))
        assertTrue("the old unanswered session next to it changes nothing", InstallWait.finishing(installAt + 9_000, installAt, listOf(s(true, 0.8f), s(true, 0.9f))))
    }

    @Test fun aSessionThatWaitsForTheInstallTapIsNotAnInstall() {
        // alpha114's upload: a session the person never confirmed sits at 80 % for days; the run beside it was ordinary
        assertFalse(InstallWait.finishing(installAt + 9_000, installAt, listOf(s(true, 0.8f))))
        assertFalse("not committed = still being written, not installed", InstallWait.finishing(installAt + 9_000, installAt, listOf(s(false, 0.95f))))
        assertFalse("no session = the install is finished", InstallWait.finishing(installAt + 9_000, installAt, emptyList()))
    }

    @Test fun anOldInstallIsNeverWaitedFor() {
        assertFalse("a session left behind must not hold the app", InstallWait.finishing(installAt + InstallWait.WINDOW_MS + 1, installAt, listOf(s(true, 0.9f))))
        assertTrue(InstallWait.finishing(installAt + InstallWait.WINDOW_MS, installAt, listOf(s(true, 0.9f))))
        assertFalse("unknown install time", InstallWait.finishing(installAt + 9_000, 0L, listOf(s(true, 0.9f))))
        assertTrue("a clock set back a little still counts", InstallWait.finishing(installAt - 30_000, installAt, listOf(s(true, 0.9f))))
        assertFalse("a clock an hour behind does not", InstallWait.finishing(installAt - 3_600_000, installAt, listOf(s(true, 0.9f))))
    }

    @Test fun theWaitingScreenGoesOnWhenTheInstallIsDoneOrAfterTwoMinutes() {
        assertTrue(InstallWait.keepWaiting(installAt + 20_000, installAt, listOf(s(true, 0.9f)), 11_000))
        assertFalse(InstallWait.keepWaiting(installAt + 20_000, installAt, emptyList(), 11_000), "the session ended and Android did not stop the app: open the browser")
        assertFalse(InstallWait.keepWaiting(installAt + 140_000, installAt, listOf(s(true, 0.9f)), InstallWait.GIVE_UP_MS), "never longer than two minutes")
    }
}
