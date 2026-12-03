package app.kestrel.browser.diag

import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import app.kestrel.browser.Io
import app.kestrel.core.diag.CpuReport
import app.kestrel.core.diag.CpuSeries
import app.kestrel.core.diag.ProcStat
import app.kestrel.core.livediag.CpuClocks
import java.io.File

/**
 * Which process, and which thread, is working flat out when a page or a video lags (AO1, owner message 29: "the video player and web page animations ... are still slow and laggy").
 *
 * Every [EVERY_MS] while the browser is on screen it reads the CPU time of each of the app's own processes (the parent, the page process `tab`, the graphics process, ...) from `/proc/<pid>/stat`: five tiny
 * file reads, no network, nothing at all while the browser is in the background. A process that used more than [BUSY_PCT] % of a core in a reading is looked at thread by thread for one second, so the
 * Diagnostics line can say "tab 98 %: GeckoMain 71, DOM Worker 20" (the page's own script and layout are the limit) or "MediaPDecoder 60" (a video decoded in software). The last five minutes are kept; the
 * line is built when Diagnostics opens, so the lag is still in it a minute after it happened.
 */
object CpuMeter {
    private const val EVERY_MS = 5_000L
    private const val BUSY_PCT = 70.0
    private const val SNAP_MS = 1_000L
    private const val MIN_GAP_MS = 2_000L
    private const val WINDOW_MS = 300_000L

    private class Proc(val name: String) {
        var ticks = -1L
        var at = 0L
        var snapping = false
        var loggedAt = -1_000_000L
        val series = CpuSeries(60)
    }

    private class Moment(val at: Long, val who: String, val pct: Double, val threads: String)

    private val clk: Int = try { Os.sysconf(OsConstants._SC_CLK_TCK).toInt().coerceAtLeast(1) } catch (e: Throwable) { 100 }
    private val lock = Any()
    private val procs = HashMap<Int, Proc>()
    private val moments = ArrayList<Moment>()
    @Volatile private var running = false
    @Volatile private var pkg = ""
    private val cores = Runtime.getRuntime().availableProcessors()

    private val queued = java.util.concurrent.atomic.AtomicBoolean(false)

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            // one reading waiting at a time: the IO lane is a single low-priority thread, and on a loaded tablet readings that piled up would run back to back, a few milliseconds apart
            if (queued.compareAndSet(false, true)) Io.exec { try { sample() } catch (e: Exception) { /* a meter never breaks the browser */ } finally { queued.set(false) } }
            Io.main.postDelayed(this, EVERY_MS)
        }
    }

    /** Called when the browser comes to the front. */
    fun start(packageName: String) {
        pkg = packageName
        if (running) return
        running = true
        Io.main.postDelayed(tick, EVERY_MS)
    }

    /** Called when it goes to the background: no wake-ups at all. The readings kept stay. */
    fun stop() {
        running = false
        Io.main.removeCallbacks(tick)
        synchronized(lock) { for (p in procs.values) { p.ticks = -1L } } // the gap while away is not a reading
    }

    private fun readText(path: String): String? = try { File(path).readText() } catch (e: Exception) { null }

    private fun nameOf(pid: Int): String? {
        val raw = readText("/proc/$pid/cmdline") ?: return null
        val n = raw.substringBefore('\u0000')
        return if (pkg.isNotEmpty() && n.startsWith(pkg)) n else null
    }

    /** `app.kestrel.browser.gecko:sandboxed_tab_disable_art_image_39` -> `tab`; the main process -> `parent`. */
    internal fun short(name: String): String = name.substringAfter(':', "").let { n ->
        if (n.isEmpty()) "parent" else n.removePrefix("sandboxed_").replace(Regex("_disable_art_image_\\d*$"), "").ifEmpty { n }
    }

    private fun sample() {
        val now = SystemClock.elapsedRealtime()
        val dirs = File("/proc").list() ?: return
        val seen = HashSet<Int>()
        for (d in dirs) {
            val pid = d.toIntOrNull() ?: continue
            var p = synchronized(lock) { procs[pid] }
            if (p == null) { val n = nameOf(pid) ?: continue; p = Proc(n); synchronized(lock) { procs[pid] = p } }
            val t = ProcStat.ticks(readText("/proc/$pid/stat") ?: continue) ?: continue
            seen.add(pid)
            if (p.ticks >= 0 && now - p.at < MIN_GAP_MS) continue // too soon after the last reading: the kernel counts in 10 ms ticks, so a short gap would turn one tick into hundreds of percent
            if (p.ticks >= 0) {
                val pct = minOf(ProcStat.percent(t - p.ticks, now - p.at, clk), cores * 100.0)
                synchronized(lock) { p.series.add(now, pct) }
                if (pct >= BUSY_PCT && !p.snapping) snapshot(pid, p, now, pct)
            }
            p.ticks = t; p.at = now
        }
        synchronized(lock) { procs.keys.retainAll(seen) }
    }

    /** The threads of a process that has been busy: their CPU time now and a second later. */
    private fun snapshot(pid: Int, p: Proc, now: Long, pct: Double) {
        p.snapping = true
        val before = threadTicks(pid)
        val t0 = SystemClock.elapsedRealtime()
        Io.main.postDelayed({
            Io.exec {
                try {
                    val after = threadTicks(pid)
                    val dt = SystemClock.elapsedRealtime() - t0
                    val top = after.mapNotNull { (tid, a) -> val b = before[tid] ?: return@mapNotNull null; a.first to minOf(ProcStat.percent(a.second - b.second, dt, clk), 100.0) }
                        .filter { it.second >= 3.0 }.sortedByDescending { it.second }.take(3)
                        .joinToString(", ") { "${it.first} ${it.second.toInt()}" }
                    val said = top.ifEmpty { "no single thread stood out" }
                    synchronized(lock) {
                        moments.add(Moment(now, short(p.name), pct, said))
                        while (moments.size > 6) moments.removeAt(0)
                    }
                    if (now - p.loggedAt > 30_000) { p.loggedAt = now; Health.log("cpu", "busy", "${short(p.name)} ${pct.toInt()} % [$said]" + sysLoad() + clocks()) }
                } catch (e: Exception) { /* gone */ } finally { p.snapping = false }
            }
        }, SNAP_MS)
    }

    /** ND1e: the system's run queue right now (`/proc/loadavg`: the one-minute load and the number of tasks running this instant), appended to a busy moment: is the whole tablet saturated while one process is busy? Empty where the file cannot be read. */
    private fun sysLoad(): String = try {
        val f = File("/proc/loadavg").readText().trim().split(' ')
        if (f.size >= 4 && f[0].length < 8) " | sys load ${f[0]} run ${f[3].substringBefore('/').filter { it.isDigit() }}" else ""
    } catch (e: Exception) { "" }

    /**
     * YL1c: what the cores run at right now (cpufreq `scaling_cur_freq`, kHz) and the chip's top clock, appended to a busy moment: a slow chip (the cores are already at the top clock, nothing to tune) or a held-back
     * one (the governor or the heat keeps them low)? Five tiny reads on the IO lane, once per busy moment at most every 30 s; a tablet that does not let an app read them gives " | clocks unreadable" (and the digest says so once).
     */
    private fun clocks(): String = try {
        val cur = (0 until cores.coerceAtMost(8)).map { i -> CpuClocks.parseKhz(readText("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")) }
        val top = CpuClocks.parseKhz(readText("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")) ?: CpuClocks.parseKhz(readText("/sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq"))
        CpuClocks.line(cur, top)
    } catch (e: Exception) { "" }

    /** thread id -> (thread name, ticks) of one process. */
    private fun threadTicks(pid: Int): Map<Int, Pair<String, Long>> {
        val out = HashMap<Int, Pair<String, Long>>()
        for (t in File("/proc/$pid/task").list() ?: return out) {
            val tid = t.toIntOrNull() ?: continue
            val s = readText("/proc/$pid/task/$tid/stat") ?: continue
            val ticks = ProcStat.ticks(s) ?: continue
            out[tid] = (ProcStat.comm(s) ?: "?") to ticks
        }
        return out
    }

    /** LD4: the mean CPU (percent of ONE core) of the process called [name] ("parent", "tab") over the last [windowMs] (readings come every 5 s, so a short window holds only a few); -1 when it has no reading. */
    fun recentMean(name: String, windowMs: Long): Long {
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            val p = procs.values.firstOrNull { short(it.name) == name && it.series.size > 0 } ?: return -1L
            val w = windowMs.coerceIn(5_000L, WINDOW_MS)
            return p.series.mean(now, w).toLong()
        }
    }

    /** LD4: the numbers of the Diagnostics CPU line for the live diagnostics: per process (parent, tab, gpu ...) `cpu<Name>Avg` and `cpu<Name>Peak` over the last 5 minutes and `cpu<Name>Now` (the newest reading), in percent of ONE core. */
    fun numbers(): Map<String, Long> {
        val now = SystemClock.elapsedRealtime()
        val out = LinkedHashMap<String, Long>()
        synchronized(lock) {
            for (p in procs.values.filter { it.series.size > 0 }.sortedByDescending { it.series.mean(now, WINDOW_MS) }.take(6)) {
                val n = short(p.name).filter { it.isLetterOrDigit() }.replaceFirstChar { it.uppercase() }.take(12)
                if (n.isEmpty() || out.containsKey("cpu${n}Avg")) continue
                out["cpu${n}Avg"] = p.series.mean(now, WINDOW_MS).toLong(); out["cpu${n}Peak"] = (p.series.peak()?.second ?: 0.0).toLong(); out["cpu${n}Now"] = (p.series.last() ?: 0.0).toLong()
            }
        }
        return out
    }

    /** The Diagnostics line. */
    fun line(): String {
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            val rows = procs.values.filter { it.series.size > 0 }.sortedByDescending { it.series.mean(now, WINDOW_MS) }
                .map { p -> CpuReport.Row(short(p.name), p.series.mean(now, WINDOW_MS).toInt(), (p.series.peak()?.second ?: 0.0).toInt()) }
            val ms = moments.map { m -> CpuReport.Moment(now - m.at, m.who, m.pct.toInt(), m.threads) }
            return CpuReport.line(cores, (EVERY_MS / 1000).toInt(), BUSY_PCT.toInt(), rows, ms)
        }
    }
}
