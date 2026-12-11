package app.kestrel.browser

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import app.kestrel.browser.diag.Health
import app.kestrel.core.mem.KeepReady

/**
 * KR1 (owner 2026-11-27, "Use the newest diagnostics and improve the browser as much as possible"; research/DIAG_2026-11-27.md section 2.3). While the app is away, this one quiet foreground service keeps
 * the process out of Android's "cached" class, so the memory killer of this Android 10 Go tablet takes other things first and the page is still there when the person comes back (the diagnostics show
 * the engine's content process killed 7 times in 17 hours, always while the app was away, and a 25 to 30 second reload of claude.ai after each).
 *
 * It does nothing else: no network, no timers except the one that ends it, no wake lock. It ends when the app comes back to the front ([stop], called from onStart), after the time the person chose
 * (Settings > Appearance > Keep the page ready when I leave), when the task is removed (swiped away, or cleared from Recents, for example by the Launcher's Back to custom launcher tidy), or by the
 * notification's "Let go" button. The notification is silent, has no status-bar icon (importance MIN), says nothing about any page and is hidden on the lock screen (not in the shade of an unlocked tablet).
 *
 * KH1 (owner 2026-12-04: after the Launcher's Back to custom launcher tile "the kestrel notification which keeps web pages alive stays in the notification panel"): a removed task must end the hold.
 * AUD1a (owner paste 2026-12-11, the crash of 2026-12-10 17:52:34, `RemoteServiceException: Context.startForegroundService() did not then call Service.startForeground()`): the first fix for KH1 was the manifest's
 * `android:stopWithTask="true"`, which makes the SYSTEM bring the service down with its task. The tablet's own upload shows the run ending `life pause`, `life stop`, `life destroy finishing=true` within 100 ms (a swipe-away
 * in Recents) and the hold's startForegroundService() inside that same moment: Android 8 to 11 crash an app whose service is brought down by the system while the system still waits for startForeground(), even though
 * the service had already called it. So since this fix NOTHING stops this service from outside the app: (1) the hold is asked for [KeepReady.START_DELAY_MS] after the app was left and dropped when the app returns or is
 * destroyed first ([startSoon], [cancelPending]); (2) `stopWithTask` is false and the service ends ITSELF in [onTaskRemoved], which only runs after onCreate went foreground; (3) the activity's onDestroy (finishing) asks
 * [stop], which stops a service that exists and tells one that is still on its way to end itself right after it went foreground (core KeepReady.stopStep).
 */
@SuppressLint("NotificationPermission")
class KeepReadyService : Service() {
    companion object {
        const val ACTION_LET_GO = "app.kestrel.browser.KEEP_READY_LET_GO"
        private const val EXTRA_MINUTES = "minutes"
        private const val CHANNEL = "keep_ready"
        private const val ID = 4713

        /** Why the last hold ended, set by whoever ends it; empty when Android ended it (the task was swiped away, or the process was killed). */
        @Volatile private var endWhy = ""
        /** A start was asked for and no stop since: a quick leave-and-return can ask for the stop before the system has created the service (then [ProcessLife.keepReady] is still false), and it must still be stopped. */
        @Volatile private var requested = false

        private val main = Handler(Looper.getMainLooper())
        private var pending: Runnable? = null

        /**
         * HWA1d-1 (research/HWA1_VERIFICATION_2026-12-11.md): told on the main thread when a hold really runs (true: the service is foreground and its period is armed) and when it ends (false). The screen
         * (BrowserActivity) sets it and takes it back when it is destroyed. Why: the engine binds its page process with BIND_WAIVE_PRIORITY once no tab is active, so the foreground service alone protects only this
         * process; the screen gives the tab in front PRIORITY_HIGH for the time of the hold, which keeps the page process bound as important.
         */
        @Volatile var holdListener: ((Boolean) -> Unit)? = null
        private fun tell(on: Boolean) { try { holdListener?.invoke(on) } catch (e: Throwable) { /* a courtesy: nothing in it may break the hold */ } }

        /** Called from onStop: asks for the hold [KeepReady.startDelayMs] later (at once from Android 12), and only if the app is still away and its screen still exists then. */
        fun startSoon(ctx: Context, minutes: Int) {
            cancelPending()
            val delay = KeepReady.startDelayMs(Build.VERSION.SDK_INT)
            if (delay <= 0L) { start(ctx, minutes); return }
            val app = ctx.applicationContext
            val r = Runnable {
                pending = null
                if (!ProcessLife.uiVisible && ProcessLife.uiAlive) start(app, minutes) else Health.count("keepready.cancelled")
            }
            pending = r
            main.postDelayed(r, delay)
        }

        /** The ask that has not started anything yet is dropped (the app came back, or its screen was destroyed). True when there was one. Main thread. */
        fun cancelPending(): Boolean {
            val r = pending ?: return false
            main.removeCallbacks(r); pending = null; Health.count("keepready.cancelled")
            return true
        }

        fun start(ctx: Context, minutes: Int) {
            try { endWhy = ""; requested = true; ctx.startForegroundService(Intent(ctx, KeepReadyService::class.java).putExtra(EXTRA_MINUTES, minutes)) }
            catch (e: Exception) { requested = false; Health.count("keepready.refused"); Health.log("life", "keep-ready-refused", e.javaClass.simpleName) }   // Android 12 and newer can refuse a start from the background: the app is then simply cached like before
        }

        /** The app is back in front (or the person turned the choice off): the hold is no longer needed. A service that was started with startForegroundService() and is stopped BEFORE it has called startForeground()
         * crashes the app on Android 8 to 11 (`RemoteServiceException ... did not then call Service.startForeground()`, seen in the alpha111 run of 2026-11-27 07:09 after a quick leave and return): so stopService
         * goes only to a service that exists (core KeepReady.stopStep); one that is still on its way ends itself in onStartCommand, after it has gone foreground. */
        fun stop(ctx: Context, why: String = "returned") {
            if (cancelPending()) return                       // the hold was only asked for and nothing exists yet: nothing to stop
            when (KeepReady.stopStep(requested, ProcessLife.keepReady)) {
                KeepReady.StopStep.NOTHING -> return
                KeepReady.StopStep.STOP_SERVICE -> { requested = false; endWhy = why; try { ctx.stopService(Intent(ctx, KeepReadyService::class.java)) } catch (e: Exception) { /* already gone */ } }
                KeepReady.StopStep.LET_IT_END_ITSELF -> { requested = false; endWhy = why }
            }
        }

        fun line(ctx: Context, choice: Int): String =
            "Keep the page ready when the app is left (KR1): " + KeepReady.words(choice) + "; held " + Health.counter("keepready.start") + " time(s) this run, ended by: returning " + Health.counter("keepready.end.returned") + ", the time " +
                Health.counter("keepready.end.time") + ", Let go " + Health.counter("keepready.end.letgo") + ", Android (task swiped away) " + Health.counter("keepready.end.removed") + "; refused by Android " + Health.counter("keepready.refused") +
                "; asks dropped before they started (quick return or swipe-away, AUD1a) " + Health.counter("keepready.cancelled") + "; held right now: " + ProcessLife.keepReady + "; engine kills while the app was away " + Health.counter("gecko.kill.away") + " (" + Health.counter("gecko.kill.away.held") + " of them while held), in front " + Health.counter("gecko.kill.front")
    }

    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { endWhy = "time"; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    private var startedAt = 0L

    override fun onCreate() {
        super.onCreate()
        startedAt = SystemClock.elapsedRealtime()
        ProcessLife.keepReady = true
        Health.count("keepready.start")
        if (!promoteSafely(60)) return
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_LET_GO) { endWhy = "letgo"; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        val minutes = (intent?.getIntExtra(EXTRA_MINUTES, 60) ?: 60).coerceIn(1, 24 * 60)
        if (!promoteSafely(minutes)) return START_NOT_STICKY   // every startForegroundService() call must be answered with startForeground(), also when the service already runs
        if (!requested) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }   // the person came back before the system created this service (see stop): it went foreground as Android demands, and ends now
        handler.removeCallbacks(timeout); handler.postDelayed(timeout, minutes * 60_000L)
        startedAt = SystemClock.elapsedRealtime()   // AUD6 (Muse Y7): held= counts from the start of the period that is running (a second start re-arms the full period)
        Health.log("life", "keep-ready", "minutes=$minutes")
        tell(true)                                          // HWA1d-1: the page process is held too, from now until onDestroy
        return START_NOT_STICKY                             // never brought back by Android after a kill: a hold only makes sense while the page is still in this process
    }

    /** Go foreground; if Android or the notification system refuses, say so and stop: a hold that cannot start must never take the browser down with it. */
    private fun promoteSafely(minutes: Int): Boolean = try { promote(minutes); true } catch (e: Throwable) {
        endWhy = "refused"; Health.count("keepready.refused"); Health.log("life", "keep-ready-refused", "promote " + e.javaClass.simpleName)
        // Android 8 to 11 crash an app whose service was started with startForegroundService() and stops without ever calling startForeground(): try the plainest notification once, then stop
        try { val n = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_tabs).build(); if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, n) } catch (x: Throwable) { /* nothing more to try */ }
        try { stopSelf() } catch (x: Throwable) { /* gone */ }
        false
    }

    private fun promote(minutes: Int) {
        val n = notification(minutes)
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, n)
    }

    private fun notification(minutes: Int): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(CHANNEL, "Keeping the page ready", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false); lockscreenVisibility = Notification.VISIBILITY_SECRET })
        val open = packageManager.getLaunchIntentForPackage(packageName)?.apply { addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK) } ?: Intent()
        val letGo = PendingIntent.getService(this, 7, Intent(this, KeepReadyService::class.java).setAction(ACTION_LET_GO), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_tabs)
            .setOngoing(true).setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_SECRET)
            .setContentTitle("Kestrel is keeping your page ready")
            .setContentText("For up to " + (if (minutes >= 120) "${minutes / 60} hours" else if (minutes == 60) "1 hour" else "$minutes minutes") + ". Tap to open.")
            .setContentIntent(PendingIntent.getActivity(this, 8, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .addAction(Notification.Action.Builder(null, "Let go", letGo).build())
            .build()
    }

    /** AUD1a: the task was swiped away (or cleared from Recents): the hold ends from INSIDE, after onCreate went foreground (the system does not stop it: `stopWithTask` is false in the manifest, see the class note). */
    override fun onTaskRemoved(rootIntent: Intent?) {
        endWhy = "removed"
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (e: Throwable) { /* gone */ }
        try { stopSelf() } catch (e: Throwable) { /* gone */ }
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        val why = endWhy.ifEmpty { "removed" }
        endWhy = ""
        ProcessLife.keepReady = false; requested = false
        Health.count("keepready.end.$why")
        Health.log("life", "keep-ready-end", "why=$why held=${(SystemClock.elapsedRealtime() - startedAt) / 1000}s")
        tell(false)                                         // HWA1d-1: the page process goes back to the engine's own rule (waived while no tab is active)
        super.onDestroy()
        if (!ProcessLife.uiAlive) ProcessLife.maybeExit()      // nothing is on screen and nothing needs the process any more: the app is closed (a swipe, or the time ran out)
    }
}
