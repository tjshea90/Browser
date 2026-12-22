package app.kestrel.browser.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * UPD1: Android's own word, sent to this app alone, that it was replaced by a newer build (after the install has finished, and on Android 10 after every copy of the app that was open during
 * it was closed). The second messenger next to [InstallResultReceiver]'s STATUS_SUCCESS for the "installed, tap to open" notice; [UpdateManager.announceInstalled] posts it once per build.
 */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        try { UpdateManager.announceInstalled(ctx, "replaced") } catch (e: Throwable) { /* a notice, never a risk */ }
        try { SpeedUp.afterInstall(ctx) } catch (e: Throwable) { /* SPF1: an install by hand is compiled now; speed, never a risk */ }
    }
}
