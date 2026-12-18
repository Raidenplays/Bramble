package ca.itsraiden.bramble.mail

import android.app.*
import android.content.*
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import ca.itsraiden.bramble.Calls
import java.io.File

/** Banners for what's new. The Hub lists the mail itself, so these are only there to say it has come. Bluesky's use numbers below zero. */
object Notes {
    const val MAIL = "mail"; const val SKY = "sky"; const val LINE = "line"; private const val TROUBLE = "trouble"
    private lateinit var app: Context; var looking = false; private var on = false
    private val notes get() = app.getSystemService(NotificationManager::class.java)
    fun channels(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(NotificationChannel(MAIL, "New mail", NotificationManager.IMPORTANCE_HIGH), NotificationChannel(SKY, "Bluesky", NotificationManager.IMPORTANCE_HIGH), NotificationChannel(TROUBLE, "Accounts", NotificationManager.IMPORTANCE_DEFAULT), NotificationChannel(LINE, "Waiting for mail", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) }))
    fun start(c: Context) {
        if (on) return; on = true; app = c.applicationContext; channels(app); Post.arrived = ::mail; Sky.arrived = ::sky
        Post.left = { l -> if (l.isEmpty()) tidy() else l.forEach { notes.cancel("$it", 1) } }
        Post.sent = { d, why -> if (why != null) notes.notify("draft${d.id}", 1, base(TROUBLE).setContentTitle("Your message wasn't sent").setContentText(why).setContentIntent(open(Intent(MailActivity.LIST).putExtra("account", d.account), 9)).build()) }
        Post.listen { app.contentResolver.notifyChange(HubMail.AT, null) }
    }
    private fun base(ch: String) = Notification.Builder(app, ch).setSmallIcon(ca.itsraiden.bramble.system.R.drawable.i_mail).setColor(0xFF0092CC.toInt()).setAutoCancel(true)
    private fun open(i: Intent, n: Int) = PendingIntent.getActivity(app, n, i.setClass(app, MailActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun act(what: String, id: Long, free: Boolean = false) = PendingIntent.getBroadcast(app, (id * 8).toInt() + what.hashCode() % 7, Intent(app, Act::class.java).setAction(what).setData(Uri.parse("bramble:$what/$id")).putExtra("id", id), PendingIntent.FLAG_UPDATE_CURRENT or if (free) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
    private fun reply(id: Long) = Notification.Action.Builder(null, "Reply", act("reply", id, true)).addRemoteInput(RemoteInput.Builder("words").setLabel("Reply").build()).build()
    private fun button(t: String, what: String, id: Long) = Notification.Action.Builder(null, t, act(what, id)).build()
    private fun mail(l: List<Mail>) { for (m in l.take(8)) notes.notify("${m.id}", 1, base(MAIL).setCategory(Notification.CATEGORY_EMAIL).setWhen(m.time).setContentTitle(m.from.shown).setContentText(m.subject.ifEmpty { "No subject" }).setStyle(Notification.BigTextStyle().bigText(listOf(m.subject, m.preview).filter { it.isNotBlank() }.joinToString("\n")))
        .setContentIntent(open(Intent(MailActivity.OPEN).setData(Uri.parse("bramble:open/${m.id}")).putExtra("id", m.id), 1)).addAction(reply(m.id)).addAction(button("Mark as read", "read", m.id)).addAction(button("Delete", "delete", m.id)).setVisibility(Notification.VISIBILITY_PRIVATE).build()) }
    private fun sky(l: List<Sky.Note>) { for (n in l.takeLast(8)) notes.notify("${-n.id}", 1, base(SKY).setSmallIcon(R.drawable.m_sky).setColor(SKY_BLUE).setCategory(Notification.CATEGORY_SOCIAL).setWhen(n.time).setContentTitle(n.who).setContentText(n.line)
        .setContentIntent(open(Intent(MailActivity.OPEN).setData(Uri.parse("bramble:open/${-n.id}")).putExtra("id", -n.id), 1)).apply { if (n.talk) { addAction(reply(-n.id)); addAction(button("Like", "like", -n.id)) } }.setVisibility(Notification.VISIBILITY_PRIVATE).build()) }
    fun password(a: Long) { val x = Post.db.account(a) ?: return; notes.notify("password$a", 1, base(TROUBLE).setContentTitle("${x.email} needs its password again").setContentText("No new mail until then").setContentIntent(open(Intent(MailActivity.ACCOUNTS), 8)).build()) }
    /** Read or deleted on another device. */
    private fun tidy() { for (s in notes.activeNotifications) { val id = s.tag?.toLongOrNull() ?: continue; val done = if (id > 0) Post.db.mail(id)?.read != false else Post.db.note(-id)?.read != false; if (done) notes.cancel(s.tag, s.id) } }
}

/** A button on one of those. */
class Act : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Post.init(c); Notes.start(c); val id = i.getLongExtra("id", 0); val words = RemoteInput.getResultsFromIntent(i)?.getCharSequence("words")?.toString()?.trim()
        c.getSystemService(NotificationManager::class.java).cancel("$id", 1); doIt(i.action ?: return, id, words)
    }
    companion object { fun doIt(what: String, id: Long, words: String? = null) { if (id > 0) { val m = Post.db.mail(id) ?: return; when (what) {
        "read" -> Post.read(listOf(m)); "unread" -> Post.read(listOf(m), false); "star" -> Post.star(m, !m.star); "delete" -> Post.delete(listOf(m))
        "reply" -> if (!words.isNullOrEmpty()) { val a = Post.db.account(m.account) ?: return; Post.read(listOf(m)); var to = ""; Post.work(m.account, quiet = true, done = { val d = Words.answer(m, to, Post.db.body(m.id), a, false); Post.send(d.copy(body = words + d.body)) }) { to = it.replyTo(m) } }
    } } else { val n = Post.db.note(-id) ?: return; when (what) { "read" -> Sky.read(listOf(n)); "like" -> { Sky.read(listOf(n)); Sky.like(n) }; "reply" -> if (!words.isNullOrEmpty()) { Sky.read(listOf(n)); Sky.post(n.sky, words, emptyList(), n) } } } } }
}

/** What the Hub shows. Only parts of the system may ask. */
class HubMail : Calls() {
    override fun onCreate(): Boolean { Notes.start(context!!.also(Post::init)); return true }
    override fun answer(what: String, arg: String?, with: Bundle?): Bundle? {
        val ids = with?.getLongArray("ids") ?: LongArray(0); val main = android.os.Handler(android.os.Looper.getMainLooper())
        when (what) {
            "list" -> return list()
            "read" -> main.post { Post.read(ids.filter { it > 0 }.mapNotNull { Post.db.mail(it) }); Sky.read(ids.filter { it < 0 }.mapNotNull { Post.db.note(-it) }) }
            "check" -> main.post { Push.start(context!!); Post.checkAll(true); Sky.checkAll() }
            else -> main.post { ids.forEach { Act.doIt(what, it) } }
        }
        return null
    }
    companion object {
        val AT: Uri = Uri.parse("content://ca.itsraiden.bramble.mail.hub"); private const val MOST = 80
        fun list(): Bundle {
            val a = Post.db.accounts(); val s = Post.db.skies(); val items = ArrayList<Bundle>(); val whose = ArrayList<Bundle>()
            val names = a.groupBy { Providers.of(it.kind).name }
            for (x in a) { val f = Post.db.folder(x.id, Role.INBOX); val p = Providers.of(x.kind).name
                whose += Bundle().apply { putLong("id", x.id); putString("name", if (p == "Other" || names[p]!!.size > 1) x.email else p); putInt("unread", f?.unread ?: 0); putBoolean("trouble", x.trouble == "password") }
                if (f != null) for (m in Post.db.mails(listOf(f.id), MOST)) items += Bundle().apply { putLong("id", m.id); putLong("account", x.id); putString("from", m.from.shown); putString("text", m.subject.ifEmpty { m.preview.ifEmpty { "No subject" } }); putLong("time", m.time); putBoolean("read", m.read); putBoolean("star", m.star) } }
            for (x in s) { val l = Post.db.notes(x.id, MOST); whose += Bundle().apply { putLong("id", -x.id); putString("name", if (s.size > 1) "@${x.handle}" else "Bluesky"); putInt("unread", l.count { !it.read }); putBoolean("trouble", x.trouble == "password") }
                for (n in l) items += Bundle().apply { putLong("id", -n.id); putLong("account", -x.id); putString("from", n.who); putString("text", n.line); putLong("time", n.time); putBoolean("read", n.read); putBoolean("talk", n.talk) } }
            items.sortByDescending { it.getLong("time") }
            return Bundle().apply { putParcelableArrayList("items", ArrayList(items.take(MOST))); putParcelableArrayList("accounts", whose) }
        }
    }
}

/** Lends a file that came with a message to the app that opens it, and nothing else. */
class Files : ContentProvider() {
    private fun file(u: Uri): File { val root = File(context!!.cacheDir, "files").canonicalFile; val f = File(root, u.pathSegments.joinToString("/")).canonicalFile; if (!f.path.startsWith(root.path + "/") || !f.isFile) throw java.io.FileNotFoundException(); return f }
    override fun onCreate() = true
    override fun openFile(u: Uri, mode: String): ParcelFileDescriptor { if (mode != "r") throw SecurityException("Only for reading"); return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY) }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = file(u).let { f -> val c = p ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE); MatrixCursor(c).apply { addRow(c.map { when (it) { OpenableColumns.DISPLAY_NAME -> f.name; OpenableColumns.SIZE -> f.length(); else -> null } }) } }
    override fun getType(u: Uri) = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(u.lastPathSegment.orEmpty().substringAfterLast('.').lowercase()) ?: "application/octet-stream"
    override fun insert(u: Uri, v: ContentValues?) = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
    companion object { fun uri(f: File): Uri = Uri.Builder().scheme("content").authority("ca.itsraiden.bramble.mail.files").appendPath(f.parentFile!!.name).appendPath(f.name).build() }
}
