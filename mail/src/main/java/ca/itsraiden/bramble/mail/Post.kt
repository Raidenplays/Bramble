package ca.itsraiden.bramble.mail

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import javax.mail.AuthenticationFailedException
import javax.mail.MessageRemovedException
import javax.mail.SendFailedException

/** The post office: everything the screens ask for goes through here. Each account has its own thread, so a slow one holds nobody up. */
object Post {
    lateinit var app: Context; private set
    lateinit var db: Store; private set
    private val main = Handler(Looper.getMainLooper())
    private val heard = LinkedHashSet<() -> Unit>()
    class Desk(val line: Line, val thread: ScheduledExecutorService) { @Volatile var busy = 0; @Volatile var away = false }
    private val desks = ConcurrentHashMap<Long, Desk>()
    /** New mail in an inbox, for the Hub. */
    var arrived: (List<Mail>) -> Unit = {}
    var left: (List<Long>) -> Unit = {}

    fun init(c: Context, store: Store? = null) { if (!::app.isInitialized || store != null) { app = c.applicationContext; db = store ?: Store(app) } }
    fun listen(f: () -> Unit) { heard += f }
    fun unlisten(f: () -> Unit) { heard -= f }
    private val tell = Runnable { heard.toList().forEach { it() } }
    /** Something to show has changed. Bursts of it count as one. */
    fun changed() { main.removeCallbacks(tell); main.postDelayed(tell, 60) }

    fun desk(a: Long) = desks.getOrPut(a) { Desk(Line(a, db), Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "mail-$a").apply { isDaemon = true } }) }
    fun busy(a: Collection<Long>) = a.any { (desks[it]?.busy ?: 0) > 0 }
    fun away(a: Collection<Long>) = a.any { desks[it]?.away == true }

    /** Runs [f] for an account and tries once more if the connection had gone stale. [done] hears how it went, on the main thread. */
    fun work(a: Long, quiet: Boolean = false, done: (Throwable?) -> Unit = {}, f: (Line) -> Unit) {
        val d = desk(a); if (!quiet) { d.busy++; changed() }
        d.thread.execute {
            var e = runCatching { f(d.line) }.exceptionOrNull()
            if (e != null && e !is AuthenticationFailedException && e !is MessageRemovedException && db.account(a) != null) { d.line.shut(); e = runCatching { f(d.line) }.exceptionOrNull() }
            when {
                e == null -> { d.away = false; db.trouble(a, "") }
                refused(e) -> { d.line.shut(); db.trouble(a, "password") }
                e !is MessageRemovedException -> { d.line.shut(); d.away = true }
            }
            if (!quiet) d.busy--; changed(); main.post { done(e) }
        }
    }
    fun refused(e: Throwable?): Boolean = e is AuthenticationFailedException && e.message.orEmpty().let { m -> listOf("unavailable", "temporar", "try again", "too many", "limit").none { it in m.lowercase() } } || e is Web.Refused && e.code in 400..401 && "invalid_grant" in e.said

    /** Looks for new mail, and passes on what was done and written meanwhile. */
    fun check(a: Long, quiet: Boolean = false, done: (Throwable?) -> Unit = {}) { work(a, quiet, done) { l -> l.flush(); if (db.folders(a).isEmpty()) l.folders(); db.folder(a, Role.INBOX)?.let { inbox(l, it) } }; outbox(a) }
    fun checkAll(quiet: Boolean = false) = db.accounts().forEach { check(it.id, quiet) }
    private fun inbox(l: Line, f: Folder) {
        val first = db.done(f.id) == 0; val new = l.sync(f); val told = db.told(f.id); changed()
        l.fill(f)
        val most = db.known(f.id).filter { !it.extra }.maxOfOrNull { it.uid } ?: 0; if (most > told) db.told(f.id, most)
        if (!first && db.account(f.account)?.notify == true) new.filter { it.uid > told }.mapNotNull { db.mail(it.id) }.filter { !it.read }.let { if (it.isNotEmpty()) main.post { arrived(it) } }
        // Read or deleted somewhere else: it leaves the Hub too.
        main.post { left(emptyList()) }
    }
    fun open(f: Folder, done: (Throwable?) -> Unit = {}) = work(f.account, done = done) { l -> l.flush(); if (f.role == Role.INBOX) inbox(l, f) else { l.sync(f); changed(); l.fill(f) } }
    fun folders(a: Long) = work(a, quiet = true) { it.folders() }
    fun older(f: Folder, done: (Throwable?) -> Unit) = work(f.account, done = done) { l -> l.older(f); changed(); l.fill(f) }
    fun search(f: Folder, words: String, done: (Throwable?) -> Unit) = work(f.account, done = done) { it.search(f, words) }
    fun body(m: Mail, done: (Throwable?) -> Unit) = work(m.account, done = { if (it is MessageRemovedException) { db.drop(m.id); changed() }; done(it) }) { it.body(m) }

    // ---- done here at once, and passed on to the server when there is one
    private fun each(l: List<Mail>, what: String, here: (Mail) -> Unit) {
        db.together { for (m in l) { val p = db.folder(m.folder)?.path ?: continue; db.todo(m.account, p, m.uid, what); here(m) } }
        changed(); left(l.map { it.id }); l.map { it.account }.distinct().forEach { work(it, quiet = true) { x -> x.flush() } }
    }
    fun read(l: List<Mail>, v: Boolean = true) = l.filter { it.read != v }.let { if (it.isNotEmpty()) each(it, if (v) "read" else "unread") { m -> db.read(m.id, v) } }
    fun star(m: Mail, v: Boolean) = each(listOf(m), if (v) "star" else "unstar") { db.star(it.id, v) }
    /** Into the trash, or gone for good from there and from junk. */
    fun delete(l: List<Mail>) = l.groupBy { it.folder }.forEach { (f, some) ->
        val from = db.folder(f) ?: return@forEach; val to = db.folder(from.account, Role.TRASH)
        if (to == null || from.role == Role.TRASH || from.role == Role.JUNK) each(some, "delete") { db.drop(it.id) } else move(some, to)
    }
    fun forGood(m: Mail) = db.folder(m.folder)?.let { it.role == Role.TRASH || it.role == Role.JUNK || db.folder(it.account, Role.TRASH) == null } == true
    fun move(l: List<Mail>, to: Folder) {
        val some = l.filter { it.folder != to.id && it.account == to.account }; if (some.isEmpty()) return
        db.together { for (m in some) { val p = db.folder(m.folder)?.path ?: continue; db.todo(m.account, p, m.uid, "move", to.path); db.drop(m.id) } }
        changed(); left(some.map { it.id }); work(to.account, quiet = true) { it.flush() }
    }

    // ---- files
    private fun dir(n: String) = File(app.filesDir, n).apply { mkdirs() }
    fun fileOf(p: Part) = File(File(app.cacheDir, "files/${p.mail}-${p.id}"), p.name)
    fun file(m: Mail, p: Part, done: (File?, Throwable?) -> Unit) { val f = fileOf(p); if (f.exists()) done(f, null) else work(m.account, done = { done(f.takeIf { x -> x.exists() }, it) }) { if (!f.exists()) it.part(m, p, f) } }
    /** Copies a file in, as whoever lent it may take it back before it's sent. */
    fun attach(name: String, type: String, from: () -> java.io.InputStream?): Attached? = runCatching {
        val f = File(File(dir("out"), UUID.randomUUID().toString()).apply { mkdirs() }, Words.clean(name)); var n = 0L
        (from() ?: return null).use { i -> f.outputStream().use { o -> val b = ByteArray(65536); while (true) { val r = i.read(b); if (r < 0) break; n += r; if (n > MOST) { o.close(); f.parentFile?.deleteRecursively(); throw TooBig() }; o.write(b, 0, r) } } }
        Attached(f.name, type, f.path, n)
    }.getOrElse { if (it is TooBig) throw it else null }
    class TooBig : java.io.IOException()
    /** Every big service turns away mail much over this. */
    const val MOST = 18L * 1024 * 1024
    private fun tidy(d: Draft) = d.files.forEach { File(it.file).parentFile?.deleteRecursively() }

    // ---- writing
    fun keep(d: Draft) = db.save(d.copy(state = Draft.WRITING, why = "")).also { changed() }
    fun throwAway(d: Draft) { if (d.id > 0) db.dropDraft(d.id); tidy(d); changed() }
    fun send(d: Draft) {
        val a = db.account(d.account) ?: return; val host = a.email.substringAfter('@')
        db.save(d.copy(state = Draft.WAITING, why = "", time = System.currentTimeMillis(), messageId = d.messageId.ifEmpty { "<${UUID.randomUUID()}@$host>" })); changed(); outbox(d.account)
    }
    /** Sends what's waiting. Anything that can't go because there's no connection stays until there is one. */
    fun outbox(a: Long) {
        if (db.drafts(a).none { it.state == Draft.WAITING }) return
        val d = desk(a); d.thread.execute {
            for (x in db.drafts(a).filter { it.state == Draft.WAITING }.reversed()) {
                val e = runCatching { d.line.send(x) }.exceptionOrNull()
                if (e == null) {
                    db.dropDraft(x.id)
                    db.mail(x.replied)?.let { m -> db.folder(m.folder)?.let { f -> db.answered(m.id); db.todo(a, f.path, m.uid, "answered") } }
                    main.post { sent(x, null) }; changed()
                    // Most services put it in Sent by themselves. Give them a moment before looking.
                    d.thread.schedule({ runCatching { d.line.flush(); d.line.copy(x) }; tidy(x); db.folder(a, Role.SENT)?.let { runCatching { d.line.sync(it) } }; changed() }, if (later) 4 else 0, TimeUnit.SECONDS)
                } else {
                    val why = no(e); if (refused(e)) db.trouble(a, "password")
                    if (why != null) { db.save(x.copy(state = Draft.FAILED, why = why)); main.post { sent(x, why) } } else { d.away = true; changed(); break }
                }
            }
            changed()
        }
    }
    var later = true
    var sent: (Draft, String?) -> Unit = { _, _ -> }
    /** Why a message was turned down for good, or null when it's worth trying again. */
    private fun no(e: Throwable): String? = when {
        refused(e) -> "Your password was turned down"
        e is SendFailedException || e is javax.mail.internet.AddressException || e is com.sun.mail.smtp.SMTPSendFailedException -> generateSequence<Throwable>(e) { (it as? javax.mail.MessagingException)?.nextException ?: it.cause }.mapNotNull { it.message }.map { it.trim().lines().first() }.lastOrNull { Regex("^5\\d\\d").containsMatchIn(it) }?.replace(Regex("^5\\d\\d[ -]*(5\\.\\d+\\.\\d+)?\\s*"), "")?.take(160) ?: if (e is javax.mail.internet.AddressException) "One of the addresses isn't right" else null
        e is Web.Refused && e.code in 400..499 && e.code != 408 && e.code != 429 -> "Outlook turned it down (${e.code})"
        e is java.io.FileNotFoundException -> "One of the files has gone"
        else -> null
    }

    // ---- accounts
    fun signIn(a: Account, secret: String, done: (Long?, Throwable?) -> Unit) = kotlin.concurrent.thread(name = "mail-signin") {
        val e = runCatching { Line.test(a, if (a.oauth) Microsoft.toRead(secret, -1) {} else secret) }.exceptionOrNull(); Microsoft.forget(-1)
        val id = if (e == null) runCatching { db.save(a, secret) }.getOrNull() else null
        main.post { if (id != null) { desks.remove(id)?.thread?.shutdownNow(); Microsoft.forget(id); check(id); folders(id) }; changed(); done(id, e) }
    }.let { }
    fun remove(a: Long) { db.drafts(a).forEach(::tidy); left(db.folder(a, Role.INBOX)?.let { f -> db.mails(listOf(f.id)).map { it.id } }.orEmpty()); desks.remove(a)?.let { d -> d.thread.execute { d.line.shut() }; d.thread.shutdown() }; Microsoft.forget(a); db.remove(a); changed() }
}
