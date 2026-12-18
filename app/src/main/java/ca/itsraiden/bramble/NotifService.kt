package ca.itsraiden.bramble

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Passes every notification on to [NotifStore]. */
open class Feed : NotificationListenerService(), NotifStore.Backend {
    protected open val on get() = true
    override fun onListenerConnected() {
        if (!on) return
        NotifStore.backend = this
        Incoming.reset(runCatching { activeNotifications }.getOrNull().orEmpty().toList(), currentRanking)
    }
    override fun onListenerDisconnected() { if (NotifStore.backend === this) { NotifStore.backend = null; NotifStore.reset(emptyList()) } }
    override fun onNotificationPosted(sbn: StatusBarNotification) { if (on) Incoming.post(sbn, currentRanking) }
    override fun onNotificationRemoved(sbn: StatusBarNotification) { if (on) NotifStore.drop(sbn.key) }

    override fun dismiss(key: String) { runCatching { cancelNotification(key) } }
    override fun snooze(key: String, ms: Long) { runCatching { snoozeNotification(key, ms) } }
}

/** Notifications for Bramble as a normal app, once notification access is turned on. */
class NotifService : Feed() {
    // Built into the system, SystemFeed does this without asking.
    override val on get() = SystemFeed.now == null
    override fun onCreate() { super.onCreate(); NotifStore.init(this) }
    override fun onListenerConnected() { live = this; super.onListenerConnected() }
    override fun onListenerDisconnected() { if (live === this) live = null; super.onListenerDisconnected(); if (allowed(this)) requestRebind(me(this)) }
    override fun onDestroy() { if (live === this) live = null; super.onDestroy() }

    companion object {
        private var live: NotifService? = null
        /** Picks the job back up when the system feed stops. */
        fun resume() { live?.onListenerConnected() }
        fun me(c: Context) = ComponentName(c, NotifService::class.java)
        fun allowed(c: Context) = c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(me(c))
    }
}

/** Registered the way Android's own shade is, so the Hub needs no setting turned on and can't be switched off by accident. */
class SystemFeed : Feed() {
    companion object {
        var now: SystemFeed? = null; private set
        fun start(c: Context) { if (now == null) SystemFeed().let { now = it; if (!Powers.listen(c, it, ComponentName(c, SystemFeed::class.java))) now = null } }
        fun stop() { val f = now ?: return; now = null; Powers.unlisten(f); if (NotifStore.backend === f) { NotifStore.backend = null; NotifStore.reset(emptyList()) }; NotifService.resume() }
    }
}
