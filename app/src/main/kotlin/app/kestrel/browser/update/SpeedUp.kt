package app.kestrel.browser.update

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import android.os.SystemClock
import app.kestrel.browser.Io
import app.kestrel.browser.ProcessLife
import app.kestrel.browser.diag.AutoTuneQuiet
import app.kestrel.browser.diag.Health
import app.kestrel.core.update.CompileRules
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/**
 * SPF1: an APK installed by hand on the tablet (Android 10) is only verified and then interpreted until Android's idle-and-charging job compiles it. This does that job once, right after the install: it hands Android the
 * app's own profile (`assets/speed/primary.prof`, the whole app, made at build time by gradle/speed-profile.gradle) and has Android compile the app from it, in Android's own low-priority process. An update from inside
 * the app came with its `.dm` and is compiled already: then this only looks and stops. The rules are core [CompileRules]; when anything fails, the app runs as it did before. No permission, no library, no network.
 */
object SpeedUp {
    /** The compile is running: the process is not ended in the middle of it ([ProcessLife]). */
    @Volatile var running = false
        private set
    @Volatile private var started = false

    /**
     * Android's word that this app was replaced ([UpdatedReceiver]): compile now, before anybody opens it. This process was started for that word alone; it runs the old way, so it ends when nothing needs it.
     * The word can come 10 to 15 s late: when a screen is open by then, that start is not made slower still: [afterFirstScreen] does it 30 s after the first screen. A process that had a screen keeps its own time to end.
     */
    fun afterInstall(ctx: Context) { if (!ProcessLife.uiAlive) start(ctx) { if (!ProcessLife.coldStartHandled) ProcessLife.maybeExit(0) } }

    /** The very first install (no such word is sent), or the app was opened right after an install by hand: the first screen has been up for a while. The running process is left alone; its next start is the fast one. */
    fun afterFirstScreen(ctx: Context) = start(ctx) { }

    private fun start(ctx: Context, compiledNow: () -> Unit) {
        if (Build.VERSION.SDK_INT > CompileRules.MAX_SDK || started) return
        started = true
        val app = ctx.applicationContext
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            running = true
            val done = try { run(app) } catch (e: Exception) { Health.log("start", "compile", "failed: ${e.javaClass.simpleName}"); false } finally { running = false }
            if (done) Io.main.post { compiledNow() }
        }, "kestrel-compile").apply { isDaemon = true }.start()
    }

    /** True: compiled just now. */
    private fun run(app: Context): Boolean {
        val s = app.getSharedPreferences("kestrel_speedup", Context.MODE_PRIVATE)
        val at = app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
        val tries = if (s.getLong("tried", -1L) == at) s.getInt("tries", 0) else 0
        val debuggable = (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!CompileRules.due(Build.VERSION.SDK_INT, debuggable, at, s.getLong("done", -1L), s.getLong("tried", -1L), tries)) return false
        if (machineCode(app) > 0L) { s.edit().putLong("done", at).commit(); return false }      // the updater's .dm or Android's own nightly job did it
        if (AutoTuneQuiet.active(app)) return false                                             // never beside a measurement
        s.edit().putLong("tried", at).putInt("tries", tries + 1).commit()                       // before the try: a crash here can never repeat for ever
        val t = SystemClock.elapsedRealtime()
        val said = if (handOver(app)) compile(app.packageName) else "no profile"
        val size = machineCode(app)
        if (size > 0L) s.edit().putLong("done", at).commit()
        Health.log("start", "compile", "${if (size > 0L) "compiled" else "not compiled"} in ${SystemClock.elapsedRealtime() - t} ms, ${size / 1024} KB, try ${tries + 1}, used from the next start: $said")
        return size > 0L
    }

    /** Puts the profile where Android 9 and newer keep what they learn about an app; this app may write its own. */
    private fun handOver(app: Context): Boolean = try {
        val f = File("/data/misc/profiles/cur/${Process.myUid() / 100000}/${app.packageName}/primary.prof")
        app.assets.open("speed/primary.prof").use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } }
        true
    } catch (e: Exception) { Health.log("start", "compile", "profile not handed over: ${e.javaClass.simpleName}"); false }

    private fun compile(pkg: String): String {
        var p: java.lang.Process? = null
        return try {
            p = ProcessBuilder("/system/bin/cmd", "package", "compile", "-m", "speed-profile", "-f", pkg).redirectErrorStream(true).start()
            p.outputStream.close()
            val said = p.inputStream.bufferedReader().use { it.readText() }.trim().take(200)
            said + if (p.waitFor(5, TimeUnit.SECONDS)) "" else " (still running)"
        } catch (e: Exception) { e.javaClass.simpleName } finally { p?.destroy() }
    }

    /** Bytes of machine code Android has for this install; 0 when it has none to speak of. */
    private fun machineCode(app: Context): Long {
        val apk = File(app.applicationInfo.sourceDir)
        val dex = ZipFile(apk).use { z -> z.entries().asSequence().filter { it.name.startsWith("classes") && it.name.endsWith(".dex") }.sumOf { it.size } }
        for (isa in arrayOf("arm", "arm64", "x86", "x86_64")) {
            val n = File(apk.parentFile, "oat/$isa/base.odex").length()
            if (CompileRules.compiled(n, dex)) return n
        }
        return 0L
    }
}
