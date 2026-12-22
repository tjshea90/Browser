package app.kestrel.core.optimizer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** LDR1 (owner 2026-12-21: the live diagnostics of 2026-12-13 to 12-21; research/LDR1_DIAG_REVIEW_2026-12-21.md): the Android side of the fixes, which only the build on GitHub compiles. */
class Ldr1WiringTest {
    private fun source(path: String): String = listOf(path, "../$path").map { File(it) }.first { it.exists() }.readText()

    @Test fun aRunThatWaitsOwnsNothingAndIsNeverWrittenOverTheOwnersSettingsAgain() {
        val guard = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerGuard.kt")
        val body = guard.substring(guard.indexOf("fun beforeEngine"))
        assertTrue("nothing at all is done when the core says so", body.indexOf("plan.write ?: return") in 1 until body.indexOf("OptimizerApply.write("))
        val order = listOf("OptimizerApply.write(", "if (!after.holdsSettings) Prefs.get(ctx).endStartMarksNow()", "OptimizerStore.save(ctx, after)").map { body.indexOf(it) }
        assertTrue("the settings are on the disk before the run says they are back: $order", order.first() > 0 && order == order.sorted())
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        val active = gp.substring(gp.indexOf("internal fun autoTuneActive")).substringBefore("\n\n")
        assertTrue(active, active.contains("holdsSettings == true") && !active.contains("Status.DONE"))
        val runner = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt")
        assertTrue("Continue shows the machine the settings as they are now", runner.contains("machine.onResume(st, System.currentTimeMillis(), OptimizerApply.snapshot(prefs))"))
        val finish = runner.substring(runner.indexOf("private fun finish(")).substringBefore("\n    private fun upload")
        assertTrue("only a stopped run whose settings are back is left alone", finish.contains("val alreadyBack = status == Status.ABORTED && !st.holdsSettings"))
        assertTrue("Continue goes on unless the machine ended the run", runner.contains("if (next.status == Status.ABORTED) finish(Status.ABORTED) else engineReady()"))
        assertTrue("Stop on a run whose settings are back writes nothing and asks for no restart", finish.contains("if (!alreadyBack) { OptimizerApply.write(prefs, finalCfg); applyLive() }") && finish.contains("val restartNeeded = !alreadyBack && "))
        assertTrue("the only other writers of a configuration are a step of a running run and Undo", Regex("OptimizerApply\\.write\\(").findAll(runner).count() == 3)
    }

    @Test fun theUpdateLinesSayWhatTheUpdateNeedsNotWhatIsFree() {
        val m = source("app/src/main/kotlin/app/kestrel/browser/update/UpdateManager.kt")
        assertFalse(m.contains("Android's rule asks about"))
        assertTrue(m.split("the update needs about \${sp0.plan.needDrop shr 20} MB free").size == 3)
    }
}
