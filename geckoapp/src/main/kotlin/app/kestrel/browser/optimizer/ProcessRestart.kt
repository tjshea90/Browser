package app.kestrel.browser.optimizer

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Process

/** Restarts the whole app (new engine process) and comes back to [target]. A notification is posted first as the way back if the system ever refuses the automatic start; the new process removes it. */
object ProcessRestart {
    private const val CHANNEL = "optimizer"; const val NOTE_ID = 7301

    /** [who] names what asked for the restart in the notification that is the way back if the automatic start fails (Auto-tune, or the person's own Restart button in Settings). */
    fun restartInto(ctx: Context, target: Intent, closing: Activity? = null, who: String = "Auto-tune") {
        // VF2h: a restart on purpose (the person's button or an Auto-tune step) is never a failed start of the drawing trial or of the page-accessibility choice
        // DSW1c: written to disk before the kill (commit): an apply still on its way when the process died left the mark, and the next start counted this restart as a start that never settled
        try { app.kestrel.browser.data.Prefs.get(ctx).endStartMarksNow() } catch (e: Exception) { /* the restart itself matters more */ }
        postFallback(ctx, target, who)
        val i = Intent(ctx, RestartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra("target", target).putExtra("pid", Process.myPid())
        ctx.startActivity(i)
        // the trampoline is on its way: now end every screen of this task, so the system has no old browser screen to bring back in the new process (the emulator lab saw one come back and end the run)
        try { closing?.finishAffinity() } catch (e: Exception) { /* the kill below ends it anyway */ }
        app.kestrel.browser.Io.main.postDelayed({ app.kestrel.browser.diag.LiveDiag.saveNow(); Process.killProcess(Process.myPid()) }, 400)   // DSW1b: this process's last lines are kept
    }

    fun clearFallback(ctx: Context) { try { ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTE_ID) } catch (e: Exception) { /* none */ } }

    private fun postFallback(ctx: Context, target: Intent, who: String) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Restarts", NotificationManager.IMPORTANCE_LOW))
            val pi = PendingIntent.getActivity(ctx, 1, Intent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = android.app.Notification.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle("$who is restarting Kestrel").setContentText("If it does not come back by itself, tap here.").setContentIntent(pi).setAutoCancel(true).build()
            nm.notify(NOTE_ID, n)
        } catch (e: Exception) { /* the automatic start is the main way */ }
    }
}
