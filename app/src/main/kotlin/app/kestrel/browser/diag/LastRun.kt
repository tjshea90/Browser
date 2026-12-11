package app.kestrel.browser.diag

import android.content.Context
import android.os.SystemClock
import app.kestrel.browser.Io
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * CR1 (owner message 2026-11-18: "The app crashed when i went to youtube ... i'm just concerned that it crashed in the first place. Investigate."): how did the LAST run end?
 *
 * Android 10 has no exit-reason API, [CrashNote] only sees an uncaught Java exception and the engine's own crash reports only see a native crash inside the engine, so an app that
 * Android ended for memory (or a main-process crash that left no report) left NOTHING: everything in the Health ring died with the process. This keeps a few lines on disk, written only
 * when something notable happens (the screen comes or goes, a page finished loading, Android asked for memory, the engine's page process died): no timer, no polling, a file of about 2 KB
 * replaced through the IO thread. The next start reads it and Diagnostics says whether the last run ended in front of the person (not an ordinary close), in the background (Android
 * took it back: ordinary) or on purpose, with the facts that sort a crash from a kill: the crash note, the engine's reports, the last memory figures, a restart of the whole tablet.
 * Nothing leaves the device; a private tab writes none of these lines (the page lines come from [PageTimes], which never starts for a private tab).
 */
object LastRun {
    private const val FILE = "last-run.txt"
    private val ENDED_FILES = arrayOf("last-run-ended.txt", "last-run-ended-2.txt", "last-run-ended-3.txt")   // CR1f: the three newest runs that did not end quietly (a second abnormal end used to overwrite the first)
    private const val HEADER = "kestrel-last-run 1"
    const val KEEP_DAYS = 7
    private const val MAX_EVENTS = 40
    private const val LAZY_MS = 1500L
    private const val TICK_MS = 15_000L
    /** DG1 (owner Diagnostics 2026-11-19: two runs ended 4-9 s after the first start following an install, and "ran about 0 min" could not say more): the first minute of a run is sampled every 2 s, so the note says how many seconds it lived. */
    private const val FAST_TICK_MS = 2_000L
    private const val FAST_WINDOW_MS = 60_000L
    /** DG1: a package update ends the running process some seconds before the new build's install time is stamped; this many ms either side still counts as "the update ended it". */
    private const val UPDATE_BEFORE_MS = 120_000L
    private const val UPDATE_AFTER_MS = 5_000L
    /** DG1: a run that began within this long after its build was installed is "the first start after an install". */
    private const val FIRST_RUN_MS = 10 * 60_000L
    private const val MAX_CHARS = 12_000

    private val lock = Any()
    /** CR1f (owner 2026-11-18, doraby: the note stopped 1.3 s after the start and could not say crash or freeze): the lazy flush used to wait on the MAIN looper, so a frozen screen thread stopped the note too. It has its own daemon thread now. */
    private val timer = java.util.concurrent.ScheduledThreadPoolExecutor(1) { r -> Thread(r, "kestrel-lastrun").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
        .apply { setKeepAliveTime(5, java.util.concurrent.TimeUnit.SECONDS); allowCoreThreadTimeOut(true) }
    @Volatile internal var lazyMs = LAZY_MS
    private var dir: File? = null
    private var appCtx: Context? = null
    private var lastFlushAt = 0L
    private var memLine = ""
    private var memPrev = ""
    private var pid = 0
    private var build = ""
    /** DG1: when this build was installed (PackageInfo.lastUpdateTime); written into the note so the NEXT start can tell an update from a crash and a first start from a later one. */
    private var installAt = 0L
    /** Test hooks: pretend to be another build / another install time (Robolectric has one fixed package). */
    @Volatile internal var buildOverride: String? = null
    @Volatile internal var installAtOverride: Long? = null
    private var startedAt = 0L
    private var state = "starting"
    private var stateAt = 0L
    private val events = ArrayDeque<String>()
    private var flushQueued = false
    private var previous: String? = null
    private var previousAbnormal = false

    /** The Health lines worth keeping on disk; everything else (touches, frames, scrolling) stays in the RAM ring. */
    fun wants(layer: String, event: String): Boolean = when (layer) {
        "life" -> true
        "mem" -> event == "trim"
        "page" -> event == "loaded" || event == "error"
        "gecko" -> event == "onKill" || event == "onCrash" || event.startsWith("recover-")
        "ui" -> event == "STALL" || event.trim() == "at"                       // CR1f: the screen thread is blocked, and the stack it is blocked in (written by the watchdog thread, not by the blocked one)
        "start" -> event == "paint" || event == "runtime" || event == "oat" || event == "art"   // how far the start got, and (DG1) whether Android had compiled the app yet in a run that died early
        "tabs" -> event == "early-cover"
        "engine" -> event == "warm-start" || event == "runtime-ready"
        else -> false
    }

    /** Called by [Health.log] for the lines [wants] accepts. Cheap: a lock and a queue; the file is written later on the IO thread. */
    fun note(layer: String, event: String, line: String, now: Long = System.currentTimeMillis()) {
        var urgent = false
        synchronized(lock) {
            if (dir == null) return
            if (layer == "life") {
                when (event) {
                    "resume" -> { state = "fg"; stateAt = now; urgent = true }
                    "pause", "stop" -> { state = "bg"; stateAt = now; urgent = true }
                }
            }
            if (layer == "gecko" || (layer == "ui" && event == "STALL")) urgent = true
            if (events.size >= MAX_EVENTS) events.removeFirst()
            events.addLast(line.take(220))
            if (!urgent && flushQueued) return
            if (!urgent) flushQueued = true
        }
        if (urgent) Io.exec { flush() }
        else try { timer.schedule({ Io.exec { flush() } }, lazyMs, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: Exception) { Io.exec { flush() } }
    }

    /**
     * First thing in the UI process (Application.onCreate): the file of the run that just ended is read on the IO thread, and kept for [KEEP_DAYS] days when it did not end quietly
     * (the next start would overwrite it), then this run's own file is started. The crash facts are decided HERE because only now is the window of the earlier run known.
     */
    fun begin(ctx: Context, now: Long = System.currentTimeMillis()) {
        val app = ctx.applicationContext
        val d = app.filesDir
        synchronized(lock) {
            dir = d; appCtx = app; pid = android.os.Process.myPid(); startedAt = now; state = "starting"; stateAt = now; events.clear(); flushQueued = false
            var inst = 0L
            build = try {
                @Suppress("DEPRECATION") val pi = app.packageManager.getPackageInfo(app.packageName, 0)
                inst = pi.lastUpdateTime
                @Suppress("DEPRECATION") "${pi.versionName} (code ${pi.versionCode})"
            } catch (e: Exception) { "?" }
            buildOverride?.let { build = it }
            installAt = installAtOverride ?: inst
        }
        Io.exec {
            try {
                val old = File(d, FILE)
                if (old.isFile) {
                    val bootAt = now - SystemClock.elapsedRealtime()
                    val (myBuild, myInstall) = synchronized(lock) { build to installAt }
                    val text = old.readText().take(MAX_CHARS) + "\nnextStart=$now\nnextBuild=$myBuild\nnextInstallAt=$myInstall\nbootAt=$bootAt\ncrashAt=${CrashNote.noteTime(app)}\nengineAt=${CrashNote.newestEngineReportAt(app)}\n"
                    val abnormal = read(text).abnormal
                    synchronized(lock) { previous = text; previousAbnormal = abnormal }
                    if (abnormal) keep(d, text)
                }
            } catch (e: Exception) { /* the report is a help, never a risk */ }
            flush()
        }
    }

    /** CR1f: the newest abnormal run goes first; the two before it move down; the oldest falls off. */
    private fun keep(d: File, text: String) {
        try {
            File(d, ENDED_FILES[2]).delete()
            File(d, ENDED_FILES[1]).renameTo(File(d, ENDED_FILES[2]))
            File(d, ENDED_FILES[0]).renameTo(File(d, ENDED_FILES[1]))
            File(d, ENDED_FILES[0]).writeText(text)
        } catch (e: Exception) { /* the report is a help, never a risk */ }
    }

    /**
     * CR1g (owner 2026-11-18: "the app just disappeared and went to the home screen", no crash note, no engine report, 1 GB "free"): an ending from outside leaves no hook, so the last SAMPLE is the evidence. Called by the
     * UI watchdog thread (never the main thread) about every 250 ms while the app is in front; writes the note at most every [TICK_MS].
     */
    fun tick(now: Long = System.currentTimeMillis()) {
        synchronized(lock) { if (dir == null || state != "fg" || now - lastFlushAt < (if (now - startedAt in 0 until FAST_WINDOW_MS) FAST_TICK_MS else TICK_MS)) return; lastFlushAt = now }
        Io.exec { flush(now) }
    }

    /** LD4: the memory picture as plain numbers: `memFreeMb`, `memAvailMb`, `memCachedMb`, `swapFreeMb`, the kernel's memory pressure (`psiSome10` / `psiFull10` = avg10 x 100, when the kernel has it) and the resident memory of each of this app's processes (`rss<Name>Mb`, `rssSumMb`). */
    internal fun memoryNumbers(ctx: Context?): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        try {
            val mi = java.io.File("/proc/meminfo").readLines()
            fun kb(key: String): Long = mi.firstOrNull { it.startsWith("$key:") }?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull() ?: -1L
            for ((k, f) in listOf("memFreeMb" to "MemFree", "memAvailMb" to "MemAvailable", "memCachedMb" to "Cached", "swapFreeMb" to "SwapFree")) kb(f).let { if (it >= 0) out[k] = it / 1024 }
        } catch (e: Exception) { /* none */ }
        try {
            val psi = java.io.File("/proc/pressure/memory")
            if (psi.canRead()) for (l in psi.readLines()) {
                val a = Regex("avg10=([0-9.]+)").find(l)?.groupValues?.get(1)?.toDoubleOrNull() ?: continue
                out[if (l.startsWith("some")) "psiSome10" else "psiFull10"] = (a * 100).toLong()
            }
        } catch (e: Exception) { /* none on this kernel */ }
        try {
            val am = ctx?.getSystemService(android.app.ActivityManager::class.java)
            val prefix = (ctx?.packageName ?: "") + ":"
            var total = 0L
            for (p in am?.runningAppProcesses ?: emptyList()) {
                if (!(p.processName == ctx?.packageName || p.processName.startsWith(prefix))) continue
                val rss = try { java.io.File("/proc/${p.pid}/status").readLines().firstOrNull { it.startsWith("VmRSS:") }?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull() ?: -1L } catch (e: Exception) { -1L }
                if (rss < 0) continue
                total += rss
                val n = p.processName.substringAfter(':', "main").substringBefore('_').filter { it.isLetterOrDigit() }.replaceFirstChar { it.uppercase() }.take(12)
                if (n.isNotEmpty() && !out.containsKey("rss${n}Mb")) out["rss${n}Mb"] = rss / 1024
            }
            if (total > 0) out["rssSumMb"] = total / 1024
        } catch (e: Exception) { /* best effort */ }
        for ((k, v) in ProcMem.numbers()) out.putIfAbsent(k, v)         // ND1e: the page process too (it is hidden from /proc on Android 10, so the lines above only ever saw the main process)
        return out
    }

    /** What the memory looks like right now, in one line: free / available / swap, the kernel's pressure figure when it has one, and the resident memory of every process of this app. */
    internal fun memorySnapshot(ctx: Context?): String {
        val sb = StringBuilder()
        try {
            val mi = java.io.File("/proc/meminfo").readLines()
            fun kb(key: String): Long = mi.firstOrNull { it.startsWith("$key:") }?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull() ?: -1L
            sb.append("free=").append(kb("MemFree") / 1024).append("MB avail=").append(kb("MemAvailable") / 1024).append("MB cached=").append(kb("Cached") / 1024).append("MB swapfree=").append(kb("SwapFree") / 1024).append("MB")
        } catch (e: Exception) { sb.append("meminfo=?") }
        try {
            val psi = java.io.File("/proc/pressure/memory")
            if (psi.canRead()) sb.append(" psi{").append(psi.readLines().joinToString(" ") { it.replace("total=", "t=") }).append('}')
        } catch (e: Exception) { /* none on this kernel */ }
        try {
            val am = ctx?.getSystemService(android.app.ActivityManager::class.java)
            val prefix = (ctx?.packageName ?: "") + ":"
            var total = 0L
            val parts = ArrayList<String>()
            for (p in am?.runningAppProcesses ?: emptyList()) {
                if (!(p.processName == ctx?.packageName || p.processName.startsWith(prefix))) continue
                val rss = try { java.io.File("/proc/${p.pid}/status").readLines().firstOrNull { it.startsWith("VmRSS:") }?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull() ?: -1L } catch (e: Exception) { -1L }
                if (rss >= 0) { total += rss; parts.add(p.processName.substringAfter(':', "main").substringBefore('_').take(14) + "=" + rss / 1024 + "MB") }
            }
            if (parts.isNotEmpty()) sb.append(" app{").append(parts.joinToString(" ")).append(" sum=").append(total / 1024).append("MB}")
        } catch (e: Exception) { /* best effort */ }
        try {
            if (ctx != null && System.currentTimeMillis() - startedAt in 0 until 90_000L) sb.append(" inst{").append(app.kestrel.browser.update.UpdateManager.sessionsLine(ctx)).append('}')      // ND4: was an install still running while this run lived (the first start after an update)?
        } catch (e: Exception) { /* best effort */ }
        return sb.toString().take(520)
    }

    /** The process ends on purpose (nothing left to do, [app.kestrel.browser.ProcessLife]): written at once, on the caller's thread, because the next line kills the process. */
    fun markExit(now: Long = System.currentTimeMillis()) {
        synchronized(lock) { if (dir == null) return; state = "exit"; stateAt = now }
        flush(now)
    }

    private fun flush(now: Long = System.currentTimeMillis()) {
        val avail = try { Health.memAvailableMb() } catch (e: Exception) { -1 }   // read before the lock is taken: it opens /proc/meminfo
        val snap = memorySnapshot(synchronized(lock) { appCtx })                    // CR1g: the app's own memory, from this thread (never the main thread)
        val text: String
        val d: File
        synchronized(lock) {
            d = dir ?: return
            flushQueued = false
            lastFlushAt = now
            if (snap != memLine) { memPrev = memLine; memLine = snap }
            val sb = StringBuilder(2048)
            sb.append(HEADER).append('\n').append("pid=").append(pid).append('\n').append("build=").append(build).append('\n')
                .append("started=").append(startedAt).append('\n').append("installAt=").append(installAt).append('\n').append("state=").append(state).append('\n').append("stateAt=").append(stateAt).append('\n').append("saved=").append(now).append('\n')
            sb.append("availMb=").append(avail).append('\n')
            if (memPrev.isNotEmpty()) sb.append("mem0=").append(memPrev).append('\n')
            if (memLine.isNotEmpty()) sb.append("mem=").append(memLine).append('\n')
            for (e in events) sb.append("ev=").append(e).append('\n')
            text = sb.toString()
        }
        try {
            val tmp = File(d, "$FILE.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(File(d, FILE))) File(d, FILE).writeText(text)
        } catch (e: Exception) { /* a full disk must not hurt the browser */ }
    }

    /** What a stored file says. [abnormal] = the app was in front of the person when it ended and did not close on purpose. */
    internal class Ended(val lines: List<String>, val abnormal: Boolean)

    private fun kv(text: String, key: String): String? { val p = "$key="; for (l in text.lineSequence()) if (l.startsWith(p)) return l.substring(p.length); return null }
    private fun kvLong(text: String, key: String): Long = kv(text, key)?.toLongOrNull() ?: 0L

    internal fun read(text: String): Ended {
        if (!text.startsWith(HEADER)) return Ended(listOf("Last run: no readable note"), false)
        val st = kv(text, "state") ?: "?"
        val started = kvLong(text, "started"); val stateAt = kvLong(text, "stateAt"); val saved = kvLong(text, "saved")
        val next = kvLong(text, "nextStart"); val bootAt = kvLong(text, "bootAt"); val crashAt = kvLong(text, "crashAt"); val engineAt = kvLong(text, "engineAt")
        val avail = kvLong(text, "availMb")
        val mem = kv(text, "mem"); val mem0 = kv(text, "mem0")
        val last = maxOf(saved, stateAt)
        val ranMs = if (last > started && started > 0) last - started else 0L
        val ranText = if (ranMs < 120_000) "${ranMs / 1000} s" else "${ranMs / 60_000} min"       // DG1: seconds while the run was young, so "0 min" never hides a 4 s life
        val myBuild = kv(text, "build"); val nextBuild = kv(text, "nextBuild")
        val installAt = kvLong(text, "installAt"); val nextInstall = kvLong(text, "nextInstallAt")
        val sinceInstall = if (installAt > 0 && started >= installAt) started - installAt else -1L
        val firstRun = sinceInstall in 0..FIRST_RUN_MS
        val upTo = if (next > 0) next else Long.MAX_VALUE
        val crashed = crashAt in started..upTo && crashAt > 0
        val engine = engineAt in started..upTo && engineAt > 0
        val stalled = text.lineSequence().any { it.startsWith("ev=") && it.contains(" ui STALL ") }
        // DG1: an update replaces the app and ends the running process; the new build's install time lands just after the old run's last note
        val updated = st == "fg" && nextBuild != null && myBuild != null && nextBuild != myBuild && nextInstall > 0 && (nextInstall - last) in -UPDATE_AFTER_MS..UPDATE_BEFORE_MS && !crashed && !engine && !stalled
        // UPD1: the run waited on the "Finishing the update" screen and never went on into the browser: Android ended it when its install was done (expected); or the person tapped "Open anyway"
        val evLines = text.lineSequence().filter { it.startsWith("ev=") }.toList()
        val waitedForInstall = evLines.any { it.contains(" life update-wait ") } && evLines.none { it.contains(" life update-wait-done ") }
        val openedAnyway = evLines.any { it.contains(" life update-wait-done how=tapped") }
        val out = ArrayList<String>()
        val abnormal = st == "fg" && !updated && !waitedForInstall
        val head = when {
            waitedForInstall -> "Last run waited on the \"Finishing the update\" screen and Android closed it when its install was done (Android's own rule for an update: expected, not a crash)."
            updated -> "Last run was ended by an UPDATE (a newer build was installed over it while it was on screen: a normal part of updating, not a crash)."
            st == "exit" -> "Last run ended on purpose (the app was closed with nothing left to do)."
            st == "bg" -> "Last run was in the background when it ended (Android takes back background apps when it needs the memory: an ordinary end, not a crash)."
            st == "starting" -> "Last run never reached the screen (a background job such as the daily check, or it ended while starting)."
            else -> "Last run ended WHILE ON SCREEN: that is not an ordinary close."
        }
        out.add(head)
        out.add("  build ${myBuild ?: "?"}, started ${stamp(started)}, last note ${stamp(last)} (ran about $ranText), memory free at the last note: ${if (avail >= 0) "$avail MB" else "?"}")
        if (firstRun) out.add("  This run was the FIRST START after its build was installed (it started ${sinceInstall / 1000} s after the install at ${stamp(installAt)}).")
        if (mem != null) out.add("  memory at the last note: $mem")
        if (mem0 != null && mem0 != mem) out.add("  memory at the note before: $mem0")
        if (abnormal) {
            val sumMb = Regex("sum=(\\d+)MB").find(mem ?: "")?.groupValues?.get(1)?.toLongOrNull() ?: -1L
            val lowMem = (avail in 0..300) || (Regex("avail=(\\d+)MB").find(mem ?: "")?.groupValues?.get(1)?.toLongOrNull() ?: Long.MAX_VALUE) in 0..300
            val rebooted = bootAt > 0 && saved > 0 && bootAt > saved + 5_000   // a tablet that restarted came back at least some seconds after the last note
            val held = if (sumMb >= 0) " The app held about $sumMb MB at the last note." else ""
            out.add("  " + when {
                stalled -> "Cause: the app's SCREEN THREAD WAS FROZEN (a STALL line below names where it was stuck): a freeze, not a crash; the app was probably closed by hand or by Android afterwards."
                crashed -> "Cause: an uncaught Java exception (the crash note is shown below as EARLIER CRASH)."
                rebooted -> "Cause: the whole tablet restarted after the last note (empty battery or a restart), not the app."
                engine -> "Cause: probably the engine: it wrote crash report(s) during this run (see Engine crash reports below; a page process crash alone does not close the app, a main process one does)."
                firstRun && ranMs < 120_000 && openedAnyway -> "Cause: \"Open Kestrel now anyway\" was tapped on the \"Finishing the update\" screen while Android was still installing; Android closed the app when the install was done (expected).$held"
                firstRun && ranMs < 120_000 -> "Cause: NO crash note and NO engine crash report, and this was the FIRST START after an install, ended after only about $ranText: look at the install itself (the system compiling the app, the installer, the engine's first start on an app that is not compiled yet) before blaming a page or the memory.$held"
                lowMem -> "Cause: NO crash note and NO engine crash report, and the memory was LOW at the last note: Android's memory killer ended the app (the memory line above shows who held it)."
                else -> "Cause: NO crash note and NO engine crash report, so the process was ended from outside (a native crash that left no report, Android's memory killer, or Force stop).$held"
            })
        }
        val ev = text.lineSequence().filter { it.startsWith("ev=") }.map { it.substring(3) }.toList()
        if (ev.isNotEmpty()) { out.add("  last events (newest last):"); for (e in ev.takeLast(16)) out.add("    $e") }
        return Ended(out, abnormal)
    }

    /** Lines for the Diagnostics report: the earlier run that did not end quietly (kept [KEEP_DAYS] days), or one line about the run before this one. */
    fun reportLines(ctx: Context, now: Long = System.currentTimeMillis()): List<String> {
        val out = ArrayList<String>()
        val prev: String?
        val prevAbnormal: Boolean
        synchronized(lock) { prev = previous; prevAbnormal = previousAbnormal }
        val kept = ArrayList<String>()                                              // CR1f: up to three runs that did not end quietly, newest first, each for KEEP_DAYS days
        for (n in ENDED_FILES) {
            val f = File(ctx.filesDir, n)
            try { if (f.isFile && now - f.lastModified() <= KEEP_DAYS * 86_400_000L) kept.add(f.readText()) } catch (e: Exception) { /* skip */ }
        }
        if (prev != null && prevAbnormal) out.addAll(read(prev).lines) else if (prev != null) out.add(read(prev).lines.first())
        val prevStarted = if (prev != null) kv(prev, "started") else null
        val earlier = kept.filter { !(prevAbnormal && kv(it, "started") == prevStarted) }       // (the run that just ended is the first kept file when it was abnormal: not told twice)
        for ((i, k) in earlier.withIndex()) {
            out.add(if (i == 0) "An EARLIER run (before the one above) did not end quietly - kept $KEEP_DAYS days:" else "An EVEN EARLIER run did not end quietly:")
            out.addAll(read(k).lines.map { "  $it" })
        }
        if (prev == null && kept.isEmpty()) out.add("Last run: no earlier note (first start since this version, or the files were cleared).")
        return out
    }

    private fun stamp(ms: Long): String = if (ms <= 0) "?" else SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))

    /** Test hook: forget this process's state so a test can start a fresh "run". */
    /** LD1: did the run before this one end badly (a crash, a kill, a freeze)? The live diagnostics send sooner after one. */
    fun previousEndedBadly(): Boolean = synchronized(lock) { previousAbnormal }

    internal fun resetForTest() { synchronized(lock) { dir = null; previous = null; previousAbnormal = false; events.clear(); flushQueued = false; state = "starting" } }
}
