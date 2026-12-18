package ca.itsraiden.bramble.mail

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.Duration
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w360dp-h340dp-xhdpi")
class UiTest {
    private lateinit var db: Store; private lateinit var a: MailActivity; private var me = 0L; private val app get() = RuntimeEnvironment.getApplication()
    private val now = System.currentTimeMillis(); private fun ago(m: Int) = now - m * 60_000L
    @Before fun up() {
        Safe.key = { SecretKeySpec(ByteArray(32) { it.toByte() }, "AES") }; db = Store(app, null); Post.init(app, db); Post.arrived = {}; Post.left = {}; Post.sent = { _, _ -> }; Sky.arrived = {}
    }
    private fun fill() {
        val none = Server("127.0.0.1", 1, Lock.PLAIN); me = db.save(Account(0, "raiden@aol.com", "Raiden", "aol", "raiden@aol.com", none, none, "Sent from my Titan Pocket"), "x")
        db.folders(me, listOf(Triple("Inbox", "Inbox", Role.INBOX), Triple("Sent", "Sent", Role.SENT), Triple("Trash", "Trash", Role.TRASH), Triple("Bulk", "Bulk", Role.JUNK), Triple("Archive", "Archive", Role.ARCHIVE))); val f = db.folder(me, Role.INBOX)!!.id
        fun m(u: Long, who: String, s: String, p: String, t: Int, read: Boolean = false, star: Boolean = false, files: Boolean = false, ans: Boolean = false): Long { val i = db.add(Mail(0, f, me, u, "<$u@x>", "", Address(who, who.lowercase().replace(" ", "") + "@test.ca"), "Raiden <raiden@aol.com>, Siepert <siepert@test.ca>", "", s, ago(t), p, read, star, ans, files)); db.body(i, "$p\n\nLet me know what you think, https://example.ca/plan has the rest.\n\nThanks,\n$who", "", p, if (files) listOf(Part(0, 0, "Schedule December.pdf", "application/pdf", 240_000, "1", "")) else emptyList()); return i }
        m(9, "Boston Pizza", "New schedule", "Hi everyone, the schedule for next week is attached.", 4, files = true); m(8, "PostalKitty", "gorilla mob", "new texture is done, take a look", 31, star = true); m(7, "NSCC", "Project due reminder", "Your project is due soon.", 65, true, ans = true); m(6, "Aleas", "Friday?", "Are we still on for Friday", 60 * 26, true); m(5, "GitHub", "[Bramble] Run passed", "All checks have passed", 60 * 27, true)
        db.done(f, 1)
    }
    private fun open(i: Intent) { a = Robolectric.buildActivity(MailActivity::class.java, i).setup().get(); idle() }
    private fun idle() { repeat(3) { ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS); Thread.sleep(40) } }
    private fun shot(n: String) { idle(); val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("build/shots").mkdirs(); File("build/shots/$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun all(v: View = a.window.decorView): List<View> = if (v.visibility != View.VISIBLE) emptyList() else listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
    private fun say(t: String) = all().filterIsInstance<TextView>().firstOrNull { it.text.toString() == t }
    private fun has(t: String) = all().filterIsInstance<TextView>().any { t in it.text.toString() }
    private fun tap(t: String) { fun up(v: View?): View? { var x = v; while (x != null && !x.hasOnClickListeners()) x = x.parent as? View; return x }; (up(all().firstOrNull { it.contentDescription == t }) ?: up(say(t)) ?: throw AssertionError("No $t among " + all().filterIsInstance<TextView>().map { it.text })).performClick(); idle() }
    private fun key(k: Int) { a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)); idle() }
    private fun box(i: Int) = all().filterIsInstance<EditText>()[i]

    private fun tour(n: String) {
        fill(); open(Intent(MailActivity.LIST)); shot("${n}1_list"); assertTrue(has("New schedule")); assertTrue(has("Older messages") || all().any { it is ListView }); val list = all().filterIsInstance<ListView>().first(); list.performItemClick(null, 1, 0); idle()
        shot("${n}2_read"); assertTrue(has("Schedule December.pdf")); assertTrue("Reading marks it", db.mails(listOf(db.folder(me, Role.INBOX)!!.id)).first { it.subject == "New schedule" }.read); assertEquals("read", db.todos(me).single().what)
        key(KeyEvent.KEYCODE_N); assertTrue("N goes to the next one", has("gorilla mob")); key(KeyEvent.KEYCODE_P); assertTrue(has("New schedule")); key(KeyEvent.KEYCODE_R); ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS); idle(); shot("${n}3_reply"); assertTrue(has("Re: New schedule")); assertTrue(has("> Hi everyone"))
        val text = all().filterIsInstance<EditText>().first { "wrote:" in it.text }; text.setText("Got it, thanks!" + text.text); a.goBack(); idle(); assertEquals("Left half way, it's kept", "Re: New schedule", db.drafts(me).single().subject); a.goBack(); a.goBack(); assertTrue(a.isFinishing)
    }
    @Test fun light() = tour("l")
    @Test @Config(qualifiers = "w360dp-h340dp-night-xhdpi") fun dark() = tour("d")

    @Test fun signingIn() {
        open(Intent(MailActivity.ADD)); shot("s1_add"); tap("AOL"); shot("s2_aol"); assertTrue(has("Open AOL's page")); assertEquals(0, db.accounts().size); a.goBack(); idle(); tap("Outlook"); shot("s3_outlook"); a.goBack(); idle(); tap("Bluesky"); shot("s4_sky")
        box(0).setText("raiden"); box(1).setText("mymainpassword"); tap("Sign in"); assertTrue("Never takes the main password", has("isn't an app password"))
    }
    @Test fun writes() {
        fill(); open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:aleas@test.ca?subject=Hello%20there&body=See%20you"))); shot("w1_write"); assertEquals("aleas@test.ca, ", box(0).text.toString()); assertTrue(has("Hello there")); box(0).setText("nonsense"); tap("Send"); assertEquals(0, db.drafts().size); box(0).setText("aleas@test.ca, "); tap("Send"); assertEquals("aleas@test.ca", db.drafts().single().to); assertEquals(Draft.WAITING, db.drafts().single().state); assertTrue(a.isFinishing)
    }
    @Test fun searches() { fill(); open(Intent(MailActivity.LIST)); key(KeyEvent.KEYCODE_S); box(0).setText("friday"); shot("f1_search"); assertTrue(has("Aleas")); assertFalse(has("GitHub")); a.goBack(); idle(); assertTrue(has("GitHub")); tap("Folders"); shot("f2_folders"); assertTrue(has("Archive")) }

    // ---- Bluesky
    private val asked = ArrayList<Pair<String, JSONObject?>>(); private var old = false
    private fun fake() { Sky.call = { u, t, b, k -> val w = u.substringAfter("/xrpc/"); asked += w to if (k == "application/json" && b != null && b.isNotEmpty()) JSONObject(String(b)) else null
        when {
            w.startsWith("com.atproto.server.createSession") -> JSONObject("""{"did":"did:plc:me","handle":"itsraiden.bsky.social","accessJwt":"A1","refreshJwt":"R1","didDoc":{"service":[{"id":"#atproto_pds","serviceEndpoint":"https://pds.test"}]}}""").toString()
            w.startsWith("com.atproto.server.refreshSession") -> { assertEquals("R1", t); old = false; """{"accessJwt":"A2","refreshJwt":"R2","did":"did:plc:me","handle":"itsraiden.bsky.social"}""" }
            old -> throw Web.Refused(400, """{"error":"ExpiredToken","message":"Token has expired"}""")
            w.startsWith("app.bsky.actor.getProfile") -> """{"displayName":"Raiden"}"""
            w.startsWith("app.bsky.notification.listNotifications") -> JSONObject().put("notifications", notes).toString()
            w.startsWith("app.bsky.feed.getPosts") -> """{"posts":[{"uri":"at://did:plc:me/app.bsky.feed.post/mine","record":{"text":"Bramble runs on my Titan!"}}]}"""
            w.startsWith("com.atproto.identity.resolveHandle") -> """{"did":"did:plc:aleas"}"""
            w.startsWith("com.atproto.repo.uploadBlob") -> """{"blob":{"${'$'}type":"blob","ref":{"${'$'}link":"x"},"mimeType":"image/jpeg","size":3}}"""
            else -> """{"uri":"at://x","cid":"c"}"""
        } } }
    private val notes = JSONArray()
    private fun note(n: Int, kind: String, text: String, min: Int, read: Boolean = false) { notes.put(JSONObject("""{"uri":"at://did:plc:a$n/app.bsky.feed.post/$n","cid":"cid$n","reason":"$kind","isRead":$read,"indexedAt":"${java.time.Instant.ofEpochMilli(ago(min))}","author":{"did":"did:plc:a$n","handle":"friend$n.bsky.social","displayName":"Friend $n"},"record":{"text":"$text"}}""").apply { if (kind == "reply") getJSONObject("record").put("reply", JSONObject("""{"root":{"uri":"at://root","cid":"rootcid"}}""")); if (kind == "like") put("reasonSubject", "at://did:plc:me/app.bsky.feed.post/mine") }) }
    private fun until(f: () -> Boolean) { val end = System.currentTimeMillis() + 8000; while (!f()) { if (System.currentTimeMillis() > end) fail("Never"); ShadowLooper.idleMainLooper(); Thread.sleep(10) } }

    @Test fun bluesky() {
        fake(); note(1, "reply", "that looks so good, does it have the Hub?", 3); note(2, "like", "", 8); val told = ArrayList<Sky.Note>(); Sky.arrived = { told += it }; var id: Long? = null; Sky.signIn("itsraiden", "abcd-efgh-ijkl-mnop") { i, e -> assertNull("$e", e); id = i }; until { id != null && db.notes(id!!).size == 2 && !db.sky(id!!)!!.first }
        assertEquals("itsraiden.bsky.social", asked[0].second!!.getString("identifier")); assertTrue("Nothing for what was there before", told.isEmpty()); assertEquals("Liked your post: Bramble runs on my Titan!", db.notes(id!!)[1].line)
        old = true; note(3, "mention", "@itsraiden.bsky.social look at this", 1); Sky.check(id!!); until { told.isNotEmpty() }; assertEquals("A worn-out pass is renewed", "A2" to "R2", db.skyKeys(id!!)); assertEquals("Friend 3", told.single().who)
        // Out it goes, with links and people marked by where they are in bytes
        var e: Throwable? = IllegalStateException(); Sky.post(id!!, "Salut \uD83D\uDC4B @aleas.bsky.social see https://example.ca/x. #bramble", listOf(Sky.Pic(byteArrayOf(1), "image/jpeg", 4, 3, "A phone")), db.notes(id!!).first { it.kind == "reply" }) { e = it }; until { e == null }
        val r = asked.last { it.first.startsWith("com.atproto.repo.createRecord") }.second!!; assertEquals("did:plc:me", r.getString("repo")); val p = r.getJSONObject("record"); assertEquals("at://root", p.getJSONObject("reply").getJSONObject("root").getString("uri")); assertEquals("at://did:plc:a1/app.bsky.feed.post/1", p.getJSONObject("reply").getJSONObject("parent").getString("uri"))
        val f = p.getJSONArray("facets"); assertEquals(3, f.length())
        fun cut(i: Int) = f.getJSONObject(i).getJSONObject("index").let { String(p.getString("text").toByteArray().copyOfRange(it.getInt("byteStart"), it.getInt("byteEnd"))) }
        assertEquals(listOf("https://example.ca/x", "@aleas.bsky.social", "#bramble"), (0..2).map(::cut)); assertEquals("A phone", p.getJSONObject("embed").getJSONArray("images").getJSONObject(0).getString("alt"))
        assertEquals(2, Sky.count("a\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"))
        val n = db.notes(id!!).first { it.kind == "reply" }; open(Intent(MailActivity.OPEN).putExtra("id", -n.id)); shot("b1_note"); assertTrue(db.note(n.id)!!.read); tap("Reply"); box(0).setText("It does! Everything lands in there."); shot("b2_reply"); tap("Post"); until { asked.count { it.first.startsWith("com.atproto.repo.createRecord") } == 2 }
        val b = HubMail.list(); assertEquals(3, b.getParcelableArrayList<android.os.Bundle>("items")!!.size); assertEquals("Bluesky", b.getParcelableArrayList<android.os.Bundle>("accounts")!!.single().getString("name"))
    }
}
