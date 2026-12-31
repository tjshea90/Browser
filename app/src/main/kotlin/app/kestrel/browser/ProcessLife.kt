package app.kestrel.browser

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.diag.LastRun
import app.kestrel.browser.diag.LiveDiag
import app.kestrel.browser.download.DownloadController
import app.kestrel.browser.shield.FilterUpdater
import app.kestrel.browser.update.SpeedUp
import app.kestrel.browser.update.UpdateManager

/**
 * When the process may go. The user quits by swiping the app away; Android then kills the process by itself unless a foreground service (a download) is still running.
 * This covers the rest: a process that was started WITHOUT a screen (the daily update check, a finished download's service, an installer result) must not linger once its work is done,
 * and a swiped-away app whose downloads have just finished must not keep the engine's memory. Everything that finishes work calls [maybeExit]; it only exits when nothing needs the process.
 */
object ProcessLife {
    /** An Activity exists (or is being re-created for a configuration change). */
    @Volatile var uiAlive = false
    /** AH3 F1: how many browser screens exist (counted in onCreate and onDestroy, main thread). [uiAlive] alone said "no screen" in the WebView build always, and in Kestrel G after the Auto-tune screen over the browser was left. */
    @Volatile var browserScreens = 0
    /** The Activity is started and not yet stopped: on screen, screen on. Download threads lower their priority only then. */
    @Volatile var uiVisible = false
    /** The first Activity of this process has been created (decides "clear browsing data when the app is closed": a cold start means it was closed). */
    @Volatile var coldStartHandled = false
    /** KR1: the keep-the-page-ready service is running (the app is away on purpose and must not end itself); set and cleared by geckoapp KeepReadyService. */
    @Volatile var keepReady = false

    private val main = Handler(Looper.getMainLooper())
    private val check = Runnable { exitIfIdle() }
    @Volatile private var app: Context? = null

    /** Called once from Application.onCreate of the UI process (needed to find this app's other processes when it exits). */
    fun init(ctx: Context) { app = ctx.applicationContext }

    /** Cancel a pending exit (a screen appeared). */
    fun cancel() { main.removeCallbacks(check) }

    /** Exit the process after [delayMs] unless something needs it by then (the delay lets the engine flush its profile and the notification disappear). */
    fun maybeExit(delayMs: Long = 2000) { main.removeCallbacks(check); main.postDelayed(check, delayMs) }

    private fun exitIfIdle() {
        if (uiAlive || browserScreens > 0) return
        if (keepReady) return                                         // KR1: the person has not closed the app, it only waits in the background
        // AUD8 A11: a downloaded update being hashed, or filter lists being fetched and saved, end by themselves within seconds to minutes and nobody calls back afterwards: look again then.
        // AUD9 C7: every busy state of the updater is looked at again too (a check, the hand-over, Android's install dialog end without calling back); 60 s while that dialog waits for the person
        if (UpdateManager.verifyingNow() || FilterUpdater.running || UpdateManager.busy() || SpeedUp.running) {   // SPF1: also while Android compiles a fresh install
            main.removeCallbacks(check); main.postDelayed(check, if (UpdateManager.state.phase == UpdateManager.Phase.INSTALLING) 60_000L else 10_000L); return
        }
        if (DownloadController.needsService()) return
        LastRun.markExit() // CR1: the next start must know this end was on purpose
        // DSW1c: an exit on purpose with no screen left is an ordinary end, never a start that did not settle (the start marks of THIS process go; an older process's mark stays as the evidence it is)
        app?.let { c -> try { Prefs.get(c).endStartMarksNow(onlyThisProcess = true) } catch (e: Exception) { /* ending anyway */ } }
        LiveDiag.saveNow() // DSW1b: the last lines of this process (fewer than one flush) are kept
        endSiblings()
        Process.killProcess(Process.myPid())
    }

    /**
     * The engine's helper processes (content, GPU, crash helper) end with the main process, except the crash helper: it stays behind as a cached process holding about 50 MB until Android
     * needs the room. Everything this app started is ours to end, so do it here instead of leaving it to the system's memory killer.
     */
    private fun endSiblings() {
        val ctx = app ?: return
        try {
            val me = Process.myPid()
            val prefix = ctx.packageName + ":"
            for (p in ctx.getSystemService(ActivityManager::class.java)?.runningAppProcesses ?: return) if (p.pid != me && p.processName.startsWith(prefix)) Process.killProcess(p.pid)
        } catch (e: Exception) { /* best effort: the system cleans up anyway */ }
    }
}
