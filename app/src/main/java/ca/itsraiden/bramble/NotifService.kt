package ca.itsraiden.bramble

import android.app.Notification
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
        NotifStore.reset(runCatching { activeNotifications }.getOrNull().orEmpty().map(::convert))
    }
    override fun onListenerDisconnected() { if (NotifStore.backend === this) { NotifStore.backend = null; NotifStore.reset(emptyList()) } }
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!on) return
        val known = NotifStore.find(sbn.key) != null; val i = convert(sbn); NotifStore.put(i)
        if (i.loud && !(known && sbn.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)) NotifStore.arrived(i)
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification) { if (on) NotifStore.drop(sbn.key) }

    private fun convert(sbn: StatusBarNotification): HubItem {
        val r = Ranking(); val known = currentRanking?.getRanking(sbn.key, r) == true
        return HubItem.from(sbn, known && r.importance <= NotificationManager.IMPORTANCE_LOW, known && loud(sbn, r), if (known) r.lockscreenVisibilityOverride.takeIf { it != VISIBILITY_NO_OVERRIDE } else null, known && sensitive(r))
    }
    /** Android spots one-time codes itself. Newer versions only. */
    private fun sensitive(r: Ranking) = runCatching { Ranking::class.java.getMethod("hasSensitiveContent").invoke(r) as Boolean }.getOrDefault(false)
    private val VISIBILITY_NO_OVERRIDE = -1000
    /** The same test Android uses for its own banners: important, not held back by Do Not Disturb, not a silent group member. */
    private fun loud(sbn: StatusBarNotification, r: Ranking): Boolean {
        val n = sbn.notification; val summary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val hushed = n.group != null && (n.group == "silent" || n.groupAlertBehavior == (if (summary) Notification.GROUP_ALERT_CHILDREN else Notification.GROUP_ALERT_SUMMARY))
        return r.importance >= NotificationManager.IMPORTANCE_HIGH && r.suppressedVisualEffects and NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK == 0 && !hushed && !r.isSuspended
    }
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
