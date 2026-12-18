package app.kestrel.browser.download

import app.kestrel.core.download.Action
import app.kestrel.core.download.DlState
import app.kestrel.core.download.DownloadView
import app.kestrel.core.download.Reason
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** AUD9 (K19): what the ongoing download notification says while a file is being checked or joined (VERIFYING), which used to read "Downloads paused / Nothing to do". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class NotifierModelTest {
    private fun v(id: Long, state: DlState, actions: List<Action> = emptyList()) =
        DownloadView(id, state, Reason.NONE, 0, "clip.mp4", null, "h", 100, 100, 0, -1, 0, false, null, 0, 0, actions)

    @Test fun aVerifyingDownloadIsFinishingNotPaused() {
        val m = Notifier.progressModel(listOf(v(1, DlState.VERIFYING)))
        assertEquals("clip.mp4", m.title); assertEquals("Finishing…", m.text)
        assertEquals(Notifier.ProgressModel.INDETERMINATE, m.percent)
        assertEquals("no Pause or Cancel for a row the engine gives no actions", Notifier.ProgressModel.NONE, m.action)
    }

    @Test fun aRunningDownloadNextToAVerifyingOneIsStillShownAsDownloading() {
        val m = Notifier.progressModel(listOf(v(1, DlState.VERIFYING), v(2, DlState.RUNNING, listOf(Action.PAUSE, Action.CANCEL))))
        assertEquals("Downloading 2 files", m.title)
        assertEquals(Notifier.ProgressModel.PAUSE_ALL, m.action)
    }

    @Test fun nothingBusyStillSaysPaused() {
        assertEquals("Downloads paused", Notifier.progressModel(listOf(v(1, DlState.PAUSED_USER, listOf(Action.RESUME)))).title)
    }
}
