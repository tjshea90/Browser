package app.kestrel.browser

import android.app.NotificationChannel
import android.app.NotificationManager

/**
 * SND2 (owner message 2026-12-25: "remove all sound notifications"): a notification channel that shows its notices exactly as before (same importance: the same place in the shade, the same pop-up) and plays nothing.
 *
 * Why a NEW channel id: Android keeps a channel's sound from the moment the channel exists, and code can never change it afterwards. The other way, lowering the old channel's importance, would also take away the
 * update notice's pop-up, and Android ignores it as soon as the person has changed anything in that channel (android10-release PreferencesHelper.createNotificationChannel, userLockedFields).
 * So the first notice after the update makes the silent channel from the old one's present settings (a channel the person switched OFF stays off) and then removes the old one.
 * Cost: the one call per notice that createNotificationChannel was, now getNotificationChannel.
 */
object SilentChannel {
    fun ensure(nm: NotificationManager, id: String, oldId: String, name: String, importance: Int) {
        if (nm.getNotificationChannel(id) != null) return
        val old = nm.getNotificationChannel(oldId)
        val keep = old?.importance?.takeIf { it in NotificationManager.IMPORTANCE_NONE..NotificationManager.IMPORTANCE_MAX } ?: importance
        nm.createNotificationChannel(NotificationChannel(id, name, keep).apply {
            setSound(null, null)
            if (old != null) { setShowBadge(old.canShowBadge()); enableLights(old.shouldShowLights()); if (old.shouldVibrate()) { vibrationPattern = old.vibrationPattern; enableVibration(true) } }
        })
        if (old != null) nm.deleteNotificationChannel(oldId)   // after the new one exists: two notices at the same moment can never lose the person's "off"
    }
}
