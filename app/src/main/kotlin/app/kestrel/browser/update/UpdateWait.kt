package app.kestrel.browser.update

import android.app.Activity
import android.content.Intent
import app.kestrel.browser.diag.Health
import app.kestrel.core.update.InstallWait
import java.io.File

/**
 * UPD1 (owner 2026-12-11: "Why does the app always close the first time i open it after an update"; research/UPD1_CLOSE_AFTER_UPDATE.md): the browser's start asks [needed] first.
 * Opened while Android is still finishing the install of this very build, it starts nothing (no engine, no ad-block lists, no tabs) and shows [UpdateWaitActivity] instead:
 * Android stops every process of the app when it is done, so all of that would be thrown away, and the tablet's cores are busy compiling the app.
 */
object UpdateWait {
    const val EXTRA_ORIGINAL = "app.kestrel.browser.UPDATE_WAIT_ORIGINAL"
    /** On the intent that leaves the waiting screen: never wait twice ("Open anyway", the install is done, or two minutes passed). */
    const val EXTRA_WAITED = "app.kestrel.browser.UPDATE_WAITED"
    /** The APK file of a build is written just before its install: an older file can never be an install in progress, and no system call is made for it. */
    private const val APK_AGE_MS = 24L * 3600_000L

    /** True when [a] must not start the browser now. Every ordinary start pays one file date; only a start within a day of an install asks the system's installer. */
    fun needed(a: Activity): Boolean = try {
        if (a.intent?.getBooleanExtra(EXTRA_WAITED, false) == true) false
        else {
            val now = System.currentTimeMillis()
            val apk = File(a.applicationInfo.sourceDir).lastModified()
            if (apk > 0L && now - apk > APK_AGE_MS) false
            else InstallWait.finishing(now, UpdateManager.installedAt(a), UpdateManager.sessionStates(a))
        }
    } catch (e: Throwable) { false }      // in doubt the browser starts as it always did

    /** Shows the waiting screen in the same task; the intent that opened the app (a link, the launcher) is handed on when the wait is over. False = it could not be shown: start the browser as always. */
    fun open(a: Activity): Boolean = try {
        a.startActivity(Intent(a, UpdateWaitActivity::class.java).putExtra(EXTRA_ORIGINAL, a.intent))
        Health.count("update.waitStart")
        Health.log("life", "update-wait", "opened ${(System.currentTimeMillis() - UpdateManager.installedAt(a)) / 1000} s after the install, Android still finishing it: ${UpdateManager.sessionsLine(a)}")
        true
    } catch (e: Exception) { Health.log("update", "wait-refused", e.javaClass.simpleName); false }
}
