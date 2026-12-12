package app.kestrel.browser.diag

import android.content.Context
import app.kestrel.core.optimizer.RunStateCodec
import app.kestrel.core.optimizer.Status
import java.io.File

/**
 * ATV2h (research/AUTOTUNE_V2_VERIFICATION.md): while Kestrel G's Auto-tune run is measuring, the app's own background work waits: the daily filter-list and release jobs, the looks at launch and the live
 * diagnostics upload. Their network, processor and disk use would land in the measurements as noise between two engine starts that are compared with each other.
 * Only a run that is RUNNING (or DONE and playing its video test) and saved a step within the last [FRESH_MS] counts: a run killed long ago, or one paused while the owner browses, never holds anything back.
 * The WebView build has no Auto-tune: the file never exists there.
 */
object AutoTuneQuiet {
    const val FRESH_MS = 2L * 60 * 60 * 1000

    fun active(ctx: Context, now: Long = System.currentTimeMillis()): Boolean = try {
        val f = File(File(ctx.filesDir, "optimizer"), "state.txt")
        f.exists() && now - f.lastModified() in 0..FRESH_MS && RunStateCodec.decode(f.readText())?.status.let { it == Status.RUNNING || it == Status.DONE }
    } catch (e: Exception) { false }
}
