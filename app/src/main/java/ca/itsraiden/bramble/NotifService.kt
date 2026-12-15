package ca.itsraiden.bramble

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifService : NotificationListenerService(), NotifStore.Backend {
    override fun onCreate() { super.onCreate(); NotifStore.init(this) }
    override fun onListenerConnected() {
        NotifStore.backend = this
        NotifStore.reset(runCatching { activeNotifications }.getOrNull().orEmpty().map(::convert))
    }
    override fun onListenerDisconnected() {
        if (NotifStore.backend === this) { NotifStore.backend = null; NotifStore.reset(emptyList()) }
        if (allowed(this)) requestRebind(me(this))
    }
    override fun onNotificationPosted(sbn: StatusBarNotification) = NotifStore.put(convert(sbn))
    override fun onNotificationRemoved(sbn: StatusBarNotification) = NotifStore.drop(sbn.key)
    private fun convert(sbn: StatusBarNotification): HubItem {
        val r = Ranking()
        val quiet = currentRanking?.getRanking(sbn.key, r) == true && r.importance <= NotificationManager.IMPORTANCE_LOW
        return HubItem.from(sbn, quiet)
    }
    override fun dismiss(key: String) { runCatching { cancelNotification(key) } }
    override fun snooze(key: String, ms: Long) { runCatching { snoozeNotification(key, ms) } }

    companion object {
        fun me(c: Context) = ComponentName(c, NotifService::class.java)
        fun allowed(c: Context) = c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(me(c))
    }
}
