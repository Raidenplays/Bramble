package ca.itsraiden.bramble.mail

import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Date
import java.util.Properties
import javax.activation.DataHandler
import javax.activation.DataSource
import javax.mail.*
import javax.mail.internet.*
import javax.mail.search.*

/** One account's talk with its server. Everything here waits on the network and belongs on that account's own thread. */
class Line(private val id: Long, private val db: Store) {
    private var store: IMAPStore? = null

    companion object {
        /** How much of a folder comes down at first, and again each time older mail is asked for. */
        const val PAGE = 50; const val KEEP = 1000
        /** Tests talk to a server on this computer. */
        var tune: Properties.() -> Unit = {}
        private val INFO = FetchProfile().apply { add(FetchProfile.Item.ENVELOPE); add(FetchProfile.Item.FLAGS); add(UIDFolder.FetchProfileItem.UID); add(FetchProfile.Item.CONTENT_INFO); add("References"); add("In-Reply-To") }
        private val MARKS = FetchProfile().apply { add(FetchProfile.Item.FLAGS); add(UIDFolder.FetchProfileItem.UID) }

        private fun props(s: Server, p: String, oauth: Boolean, wait: Int) = Properties().apply {
            for ((k, v) in mapOf("host" to s.host, "port" to s.port, "connectiontimeout" to 20_000, "timeout" to wait, "writetimeout" to 30_000, "ssl.enable" to (s.lock == Lock.SSL), "starttls.enable" to (s.lock == Lock.STARTTLS), "starttls.required" to (s.lock == Lock.STARTTLS),
                // Make sure it's really that server on the other end.
                "ssl.checkserveridentity" to (s.lock != Lock.PLAIN))) setProperty("mail.$p.$k", "$v")
            if (oauth) setProperty("mail.$p.auth.mechanisms", "XOAUTH2")
            setProperty("mail.imap.partialfetch", "true"); setProperty("mail.imap.fetchsize", "131072"); setProperty("mail.imap.peek", "true"); setProperty("mail.mime.address.strict", "false"); setProperty("mail.mime.decodetext.strict", "false"); setProperty("mail.imap.connectionpoolsize", "1")
            tune()
        }
        fun connect(a: Account, secret: String, wait: Int = 40_000): IMAPStore = (Session.getInstance(props(a.imap, "imap", a.oauth, wait)).getStore("imap") as IMAPStore).apply { connect(a.imap.host, a.imap.port, a.user, secret) }
        /** Signs in to both ends, so a mistake shows up now and not with the first message. */
        fun test(a: Account, secret: String) {
            connect(a, secret).close()
            if (!a.oauth) Session.getInstance(props(a.smtp, "smtp", false, 40_000).apply { setProperty("mail.smtp.auth", "true") }).getTransport("smtp").run { connect(a.smtp.host, a.smtp.port, a.user, secret); close() }
        }
        fun role(path: String, name: String, marks: List<String>): Role {
            if (path.equals("INBOX", true)) return Role.INBOX
            val m = marks.map { it.lowercase() }
            for ((k, r) in listOf("\\sent" to Role.SENT, "\\drafts" to Role.DRAFTS, "\\trash" to Role.TRASH, "\\junk" to Role.JUNK, "\\archive" to Role.ARCHIVE, "\\all" to Role.ARCHIVE)) if (k in m) return r
            return when (name.lowercase()) {
                "sent", "sent items", "sent messages", "sent mail" -> Role.SENT; "draft", "drafts" -> Role.DRAFTS; "trash", "deleted", "deleted items", "deleted messages", "bin" -> Role.TRASH
                "bulk", "bulk mail", "bulk email", "spam", "junk", "junk email", "junk e-mail" -> Role.JUNK; "archive", "archives" -> Role.ARCHIVE; else -> Role.OTHER
            }
        }
    }

    private fun me() = db.account(id) ?: throw IllegalStateException("Account removed")
    private fun pass(a: Account): String { val s = db.secret(id) ?: throw AuthenticationFailedException("No password"); return if (a.oauth) Microsoft.toRead(s, id) { db.secret(id, it) } else s }
    private fun store(): IMAPStore { store?.let { if (it.isConnected) return it }; shut(); return me().let { connect(it, pass(it)) }.also { store = it } }
    fun shut() { runCatching { store?.close() }; store = null }
    /** A connection of its own, for waiting on new mail. */
    fun another() = me().let { connect(it, pass(it), 0) }
    private fun <T> inside(path: String, write: Boolean = true, f: (IMAPFolder) -> T): T {
        val x = store().getFolder(path) as IMAPFolder
        try { x.open(if (write) javax.mail.Folder.READ_WRITE else javax.mail.Folder.READ_ONLY) } catch (e: ReadOnlyFolderException) { x.open(javax.mail.Folder.READ_ONLY) }
        try { return f(x) } finally { runCatching { if (x.isOpen) x.close(false) } }
    }

    fun folders() {
        val l = store().defaultFolder.list("*").filterIsInstance<IMAPFolder>().filter { runCatching { it.type and javax.mail.Folder.HOLDS_MESSAGES != 0 && it.attributes.none { a -> a.equals("\\Noselect", true) || a.equals("\\NonExistent", true) } }.getOrDefault(false) }
        if (l.isEmpty()) return
        val used = HashSet<Role>()
        // What the server says a folder is for beats a guess from its name, and there's only one of each.
        val named = l.sortedByDescending { it.attributes.any { a -> a.lowercase() in setOf("\\sent", "\\drafts", "\\trash", "\\junk", "\\archive", "\\all") } }.map { f ->
            var r = role(f.fullName, f.name, f.attributes.toList()); if (r != Role.OTHER && !used.add(r)) r = Role.OTHER
            Triple(f.fullName, if (r == Role.INBOX) "Inbox" else f.fullName.removePrefix("INBOX" + f.separator).removePrefix("[Gmail]" + f.separator).replace(f.separator.toString(), " / "), r)
        }
        db.folders(id, named)
    }

    /** Brings a folder up to date, and answers with what's new in it. */
    fun sync(folder: ca.itsraiden.bramble.mail.Folder): List<Mail> = inside(folder.path) { f ->
        if (f.uidValidity != db.validity(folder.id)) db.restart(folder.id, f.uidValidity)
        val known = db.known(folder.id); val mine = known.filter { !it.extra }; val oldest = mine.minOfOrNull { it.uid }
        val n = f.messageCount
        val there: Array<Message> = if (n == 0) emptyArray() else if (oldest == null) f.getMessages(maxOf(1, n - PAGE + 1), n) else f.getMessagesByUID(oldest, UIDFolder.LASTUID)
        f.fetch(there, MARKS)
        val now = HashMap<Long, Message>(); for (m in there) { if (m == null || m.isExpunged) continue; val u = f.getUID(m); if (u >= (oldest ?: 0)) now[u] = m }
        val waiting = db.todos(id).filter { it.path == folder.path }.groupBy({ it.uid }, { it.what })
        db.together {
            for (k in mine) {
                val m = now[k.uid]; val w = waiting[k.uid].orEmpty()
                if (m == null || m.isSet(Flags.Flag.DELETED)) { db.drop(k.id); continue }
                // Something done here that the server hasn't heard yet wins over what the server says.
                val r = if ("read" in w || "unread" in w) k.read else m.isSet(Flags.Flag.SEEN); val s = if ("star" in w || "unstar" in w) k.star else m.isSet(Flags.Flag.FLAGGED); val a = k.answered || m.isSet(Flags.Flag.ANSWERED)
                if (r != k.read || s != k.star || a != k.answered) db.flags(k.id, r, s, a)
            }
            known.filter { it.extra && it.uid in now }.forEach { db.keep(it.id) }
        }
        val had = known.mapTo(HashSet()) { it.uid }
        val new = now.filter { (u, m) -> u !in had && !m.isSet(Flags.Flag.DELETED) && waiting[u].orEmpty().none { it == "delete" || it == "move" } }.values.toList()
        val got = take(f, folder, new, false)
        if (db.done(folder.id) == 0) db.done(folder.id, if (n <= PAGE) 2 else 1)
        if (db.trim(folder.id, KEEP)) db.done(folder.id, 1)
        got
    }
    private fun take(f: IMAPFolder, folder: ca.itsraiden.bramble.mail.Folder, l: List<Message>, extra: Boolean): List<Mail> {
        val out = ArrayList<Mail>()
        // Newest first and a few at a time, so the list starts to fill straight away.
        for (some in l.sortedByDescending { f.getUID(it) }.chunked(25)) {
            f.fetch(some.toTypedArray(), INFO)
            db.together { for (m in some) runCatching { card(f, folder, m) }.getOrNull()?.let { c -> val i = db.add(c, extra); if (i > 0) out += c.copy(id = i) } }
            Post.changed()
        }
        return out
    }
    private fun card(f: IMAPFolder, folder: ca.itsraiden.bramble.mail.Folder, m: Message): Mail? {
        if (m.isExpunged) return null
        fun people(a: Array<out javax.mail.Address>?) = a.orEmpty().mapNotNull { (it as? InternetAddress)?.let(::person) }.joinToString(", ")
        fun head(h: String) = runCatching { m.getHeader(h)?.firstOrNull() }.getOrNull()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val from = runCatching { (m.from?.firstOrNull() as? InternetAddress)?.let(::person) }.getOrNull() ?: ca.itsraiden.bramble.mail.Address("", "unknown")
        return Mail(0, folder.id, id, f.getUID(m), runCatching { (m as MimeMessage).messageID }.getOrNull().orEmpty(), head("References").ifEmpty { head("In-Reply-To") }.takeLast(4000), from,
            runCatching { people(m.getRecipients(Message.RecipientType.TO)) }.getOrDefault(""), runCatching { people(m.getRecipients(Message.RecipientType.CC)) }.getOrDefault(""),
            m.subject?.replace(Regex("\\s+"), " ")?.trim().orEmpty(), (m.receivedDate ?: m.sentDate ?: Date()).time.coerceAtMost(System.currentTimeMillis()), "", m.isSet(Flags.Flag.SEEN), m.isSet(Flags.Flag.FLAGGED), m.isSet(Flags.Flag.ANSWERED),
            runCatching { m.isMimeType("multipart/mixed") }.getOrDefault(false))
    }
    private fun person(a: InternetAddress) = ca.itsraiden.bramble.mail.Address(a.personal?.replace(Regex("\\s+"), " ")?.trim().orEmpty().let { if (it.equals(a.address, true)) "" else it }, a.address.orEmpty())

    /** Another page from further back. False when that was all of it. */
    fun older(folder: ca.itsraiden.bramble.mail.Folder): Boolean = inside(folder.path) { f ->
        val oldest = db.known(folder.id).filter { !it.extra }.minOfOrNull { it.uid } ?: return@inside false
        val first = f.getMessagesByUID(oldest, UIDFolder.LASTUID).filterNotNull().minByOrNull { it.messageNumber } ?: return@inside false
        val to = first.messageNumber - 1; if (to < 1) { db.done(folder.id, 2); return@inside false }
        val l = f.getMessages(maxOf(1, to - PAGE + 1), to); f.fetch(l, MARKS); val known = db.known(folder.id).associateBy { it.uid }
        l.forEach { m -> known[f.getUID(m)]?.let { db.keep(it.id) } }
        take(f, folder, l.filter { f.getUID(it) !in known }, false)
        if (to - PAGE < 1) db.done(folder.id, 2); to - PAGE >= 1
    }
    /** Looks through all of a folder on the server. What it finds is kept apart from the list. */
    fun search(folder: ca.itsraiden.bramble.mail.Folder, words: String) = inside(folder.path, false) { f ->
        val terms = words.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(6).map { w -> OrTerm(arrayOf(FromStringTerm(w), SubjectTerm(w), BodyTerm(w), RecipientStringTerm(Message.RecipientType.TO, w))) as SearchTerm }
        val l = f.search(if (terms.size == 1) terms[0] else AndTerm(terms.toTypedArray())).takeLast(60); f.fetch(l.toTypedArray(), MARKS); val had = db.known(folder.id).mapTo(HashSet()) { it.uid }
        take(f, folder, l.filter { f.getUID(it) !in had }, true); fill(f, db.known(folder.id).filter { it.extra && it.uid !in had }.mapNotNull { db.mail(it.id) })
    }

    /** Fetches the words of the newest messages that don't have them yet. Files stay on the server until they're opened. */
    fun fill(folder: ca.itsraiden.bramble.mail.Folder, most: Int = PAGE) { val l = db.bare(folder.id, most); if (l.isNotEmpty()) inside(folder.path, false) { fill(it, l) } }
    private fun fill(f: IMAPFolder, l: List<Mail>) { for ((i, m) in l.withIndex()) { runCatching { open(f, m) }.onFailure { if (!f.isOpen) throw it }; if (i % 8 == 7) Post.changed() } }
    private fun open(f: IMAPFolder, m: Mail): Boolean {
        val x = f.getMessageByUID(m.uid) as? MimeMessage ?: return false; val i = Words.look(x)
        db.body(m.id, i.text, i.html, Words.preview(i.text, i.html), i.parts); return true
    }
    fun body(m: Mail) { val p = db.folder(m.folder)?.path ?: return; if (!inside(p, false) { open(it, m) }) throw MessageRemovedException() }
    fun replyTo(m: Mail): String { val p = db.folder(m.folder)?.path ?: return ""; return inside(p, false) { f -> (f.getMessageByUID(m.uid) as? MimeMessage)?.replyTo?.mapNotNull { (it as? InternetAddress)?.let(::person) }?.joinToString(", ").orEmpty() } }
    /** Brings one file down. It's written next to [to] first, so half a file is never mistaken for a whole one. */
    fun part(m: Mail, p: Part, to: File) {
        val path = db.folder(m.folder)?.path ?: return
        inside(path, false) { f ->
            val x = f.getMessageByUID(m.uid) as? MimeMessage ?: throw MessageRemovedException(); val part = Words.find(x, p.path); val half = File(to.path + ".part"); to.parentFile?.mkdirs()
            half.outputStream().use { o -> if (p.type == "message/rfc822") (part.content as Message).writeTo(o) else part.inputStream.use { it.copyTo(o) } }
            if (!half.renameTo(to)) throw java.io.IOException("Could not keep the file")
        }
    }

    /** Tells the server what was done here. */
    fun flush(): Boolean {
        val all = db.todos(id); if (all.isEmpty()) return false
        for ((path, l) in all.groupBy { it.path }) {
            if (db.folders(id).none { it.path == path }) { l.forEach { db.did(it.id) }; continue }
            inside(path) { f -> for (t in l) { val m = f.getMessageByUID(t.uid); if (m != null && !m.isExpunged) act(f, m, t); db.did(t.id) } }
        }
        return true
    }
    private fun act(f: IMAPFolder, m: Message, t: Store.Todo) { when (t.what) {
        "read" -> m.setFlag(Flags.Flag.SEEN, true); "unread" -> m.setFlag(Flags.Flag.SEEN, false); "star" -> m.setFlag(Flags.Flag.FLAGGED, true); "unstar" -> m.setFlag(Flags.Flag.FLAGGED, false); "answered" -> m.setFlag(Flags.Flag.ANSWERED, true)
        "delete" -> erase(f, m)
        "move" -> { val to = store().getFolder(t.dest); try { f.moveMessages(arrayOf(m), to) } catch (e: FolderClosedException) { throw e } catch (e: MessagingException) { if (!f.isOpen) throw e; f.copyMessages(arrayOf(m), to); erase(f, m) } }
    } }
    /** Only this message. If the server can't remove just one, it stays marked as deleted and the server clears it up. */
    private fun erase(f: IMAPFolder, m: Message) { m.setFlag(Flags.Flag.DELETED, true); try { f.expunge(arrayOf(m)) } catch (e: FolderClosedException) { throw e } catch (e: MessagingException) { if (!f.isOpen) throw e } }

    // ---- sending
    private class Doc(private val f: File, private val type: String, private val title: String) : DataSource { override fun getInputStream(): InputStream = f.inputStream(); override fun getOutputStream(): OutputStream = throw UnsupportedOperationException(); override fun getContentType() = type; override fun getName() = title }
    private class Letter(s: Session, private val mid: String) : MimeMessage(s) { override fun updateMessageID() { setHeader("Message-ID", mid) } }
    fun write(a: Account, d: Draft, s: Session = Session.getInstance(Properties())): MimeMessage = Letter(s, d.messageId).apply {
        fun who(l: String) = ca.itsraiden.bramble.mail.Address.list(l).map { InternetAddress(it.mail, it.name.ifEmpty { null }, "UTF-8") }.toTypedArray()
        setFrom(InternetAddress(a.email, a.name.ifEmpty { null }, "UTF-8")); setRecipients(Message.RecipientType.TO, who(d.to)); if (d.cc.isNotBlank()) setRecipients(Message.RecipientType.CC, who(d.cc)); if (d.bcc.isNotBlank()) setRecipients(Message.RecipientType.BCC, who(d.bcc))
        setSubject(d.subject, "UTF-8"); sentDate = Date(d.time); if (d.inReplyTo.isNotEmpty()) { setHeader("In-Reply-To", d.inReplyTo); setHeader("References", MimeUtility.fold(12, d.refs)) }
        if (d.files.isEmpty()) setText(d.body, "UTF-8") else setContent(MimeMultipart().apply {
            addBodyPart(MimeBodyPart().apply { setText(d.body, "UTF-8") })
            for (x in d.files) addBodyPart(MimeBodyPart().apply { dataHandler = DataHandler(Doc(File(x.file), x.type, x.name)); fileName = MimeUtility.encodeText(x.name, "UTF-8", null); disposition = javax.mail.Part.ATTACHMENT })
        })
        saveChanges()
    }
    fun send(d: Draft) {
        val a = me(); val secret = db.secret(id) ?: throw AuthenticationFailedException("No password")
        if (a.oauth) { val o = ByteArrayOutputStream(); write(a, d).writeTo(o); Microsoft.send(secret, id, o.toByteArray()) { db.secret(id, it) }; return }
        val s = Session.getInstance(props(a.smtp, "smtp", false, 60_000).apply { setProperty("mail.smtp.auth", "true"); setProperty("mail.smtp.sendpartial", "false") }); val m = write(a, d, s)
        s.getTransport("smtp").run { connect(a.smtp.host, a.smtp.port, a.user, secret); try { sendMessage(m, m.allRecipients) } finally { runCatching { close() } } }
    }
    /** Puts a copy in Sent, unless the service did that itself. */
    fun copy(d: Draft) {
        val a = me(); if (Providers.of(a.kind).keepsSent) return; val sent = db.folder(id, Role.SENT) ?: return
        val there = inside(sent.path, false) { f -> f.messageCount > 0 && f.search(MessageIDTerm(d.messageId), f.getMessages(maxOf(1, f.messageCount - 20), f.messageCount)).isNotEmpty() }
        if (!there) (store().getFolder(sent.path) as IMAPFolder).appendMessages(arrayOf(write(a, d).apply { setFlag(Flags.Flag.SEEN, true) }))
    }
}
