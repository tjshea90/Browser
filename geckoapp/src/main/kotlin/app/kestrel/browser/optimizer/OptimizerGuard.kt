package app.kestrel.browser.optimizer

import android.content.Context
import app.kestrel.browser.data.Prefs
import app.kestrel.core.optimizer.RunMachine

/**
 * Called once per process, from GeckoPrefs.writeConfig, BEFORE the engine's start-up config is written (so before the engine exists): the one place that can stop an experiment from killing the app in
 * a loop. It lets the run's state machine look at how the last process ended (core RunMachine.onProcessStart) and then writes the configuration the engine must start with: the one the run asked for
 * on a requested restart, the person's own everywhere else (a closed app, a failed start, a paused or stopped run).
 * LDR1: a paused or stopped run gives the person's settings back ONCE. It used to write them again at every start for as long as the run waited: on the owner's tablet a run paused on 2026-12-12 undid every
 * change of its settings for nine days and cleared the start safety marks (drawing, page accessibility) each time.
 */
object OptimizerGuard {
    @Volatile private var done = false

    fun beforeEngine(ctx: Context) {
        if (done) return
        done = true
        try {
            val st = OptimizerStore.load(ctx) ?: return
            val plan = RunMachine().bootPlan(st, System.currentTimeMillis())
            val cfg = plan.write ?: return                       // LDR1: a finished run, or the person's settings are back since an earlier start: they are theirs
            val after = plan.state
            OptimizerApply.write(Prefs.get(ctx), cfg)
            // the settings must be on the disk before the run says they are back (a kill in between would keep a tested setting for good); endStartMarksNow is Prefs' write-and-wait, the marks are already clear
            if (!after.holdsSettings) Prefs.get(ctx).endStartMarksNow()
            OptimizerStore.save(ctx, after)
            app.kestrel.browser.diag.Health.log("opt", "guard", "status=${after.status} boot=${after.bootStarts} fail=${after.failures} cfg=${cfg.canonical().take(120)}")
        } catch (e: Exception) { app.kestrel.browser.diag.Health.log("opt", "guard-failed", e.toString().take(120)) }
    }
}
