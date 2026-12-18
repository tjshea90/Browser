package app.kestrel.browser.update

import app.kestrel.browser.diag.AutoTuneQuiet
import app.kestrel.browser.diag.Health
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import app.kestrel.browser.ProcessLife
import app.kestrel.browser.data.Prefs

/**
 * The daily look for a new release when the app is not open (owner request 8: updates in the background). One conditional request (an ETag makes "nothing new" a 304); when a release is found
 * and "download updates in the background" is on, the download is handed to the download service and this job ends at once. If the process was started only for this, it leaves again
 * ([ProcessLife.maybeExit]) unless the download needs it.
 */
class ReleaseCheckJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        if (!Prefs.get(app).autoUpdateCheck) { jobFinished(params, false); return false }
        if (AutoTuneQuiet.active(app)) { Health.log("update", "release-job-wait", "auto-tune measuring"); return false }   // ATV2h
        UpdateManager.init(app)
        UpdateManager.check(app, manual = false)
        // check() runs on its own thread and may start the download; give it a moment, then let the process go if nothing needs it.
        // AUD6 (Muse Z6): a look that is still running at 15 s (a slow hotspot) is waited for, 15 s at a time and a minute at most: the exit used to be asked once, found the look busy and was never asked again,
        // so a process started only for this job stayed. The wait is named so a stopped job takes it back.
        var rounds = 0
        val r = object : Runnable {
            override fun run() {
                if (UpdateManager.busy() && ++rounds < 4) { main.postDelayed(this, 15_000); return }
                finish = null
                jobFinished(params, false); ProcessLife.maybeExit(3000)
            }
        }
        finish = r
        main.postDelayed(r, 15_000)
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        finish?.let { main.removeCallbacks(it) }; finish = null   // AUD6 (Muse Z6): no jobFinished for a job the system already stopped
        ProcessLife.maybeExit(3000)                                // (its own guards keep a process that a screen, a hold, a download or a running look still needs)
        return false
    }

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var finish: Runnable? = null

    companion object {
        private const val JOB_ID = 4712
        private const val DAY = 24L * 60 * 60 * 1000

        /** Idempotent; call at app start (cheap). */
        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            if (!Prefs.get(ctx).autoUpdateCheck) { js.cancel(JOB_ID); return }
            if (js.getPendingJob(JOB_ID) != null) return
            js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, ReleaseCheckJob::class.java)).setPeriodic(DAY).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true).build())
        }

        /** AUD9 (K17): the "Look for updates by itself" switch (and a restore) takes effect now, not at the next launch: [schedule] on the IO thread (it never resets a pending job's timer). */
        fun reschedule(ctx: Context) { val app = ctx.applicationContext; app.kestrel.browser.Io.exec { schedule(app) } }
    }
}
