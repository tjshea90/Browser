package app.kestrel.browser.diag

import android.content.Context
import app.kestrel.core.optimizer.Config
import app.kestrel.core.optimizer.Priority
import app.kestrel.core.optimizer.RunMachine
import app.kestrel.core.optimizer.RunMode
import app.kestrel.core.optimizer.RunStateCodec
import app.kestrel.core.optimizer.Status
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config as RConfig
import java.io.File

/** ATV2h: background jobs wait only while an Auto-tune run is really measuring (RUNNING or in its video test, saved recently), never for a paused, stale or missing run. */
@RunWith(RobolectricTestRunner::class)
@RConfig(sdk = [29])
class AutoTuneQuietTest {
    private val ctx: Context = RuntimeEnvironment.getApplication()
    private val file = File(File(ctx.filesDir, "optimizer").apply { mkdirs() }, "state.txt")

    @After fun tidy() { file.delete() }

    private fun write(status: Status, ageMs: Long, now: Long) {
        val st = RunMachine().start("r", 1L, RunMode.STANDARD, Priority.BALANCED, Config(), emptySet(), "162.0", "x").copy(status = status)
        file.writeText(RunStateCodec.encode(st))
        assertTrue(file.setLastModified(now - ageMs))
    }

    @Test fun onlyAFreshRunningOrFinishingRunHoldsTheJobsBack() {
        val now = System.currentTimeMillis()
        assertFalse("no run", AutoTuneQuiet.active(ctx, now))
        write(Status.RUNNING, 60_000, now); assertTrue("a run measuring now", AutoTuneQuiet.active(ctx, now))
        write(Status.DONE, 60_000, now); assertTrue("a run in its video test", AutoTuneQuiet.active(ctx, now))
        write(Status.PAUSED, 60_000, now); assertFalse("a paused run lets the owner's browsing go on as usual", AutoTuneQuiet.active(ctx, now))
        write(Status.RUNNING, AutoTuneQuiet.FRESH_MS + 60_000, now); assertFalse("a run killed hours ago holds nothing back", AutoTuneQuiet.active(ctx, now))
        file.writeText("not a state"); file.setLastModified(now); assertFalse("a broken file holds nothing back", AutoTuneQuiet.active(ctx, now))
    }
}
