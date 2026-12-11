package app.kestrel.browser

import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import app.kestrel.browser.diag.Health
import app.kestrel.core.livediag.CpuClocks
import app.kestrel.core.perf.ScrollBoostRule
import app.kestrel.core.perf.ScrollClockStats
import java.io.File

/**
 * YL2 (core perf/ScrollBoost.kt has the reasons and the rules): the experiment "Keep the processor fast while scrolling" (Settings > Network lab, OFF by default) and the clock readings at scroll starts.
 *
 * The experiment is ONE lowest-priority thread that does plain arithmetic while a finger drags a page and for the glide after it; the four cores share one clock and the governor raises it by the load it sees, so the
 * clock is already high when the page starts to move. Nothing runs while the switch is off, while the app is not on screen (onStop), under Android's battery saver, when the tablet is warm, or after 40 seconds.
 * The thread asks about battery saver and heat itself every 2 s (a call to another process: never on the screen thread), every failure is swallowed (a boost never breaks a scroll), and it dies when it is not wanted.
 */
object ScrollBoost {
    @Volatile private var since = 0L
    @Volatile private var lastActive = 0L
    @Volatile private var down = false
    @Volatile private var on = false
    @Volatile private var spinner: Thread? = null
    @Volatile private var sink = 0L
    @Volatile private var runs = 0
    @Volatile private var ranMs = 0L

    /** The screen thread: a finger began to drag. [experiment] = the person's switch; [privateTab] = a private tab is in front (nothing about it is recorded). */
    fun dragStarted(ctx: Context, experiment: Boolean, privateTab: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (!privateTab) ScrollClocks.scrollStarted(experiment, now)
        if (!experiment) return
        on = true; down = true
        if (since == 0L || now - lastActive > ScrollBoostRule.FLING_MS) since = now
        lastActive = now
        start(ctx.applicationContext)
    }

    /** The screen thread: the finger lifted (or the touch was cancelled). The glide after it is still covered for [ScrollBoostRule.FLING_MS]. */
    fun fingerUp() {
        if (!down) return
        down = false; lastActive = SystemClock.uptimeMillis()
    }

    /** The app left the screen: nothing may keep a core busy. */
    fun stop() { on = false; down = false; since = 0L }

    /** What this run's boost cost, for the upload: how many times it ran and for how many seconds in all. */
    fun numbers(): Map<String, Long> = if (runs == 0) emptyMap() else mapOf("scrollBoostRuns" to runs.toLong(), "scrollBoostSec" to ranMs / 1000L)

    private fun start(app: Context) {
        if (spinner?.isAlive == true) return
        val t = Thread({ spin(app) }, "kestrel-scroll-boost")
        t.isDaemon = true
        spinner = t
        try { t.start() } catch (e: Throwable) { spinner = null; Health.count("scrollboost.startFailed") }
    }

    private fun spin(app: Context) {
        val began = SystemClock.uptimeMillis()
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_LOWEST)
            val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
            var constrained = false
            var askedAt = 0L
            var x = 1L
            while (true) {
                val now = SystemClock.uptimeMillis()
                if (now - askedAt >= ScrollBoostRule.ASK_MS) {
                    askedAt = now
                    constrained = try { ScrollBoostRule.constrained(pm?.isPowerSaveMode == true, if (pm != null) pm.currentThermalStatus else 0) } catch (e: Throwable) { false }
                }
                if (!ScrollBoostRule.wanted(on, now, since, down, lastActive, constrained)) break
                for (i in 0 until 20_000) x = x * 31 + i      // about a millisecond of plain arithmetic, then the time is looked at again
                sink = x                                       // written out so the loop cannot be removed
            }
        } catch (e: Throwable) { /* a boost never breaks a scroll */ }
        finally {
            runs++; ranMs += SystemClock.uptimeMillis() - began
            if (spinner === Thread.currentThread()) { spinner = null; since = 0L }
        }
    }
}

/**
 * YL2: the evidence. At the first move of a scroll (at most one scroll in 4 s, 80 a run, never while a private tab is in front) the clock of the fastest core and the chip's top clock are read from cpufreq, and 300 ms later once
 * more: five tiny file reads on the IO lane, twice. [ScrollClockStats] keeps the sums, split by whether the experiment was on; the numbers ride in the uploads (`scrollClk...`) and one line per run says what was read.
 * A tablet that does not let the app read the files gives nothing (and `unreadable` counts it).
 */
object ScrollClocks {
    private const val MIN_GAP_MS = 4_000L
    private const val MAX_SAMPLES = 80
    private const val LATER_MS = 300L
    private val stats = ScrollClockStats()
    @Volatile private var lastAt = 0L
    @Volatile private var taken = 0
    @Volatile private var unreadable = 0
    private val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)

    fun scrollStarted(experiment: Boolean, now: Long) {
        if (unreadable >= 3 && synchronized(stats) { stats.total() } == 0) return   // AUD7 P3-3: a tablet whose clock files cannot be read stops trying after 3 tries (it used to try 80 times)
        if (taken >= MAX_SAMPLES || (lastAt != 0L && now - lastAt < MIN_GAP_MS)) return
        lastAt = now; taken++
        Io.exec {
            try {
                val a = read()
                if (a == null) { unreadable++; return@exec }
                Io.main.postDelayed({ Io.exec { try { read()?.let { b -> record(experiment, a, b) } } catch (e: Throwable) { /* evidence only */ } } }, LATER_MS)
            } catch (e: Throwable) { /* evidence only */ }
        }
    }

    /** The upload's numbers (MHz and counts); empty until a scroll was read. */
    fun numbers(): Map<String, Long> = synchronized(stats) { stats.numbers() + (if (unreadable > 0) mapOf("scrollClkUnreadable" to unreadable.toLong()) else emptyMap()) }

    private fun text(path: String): String? = try { File(path).readText() } catch (e: Exception) { null }

    /** (the fastest core's clock now, the chip's top clock), both kHz; null when no core can be read. */
    private fun read(): Pair<Long, Long>? {
        val cur = (0 until cores).mapNotNull { i -> CpuClocks.parseKhz(text("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")) }
        if (cur.isEmpty()) return null
        val top = CpuClocks.parseKhz(text("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")) ?: CpuClocks.parseKhz(text("/sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq")) ?: return null
        return cur.max() to top
    }

    private fun record(boost: Boolean, a: Pair<Long, Long>, b: Pair<Long, Long>) {
        val say: String? = synchronized(stats) {
            if (!stats.add(boost, a.first, b.first, a.second)) null
            else stats.total().let { n -> if (n == 6 || n == 20 || n == 60) stats.line() else null }
        }
        if (say != null) Health.log("cpu", "scroll-clocks", say)
    }
}
