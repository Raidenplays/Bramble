package ca.itsraiden.bramble

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.session.MediaSession
import android.os.Bundle
import android.service.notification.StatusBarNotification

class Msg(val sender: String?, val text: CharSequence, val time: Long)

class HubItem(
    val key: String, val pkg: String, val title: String, val text: String, val time: Long,
    val messages: List<Msg>, val ongoing: Boolean, val clearable: Boolean, val autoCancel: Boolean,
    val open: PendingIntent?, val actions: List<Notification.Action>, val reply: Notification.Action?,
    val groupKey: String, val isSummary: Boolean, val picture: Icon?, val bigPicture: Bitmap?,
    val media: MediaSession.Token?, val progress: Int, val progressMax: Int, val spinning: Boolean,
    val chronoSince: Long?, val quiet: Boolean,
    /** Worth a banner. */
    val loud: Boolean = false,
    /** Opens full screen when the phone is locked, as calls and alarms do. */
    val full: PendingIntent? = null, val call: Boolean = false,
    /** How much of it may show while the phone is locked. [sensitive] means it holds a code or similar. */
    val visibility: Int = Notification.VISIBILITY_PRIVATE, val sensitive: Boolean = false,
    /** The plain one-color icon apps give for the status bar. */
    val mark: Icon? = null,
    val category: String? = null, val color: Int = 0,
    /** Set for email and Bluesky, which the Hub keeps whether or not there's a notification. See [HubPost]. */
    val kept: HubPost.Kept? = null,
) {
    val stamp get() = "$key|$time|${text.hashCode()}"

    companion object {
        @Suppress("DEPRECATION")
        fun from(sbn: StatusBarNotification, quiet: Boolean = false, loud: Boolean = false, visibility: Int? = null, sensitive: Boolean = false): HubItem {
            val n = sbn.notification; val x = n.extras
            fun s(k: String) = x.getCharSequence(k)?.toString()?.trim().orEmpty()
            val msgs = runCatching {
                Notification.MessagingStyle.Message.getMessagesFromBundleArray(x.getParcelableArray(Notification.EXTRA_MESSAGES))
                    .map { Msg(it.senderPerson?.name?.toString(), it.text ?: "", it.timestamp) }
            }.getOrDefault(emptyList())
            val lines = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { Msg("", it, 0) }.orEmpty()
            val big = s(Notification.EXTRA_BIG_TEXT)
            val media = x.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
            val max = x.getInt(Notification.EXTRA_PROGRESS_MAX); val spin = x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
            // Calls keep their buttons apart from the rest.
            val calls = listOf("android.declineIntent" to "Decline", "android.hangUpIntent" to "Hang up", "android.answerIntent" to "Answer").mapNotNull { (k, t) ->
                runCatching { x.getParcelable<PendingIntent>(k) }.getOrNull()?.let { Notification.Action.Builder(null as Icon?, t, it).build() } }
            val own = n.actions?.toList().orEmpty()
            // Most Android versions list them with the rest as well.
            val all = calls.filter { c -> own.none { it.actionIntent == c.actionIntent } } + own
            val reply = all.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
            val text = msgs.lastOrNull()?.text?.toString() ?: s(Notification.EXTRA_TEXT).ifEmpty { big.ifEmpty { lines.lastOrNull()?.text?.toString().orEmpty() } }
            val body = when {
                msgs.isNotEmpty() -> msgs
                big.length > text.length -> listOf(Msg("", big, sbn.postTime))
                lines.isNotEmpty() -> lines
                else -> listOf(Msg("", text, sbn.postTime))
            }
            return HubItem(
                sbn.key, sbn.packageName,
                s(Notification.EXTRA_CONVERSATION_TITLE).ifEmpty { s(Notification.EXTRA_TITLE) }, text,
                if (n.`when` > 0 && n.`when` <= System.currentTimeMillis()) n.`when` else sbn.postTime, body,
                sbn.isOngoing || media != null || max > 0 && sbn.isOngoing, sbn.isClearable,
                n.flags and Notification.FLAG_AUTO_CANCEL != 0, n.contentIntent,
                all.filter { it !== reply }, reply, sbn.groupKey ?: sbn.key,
                n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                n.getLargeIcon(), runCatching { x.getParcelable<Bitmap>(Notification.EXTRA_PICTURE) }.getOrNull(), media,
                x.getInt(Notification.EXTRA_PROGRESS), max, spin,
                if (x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && n.`when` > 0) n.`when` else null, quiet,
                loud, n.fullScreenIntent, n.fullScreenIntent != null && (n.category == Notification.CATEGORY_CALL || n.category == Notification.CATEGORY_ALARM || calls.isNotEmpty()),
                visibility ?: n.visibility, sensitive, n.smallIcon, n.category, n.color,
            )
        }
    }
}

/** One source of truth for notifications. The Hub, Active Frames and icon badges all read from here. */
object NotifStore {
    interface Backend { fun dismiss(key: String); fun snooze(key: String, ms: Long) }

    var backend: Backend? = null
        set(v) { field = v; changed() }
    /** Called when something new deserves a banner. */
    var arrived: (HubItem) -> Unit = {}
    private val items = LinkedHashMap<String, HubItem>()
    private var kept: List<HubItem> = emptyList()
    fun file(l: List<HubItem>) { kept = l; changed() }
    /** The notification for a message the Hub already lists. It makes the banner and the red mark, and isn't shown twice. */
    private fun tag(i: HubItem) = if (i.pkg == HubPost.PKG) i.key.split('|').getOrNull(3)?.toLongOrNull() else null
    private val read = HashSet<String>()
    private val seen = HashSet<String>()
    private val listeners = LinkedHashSet<() -> Unit>()
    private var prefs: SharedPreferences? = null
    var muted: Set<String> = emptySet(); private set
    var priority: Set<String> = emptySet(); private set

    fun init(c: Context) {
        if (prefs != null) return
        prefs = c.applicationContext.getSharedPreferences("hub", Context.MODE_PRIVATE).also {
            muted = it.getStringSet("muted", null)?.toSet().orEmpty()
            priority = it.getStringSet("priority", null)?.toSet().orEmpty()
            read += it.getStringSet("read", null).orEmpty(); seen += it.getStringSet("seen", null).orEmpty()
        }
        save()
    }

    fun listen(l: () -> Unit) { listeners += l }
    fun unlisten(l: () -> Unit) { listeners -= l }
    private fun changed() = listeners.toList().forEach { it() }
    /** What has been read, seen, muted and put first, as it last stood. Safe to read from any thread. */
    @Volatile var marks: Map<String, List<String>> = emptyMap(); private set
    /** Hears about every mark made here, so another copy of the Hub can be told. See [HubLink]. */
    var told: (op: String, what: List<String>) -> Unit = { _, _ -> }
    private fun save() {
        marks = mapOf("read" to read.toList(), "seen" to seen.toList(), "mute" to muted.toList(), "first" to priority.toList())
        prefs?.edit()?.putStringSet("read", read.toSet())?.putStringSet("seen", seen.toSet())
            ?.putStringSet("muted", muted)?.putStringSet("priority", priority)?.apply()
    }
    /** Makes a mark that was made somewhere else. */
    fun hear(op: String, what: List<String>) {
        val did = when (op) {
            "read" -> read.addAll(what); "seen" -> seen.addAll(what)
            "mute" -> { val o = muted; muted = o + what; muted != o }; "unmute" -> { val o = muted; muted = o - what.toSet(); muted != o }
            "first" -> { val o = priority; priority = o + what; priority != o }; "unfirst" -> { val o = priority; priority = o - what.toSet(); priority != o }
            else -> false
        }
        if (did) { save(); changed() }
    }
    /** Takes on the other copy's marks in place of these. */
    fun take(m: Map<String, List<String>>) {
        val r = m["read"].orEmpty().toSet(); val s = m["seen"].orEmpty().toSet(); val q = m["mute"].orEmpty().toSet(); val f = m["first"].orEmpty().toSet()
        if (r == read && s == seen && q == muted && f == priority) return
        read.clear(); read += r; seen.clear(); seen += s; muted = q; priority = f; save(); changed()
    }
    private fun mark(op: String, what: List<String>) { if (what.isNotEmpty()) { hear(op, what); told(op, what) } }

    fun reset(all: List<HubItem>) {
        items.clear(); all.forEach { items[it.key] = it }
        val live = all.mapTo(HashSet()) { it.stamp }
        if (read.retainAll(live) or seen.retainAll(live)) save()
        changed()
    }
    fun put(i: HubItem) {
        items[i.key]?.let { if (it.stamp != i.stamp) { read -= it.stamp; seen -= it.stamp } }
        items[i.key] = i; changed()
    }
    fun drop(key: String) {
        val i = items.remove(key) ?: return
        read -= i.stamp; seen -= i.stamp; save(); changed()
    }

    /** Newest first. A group's summary only shows when nothing else from that group is here. */
    fun visible(): List<HubItem> {
        val withKids = items.values.filter { !it.isSummary }.mapTo(HashSet()) { it.groupKey }
        val listed = kept.mapTo(HashSet()) { it.kept!!.id }
        return (items.values + kept).filter { tag(it) !in listed && (it.title.isNotEmpty() || it.text.isNotEmpty() || it.media != null) && !(it.isSummary && it.groupKey in withKids) }
            .sortedByDescending { it.time }
    }
    fun find(key: String) = items[key]
    fun alerts(i: HubItem) = !i.ongoing && !i.quiet && i.pkg !in muted
    fun unread(i: HubItem) = alerts(i) && if (i.kept != null) !i.kept.read else i.stamp !in read
    fun unreadCount(pkg: String? = null) = visible().count { (pkg == null || it.pkg == pkg) && unread(it) }
    /** True when something arrived since the Hub was last looked at. */
    fun spark(pkg: String? = null) = visible().any { (pkg == null || it.pkg == pkg) && unread(it) && (if (it.kept != null) news(it.kept.id) else it.stamp !in seen) }
    /** Just arrived, so it belongs on the lock screen. Old unread mail stays in the Hub. */
    fun lately(i: HubItem) = i.kept == null || items.values.any { tag(it) == i.kept.id }
    private fun news(id: Long) = items.values.any { tag(it) == id && it.stamp !in seen }
    fun latest(pkg: String) = visible().firstOrNull { it.pkg == pkg && it.media != null } ?: visible().firstOrNull { it.pkg == pkg }

    fun markSeen() = mark("seen", items.values.map { it.stamp }.filter { it !in seen })
    fun markRead(i: HubItem) { if (i.kept != null) { if (!i.kept.read) now(listOf(i)) } else if (i.stamp !in read) mark("read", listOf(i.stamp)) }
    fun markAllRead() { mark("read", items.values.map { it.stamp }.filter { it !in read }); now(kept.filter { !it.kept!!.read }) }
    /** Shown as read straight away. The Email app marks it everywhere else. */
    private fun now(l: List<HubItem>) {
        if (l.isEmpty()) return; val ids = l.map { it.kept!!.id }; HubPost.tell("read", ids)
        kept = kept.map { i -> val k = i.kept!!; if (k.id !in ids) i else HubItem(i.key, i.pkg, i.title, i.text, i.time, i.messages, false, false, false, null, emptyList(), null, i.groupKey, false, null, null, null, 0, 0, false, null, false, kept = HubPost.Kept(k.id, k.account, true, k.star, k.talk)) }; changed()
    }
    fun toggleMute(pkg: String) = mark(if (pkg in muted) "unmute" else "mute", listOf(pkg))
    fun togglePriority(pkg: String) = mark(if (pkg in priority) "unfirst" else "first", listOf(pkg))

    fun dismiss(i: HubItem) { if (i.clearable) { backend?.dismiss(i.key); drop(i.key) } }
    fun snooze(i: HubItem, ms: Long) { backend?.snooze(i.key, ms); drop(i.key) }
    fun clear(these: List<HubItem>) = these.filter { it.clearable && !it.ongoing }.forEach { i ->
        items.values.filter { it.groupKey == i.groupKey && it.clearable }.forEach { dismiss(it) }
    }

    /** Sends a notification's intent the way the shade would. Returns false if the app cancelled it. */
    fun fire(c: Context, p: PendingIntent, fill: Intent? = null): Boolean = try {
        val o = ActivityOptions.makeBasic()
        if (android.os.Build.VERSION.SDK_INT >= 34) o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        p.send(c, 0, fill, null, null, null, o.toBundle()); true
    } catch (e: PendingIntent.CanceledException) { false }

    fun open(c: Context, i: HubItem): Boolean {
        markRead(i)
        if (i.kept != null) return runCatching { c.startActivity(HubPost.open(i.kept.id)) }.isSuccess
        val ok = i.open?.let { fire(c, it) } ?: false
        if (ok && i.autoCancel) dismiss(i)
        return ok
    }

    fun reply(c: Context, i: HubItem, text: String): Boolean {
        val a = i.reply ?: return false
        val fill = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val b = Bundle().apply { a.remoteInputs.forEach { if (it.allowFreeFormInput) putCharSequence(it.resultKey, text) } }
        RemoteInput.addResultsToIntent(a.remoteInputs, fill, b)
        RemoteInput.setResultsSource(fill, RemoteInput.SOURCE_FREE_FORM_INPUT)
        markRead(i)
        return fire(c, a.actionIntent, fill)
    }
}
