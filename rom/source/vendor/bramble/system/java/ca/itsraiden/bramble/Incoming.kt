package ca.itsraiden.bramble

import android.app.Notification
import android.app.NotificationManager
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification

/** Takes notifications as Android hands them over, and puts them in the Hub. The same wherever the Hub is running. */
object Incoming {
    fun reset(all: List<StatusBarNotification>, m: RankingMap?) = NotifStore.reset(all.map { convert(it, m) })
    /** [fresh] is off for the ones that were already there. Only new ones deserve a banner. */
    fun post(sbn: StatusBarNotification, m: RankingMap?, fresh: Boolean = true) {
        val known = NotifStore.find(sbn.key) != null; val i = convert(sbn, m); NotifStore.put(i)
        if (fresh && i.loud && !(known && sbn.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)) NotifStore.arrived(i)
    }
    private fun convert(sbn: StatusBarNotification, m: RankingMap?): HubItem {
        val r = Ranking(); val known = m?.getRanking(sbn.key, r) == true
        return HubItem.from(sbn, known && r.importance <= NotificationManager.IMPORTANCE_LOW, known && loud(sbn, r), if (known) r.lockscreenVisibilityOverride.takeIf { it != VISIBILITY_NO_OVERRIDE } else null, known && sensitive(r))
    }
    /** Android spots one-time codes itself. Newer versions only. */
    private fun sensitive(r: Ranking) = runCatching { Ranking::class.java.getMethod("hasSensitiveContent").invoke(r) as Boolean }.getOrDefault(false)
    private const val VISIBILITY_NO_OVERRIDE = -1000
    /** The same test Android uses for its own banners: important, not held back by Do Not Disturb, not a silent group member. */
    private fun loud(sbn: StatusBarNotification, r: Ranking): Boolean {
        val n = sbn.notification; val summary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val hushed = n.group != null && (n.group == "silent" || n.groupAlertBehavior == (if (summary) Notification.GROUP_ALERT_CHILDREN else Notification.GROUP_ALERT_SUMMARY))
        return r.importance >= NotificationManager.IMPORTANCE_HIGH && r.suppressedVisualEffects and NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK == 0 && !hushed && !r.isSuspended
    }
}
