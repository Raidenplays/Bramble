package ca.itsraiden.bramble.mail

import com.icegreen.greenmail.store.FolderListener
import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetup
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.Properties
import javax.crypto.spec.SecretKeySpec
import javax.mail.Flags
import javax.mail.Message
import javax.mail.Session
import javax.mail.internet.*

/** Against a real mail server, running inside the test. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class ServerTest {
    private val green = GreenMail(arrayOf(ServerSetup(0, "127.0.0.1", "smtp"), ServerSetup(0, "127.0.0.1", "imap")))
    private lateinit var db: Store; private var me = 0L
    private val inbox get() = db.folder(me, Role.INBOX)!!

    @Before fun up() {
        green.start(); green.setUser("raiden@test.ca", "raiden@test.ca", "secret"); Safe.key = { SecretKeySpec(ByteArray(32) { it.toByte() }, "AES") }
        green.managers.imapHostManager.let { h -> val u = green.managers.userManager.getUser("raiden@test.ca"); for (f in listOf("Sent", "Bulk", "Trash", "Archive", "Draft", "Receipts")) h.createMailbox(u, f) }
        db = Store(RuntimeEnvironment.getApplication(), null); Post.init(RuntimeEnvironment.getApplication(), db); Post.later = false; Post.arrived = {}; Post.left = {}; Post.sent = { _, _ -> }
        me = db.save(account(), "secret")
    }
    @After fun down() { Post.remove(me); green.stop(); Thread.sleep(50) }
    private fun account(pass: String = "") = Account(0, "raiden@test.ca", "Raiden", "aol", "raiden@test.ca", Server("127.0.0.1", green.imap.port, Lock.PLAIN), Server("127.0.0.1", green.smtp.port, Lock.PLAIN), signature = "Sent from my Titan Pocket")
    private fun until(what: String, f: () -> Boolean) { val end = System.currentTimeMillis() + 15_000; while (!f()) { if (System.currentTimeMillis() > end) fail("Never: $what"); ShadowLooper.idleMainLooper(); Thread.sleep(15) } }
    private fun wait(f: ((Throwable?) -> Unit) -> Unit): Throwable? { var e: Throwable? = null; var done = false; f { e = it; done = true }; until("finished") { done }; return e }
    private fun user() = green.managers.userManager.getUser("raiden@test.ca")
    private fun box(n: String) = green.managers.imapHostManager.getFolder(user(), n)
    private fun letter(subject: String, text: String = "Hello there", from: String = "\"Aleas\" <aleas@test.ca>", f: MimeMessage.() -> Unit = {}) = MimeMessage(Session.getInstance(Properties())).apply { setFrom(InternetAddress(from)); setRecipients(Message.RecipientType.TO, "raiden@test.ca, Siepert <siepert@test.ca>"); setSubject(subject, "UTF-8"); setText(text, "UTF-8"); f(); saveChanges() }
    private fun put(m: MimeMessage, to: String = "INBOX") = box(to).appendMessage(m, Flags(), java.util.Date())
    private fun subjects(f: Folder = inbox) = db.mails(listOf(f.id)).map { it.subject }

    @Test fun signsIn() {
        var id: Long? = null; var e: Throwable? = null; var done = false
        Post.signIn(account(), "wrong") { i, x -> id = i; e = x; done = true }; until("told no") { done }; assertNull(id); assertTrue("$e", Post.refused(e))
        done = false; Post.signIn(account(), "secret") { i, x -> id = i; e = x; done = true }; until("told yes") { done }; assertNull("$e", e); assertEquals("The same account, not a second one", me, id)
        until("folders") { db.folders(me).size == 7 }; assertEquals(listOf(Role.INBOX, Role.DRAFTS, Role.SENT, Role.ARCHIVE, Role.JUNK, Role.TRASH, Role.OTHER), db.folders(me).map { it.role })
        assertEquals("secret", db.secret(me)); assertFalse(db.readableDatabase.rawQuery("SELECT secret FROM account", null).use { it.moveToFirst(); it.getString(0) }.contains("secret"))
    }

    @Test fun readsMail() {
        repeat(70) { put(letter("Message ${it + 1}", "Body ${it + 1}\nsecond line")) }
        assertNull(wait { Post.check(me, done = it) }); assertEquals(50, db.count(inbox.id)); assertEquals("Message 70", db.mails(listOf(inbox.id)).maxByOrNull { it.uid }!!.subject)
        val m = db.mails(listOf(inbox.id)).first { it.subject == "Message 70" }; assertEquals(Address("Aleas", "aleas@test.ca"), m.from); assertEquals("Body 70 second line", m.preview); assertTrue(db.body(m.id).whole); assertEquals("raiden@test.ca, Siepert <siepert@test.ca>", m.to)
        assertEquals("Looking doesn't mark it read on the server", 70, box("INBOX").unseenCount)
        assertNull(wait { Post.older(inbox, it) }); assertEquals(70, db.count(inbox.id)); assertEquals(2, db.done(inbox.id))
        // New ones, and a notification for each but not for what was there already
        val told = ArrayList<Mail>(); Post.arrived = { told += it }
        put(letter("Fresh")); wait { Post.check(me, done = it) }; until("told") { told.isNotEmpty() }; assertEquals(listOf("Fresh"), told.map { it.subject }); assertEquals("Hello there", told[0].preview)
        wait { Post.check(me, done = it) }; ShadowLooper.idleMainLooper(); assertEquals("Only once", 1, told.size)
        // Read and deleted somewhere else
        val on = box("INBOX").messages; on[0].flags.add(Flags.Flag.SEEN); box("INBOX").setFlags(Flags(Flags.Flag.SEEN), true, on[0].uid, null, true)
        box("INBOX").setFlags(Flags(Flags.Flag.DELETED), true, on[1].uid, null, true); box("INBOX").expunge(); wait { Post.check(me, done = it) }
        assertTrue(db.mails(listOf(inbox.id)).first { it.subject == "Message 1" }.read); assertFalse("Message 2" in subjects())
    }

    @Test fun actsOnIt() {
        repeat(5) { put(letter("M$it")) }; wait { Post.check(me, done = it) }; fun m(s: String) = db.mails(listOf(inbox.id)).first { it.subject == s }
        Post.read(listOf(m("M0"))); Post.star(m("M1"), true); Post.delete(listOf(m("M2"))); Post.move(listOf(m("M3")), db.folder(me, Role.ARCHIVE)!!)
        assertEquals("Gone here at once", setOf("M0", "M1", "M4"), subjects().toSet()); until("the server heard") { db.todos(me).isEmpty() }
        until("read there") { box("INBOX").messages.first { it.mimeMessage.subject == "M0" }.isSet(Flags.Flag.SEEN) }; assertTrue(box("INBOX").messages.first { it.mimeMessage.subject == "M1" }.isSet(Flags.Flag.FLAGGED))
        assertEquals(setOf("M0", "M1", "M4"), box("INBOX").messages.map { it.mimeMessage.subject }.toSet()); assertEquals(listOf("M2"), box("Trash").messages.map { it.mimeMessage.subject }); assertEquals(listOf("M3"), box("Archive").messages.map { it.mimeMessage.subject })
        val t = db.folder(me, Role.TRASH)!!; wait { Post.open(t, it) }; assertEquals(listOf("M2"), subjects(t)); Post.delete(db.mails(listOf(t.id))); until("gone for good") { box("Trash").messageCount == 0 }
    }

    @Test fun worksOffline() {
        put(letter("Kept")); put(letter("Binned")); wait { Post.check(me, done = it) }; val port = green.imap.port
        db.writableDatabase.execSQL("UPDATE account SET ip=1, sp=1"); Post.desk(me).let { d -> d.thread.submit { d.line.shut() }.get() }
        Post.read(db.mails(listOf(inbox.id)).filter { it.subject == "Kept" }); Post.delete(db.mails(listOf(inbox.id)).filter { it.subject == "Binned" })
        Post.send(Draft(account = me, to = "aleas@test.ca", subject = "Later", body = "x")); assertNotNull(wait { Post.check(me, done = it) })
        assertEquals(listOf("Kept"), subjects()); assertTrue(Post.away(listOf(me))); assertEquals(2, db.todos(me).size); assertEquals(Draft.WAITING, db.drafts(me).single().state); assertEquals("", db.account(me)!!.trouble)
        db.writableDatabase.execSQL("UPDATE account SET ip=$port, sp=${green.smtp.port}"); assertNull(wait { Post.check(me, done = it) })
        until("caught up") { db.todos(me).isEmpty() && db.drafts(me).isEmpty() }; assertEquals(listOf("Binned"), box("Trash").messages.map { it.mimeMessage.subject }); assertTrue(box("INBOX").messages.single().isSet(Flags.Flag.SEEN)); assertFalse(Post.away(listOf(me)))
        assertEquals("Later", green.receivedMessages.last { it.subject == "Later" }.subject)
    }

    @Test fun sends() {
        green.setUser("aleas@test.ca", "aleas@test.ca", "x"); green.setUser("hidden@test.ca", "hidden@test.ca", "x"); wait { Post.check(me, done = it) }
        val f = Post.attach("Héllo: pic.txt", "text/plain") { "file inside".byteInputStream() }!!; var went: String? = "?"; Post.sent = { _, w -> went = w }
        Post.send(Draft(account = me, to = "Aleas <aleas@test.ca>", bcc = "hidden@test.ca", subject = "Straße ☕", body = "Grüße\n" + "long ".repeat(400), files = listOf(f))); until("sent") { went != "?" }; assertNull(went)
        until("there") { green.managers.imapHostManager.getInbox(green.managers.userManager.getUser("aleas@test.ca")).messageCount == 1 }
        val got = green.managers.imapHostManager.getInbox(green.managers.userManager.getUser("aleas@test.ca")).messages[0].mimeMessage; val i = Words.look(got)
        assertEquals("Straße ☕", got.subject); assertTrue(i.text.startsWith("Grüße\n")); assertEquals("Héllo pic.txt", i.parts.single().name); assertEquals("Raiden <raiden@test.ca>", got.from[0].toString()); assertNull("Bcc stays secret", got.getHeader("Bcc")); assertTrue(got.messageID.endsWith("@test.ca>"))
        assertEquals(1, green.managers.imapHostManager.getInbox(green.managers.userManager.getUser("hidden@test.ca")).messageCount)
        until("a copy in Sent") { box("Sent").messageCount == 1 }; until("and here") { db.mails(listOf(db.folder(me, Role.SENT)!!.id)).size == 1 }; until("tidied") { !java.io.File(f.file).exists() }; assertTrue(db.drafts(me).isEmpty())
    }

    @Test fun answers() {
        put(letter("Plans", "Saturday?") { setHeader("Reply-To", "list@test.ca"); setRecipients(Message.RecipientType.CC, "PostalKitty <pk@test.ca>, raiden@test.ca") }); wait { Post.check(me, done = it) }; val m = db.mails(listOf(inbox.id)).single(); val a = db.account(me)!!
        val r = Words.answer(m, "list@test.ca", db.body(m.id), a, true); assertEquals("list@test.ca", r.to); assertEquals("Siepert <siepert@test.ca>, PostalKitty <pk@test.ca>", r.cc); assertEquals("Re: Plans", r.subject); assertEquals(m.messageId, r.inReplyTo)
        assertTrue(r.body, r.body.startsWith("\n\nSent from my Titan Pocket\n\nOn ")); assertTrue(r.body.endsWith("Aleas wrote:\n> Saturday?")); assertEquals("Re: Plans", Words.re(r.subject))
        Post.send(r.copy(to = "raiden@test.ca", cc = "")); until("back again") { box("INBOX").messageCount == 2 }; val x = box("INBOX").messages.last().mimeMessage; assertEquals(m.messageId, x.getHeader("In-Reply-To")[0]); assertEquals(m.messageId, x.getHeader("References")[0])
        until("marked") { db.mail(m.id)!!.answered && box("INBOX").messages.first().isSet(Flags.Flag.ANSWERED) }
        assertTrue(Words.onward(m, db.body(m.id), a).body.contains("Forwarded message ----------\nFrom: Aleas <aleas@test.ca>"))
    }

    @Test fun opensFiles() {
        val png = ByteArray(5000) { it.toByte() }
        put(letter("Parts") { setContent(MimeMultipart("mixed").apply {
            addBodyPart(MimeBodyPart().apply { setContent(MimeMultipart("alternative").apply {
                addBodyPart(MimeBodyPart().apply { setText("Plain words") }); addBodyPart(MimeBodyPart().apply { setContent(MimeMultipart("related").apply { addBodyPart(MimeBodyPart().apply { setContent("<style>p{}</style><p>Fancy &amp; <img src=\"cid:pic1\"></p>", "text/html; charset=utf-8") }); addBodyPart(MimeBodyPart().apply { dataHandler = javax.activation.DataHandler(javax.mail.util.ByteArrayDataSource(png, "image/png")); contentID = "<pic1>"; disposition = "inline" }) }) })
            }) })
            addBodyPart(MimeBodyPart().apply { dataHandler = javax.activation.DataHandler(javax.mail.util.ByteArrayDataSource(png, "application/pdf")); fileName = "../../evil/bill.pdf"; disposition = "attachment" })
        }) })
        wait { Post.check(me, done = it) }; val m = db.mails(listOf(inbox.id)).single(); val b = db.body(m.id); assertEquals("Plain words", b.text); assertTrue(b.html.contains("cid:pic1")); assertTrue(m.files)
        val (pic, pdf) = db.parts(m.id); assertEquals("pic1", pic.cid); assertEquals("", pdf.cid); assertFalse("No wandering off", pdf.name.contains('/')); assertTrue(pdf.size in 4900..5200)
        var f: java.io.File? = null; Post.file(m, pdf) { x, _ -> f = x }; until("file") { f != null }; assertArrayEquals(png, f!!.readBytes()); assertTrue(f!!.canonicalPath.startsWith(RuntimeEnvironment.getApplication().cacheDir.canonicalPath))
    }

    @Test fun findsIt() {
        put(letter("Very old", "the needle is here")); repeat(60) { put(letter("Hay $it")) }; wait { Post.check(me, done = it) }; assertTrue(db.search(listOf(inbox.id), "needle").isEmpty())
        assertNull(wait { Post.search(inbox, "needle", it) }); assertEquals(listOf("Very old"), db.search(listOf(inbox.id), "NEEDLE here").map { it.subject }); assertFalse("It stays out of the list", "Very old" in subjects())
        assertTrue(db.search(listOf(inbox.id), "100%_").isEmpty()); wait { Post.older(inbox, it) }; assertTrue("Now it's in", "Very old" in subjects()); assertEquals(61, db.count(inbox.id))
    }

    @Test fun arrivesByItself() {
        put(letter("Old")); wait { Post.check(me, done = it) }; val told = ArrayList<Mail>(); Post.arrived = { told += it }
        val w = Wait(RuntimeEnvironment.getApplication(), me); w.start(); Thread.sleep(1500); put(letter("Just now")); until("it came by itself") { told.isNotEmpty() }; assertEquals("Just now", told.single().subject); w.end()
    }
    @Test fun asksForThePassword() {
        wait { Post.check(me, done = it) }; db.secret(me, "changed"); Post.desk(me).let { d -> d.thread.submit { d.line.shut() }.get() }; assertTrue(Post.refused(wait { Post.check(me, done = it) })); assertEquals("password", db.account(me)!!.trouble)
        Post.send(Draft(account = me, to = "a@b.ca", body = "x")); until("turned down") { db.drafts(me).single().state == Draft.FAILED }; var done = false; Post.signIn(account(), "secret") { _, _ -> done = true }; until("back in") { done }; assertEquals("", db.account(me)!!.trouble); assertEquals(1, db.accounts().size)
    }
}
