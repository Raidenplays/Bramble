package ca.itsraiden.bramble.mail

import android.net.Uri
import android.text.InputType
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import ca.itsraiden.bramble.*
import ca.itsraiden.bramble.MenuItem
import ca.itsraiden.bramble.system.R

private val PASSWORD = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
private fun colour(p: Provider) = when (p.id) { "aol" -> 0xFF39424E.toInt(); "gmail" -> 0xFFB0452F.toInt(); "outlook" -> 0xFF2F5FA8.toInt(); "yahoo" -> 0xFF6A3FA0.toInt(); "icloud" -> 0xFF4C8FB8.toInt(); else -> 0xFF6E7A3A.toInt() }
const val SKY_BLUE = 0xFF2A7DE1.toInt()

/** A page that's a form: scrolls, with Back along the bottom. */
abstract class Form(host: MailActivity, name: String) : Page(host) {
    protected val form = col(host).apply { setPadding(0, 0, 0, dp(16)) }
    init {
        title.text = name
        val s = ScrollView(host).apply { addView(form, fl(MATCH, WRAP)) }; page.addView(s, fl(MATCH, MATCH).apply { bottomMargin = dp(ActionBar.HEIGHT) })
        addView(row(host).apply { setBackgroundColor(Ui.BAND); addView(back(), lp(dp(54), MATCH)); addView(Slant(host), lp(dp(14), MATCH)) }, fl(MATCH, dp(ActionBar.HEIGHT), Gravity.BOTTOM))
    }
    protected fun words(t: String, size: Float = 14.5f, c: Int = Ui.INK) = context.label(t, size, c).apply { setPadding(dp(12), dp(8), dp(12), dp(4)); setLineSpacing(0f, 1.1f) }.also { form.addView(it) }
    protected fun head(t: String) { form.addView(context.label(t, 12f, Ui.BLUE, Ui.medium).apply { setPadding(dp(12), dp(10), dp(12), dp(4)) }); form.addView(rule(), lp(MATCH, 1)) }
    protected fun field(name: String, e: EditText): EditText { form.addView(context.label(name, 12f, Ui.INK3).apply { setPadding(dp(12), dp(8), dp(12), 0) }); form.addView(e, lp(MATCH, dp(40))); form.addView(rule(), lp(MATCH, 1)); return e }
    protected fun button(t: String, main: Boolean, run: () -> Unit) = context.key(t, main, run).also { form.addView(it, lp(MATCH, dp(40)).apply { setMargins(dp(12), dp(12), dp(12), 0) }) }
    protected fun steps(l: List<String>) = l.forEachIndexed { i, t -> form.addView(row(context, Gravity.TOP).apply { setPadding(dp(12), dp(7), dp(12), 0); addView(context.tile("${i + 1}", Ui.BLUE, 12f), lp(dp(20), dp(20))); addView(context.label(t, 14.5f, Ui.INK).apply { setLineSpacing(0f, 1.08f) }, lp(0, WRAP, 1f).apply { marginStart = dp(10) }) }) }
    protected fun entry(icon: View, name: String, sub: String, run: () -> Unit) { form.addView(row(context).apply { background = Ui.pressable(); minimumHeight = dp(48); setPadding(dp(12), dp(5), dp(12), dp(5)); addView(icon, lp(dp(28), dp(28))); addView(col(context).apply { addView(context.label(name, 16f, Ui.INK, lines = 1)); if (sub.isNotEmpty()) addView(context.label(sub, 12.8f, Ui.INK3, lines = 2)) }, lp(0, WRAP, 1f).apply { marginStart = dp(12) }); setOnClickListener { run() } }, lp(MATCH, WRAP)); form.addView(rule(), lp(MATCH, 1)) }
    protected fun switch(name: String, on: Boolean, f: (Boolean) -> Unit) { form.addView(row(context).apply { minimumHeight = dp(48); setPadding(dp(12), 0, dp(12), 0); background = Ui.pressable(); addView(context.label(name, 16f, Ui.INK), lp(0, WRAP, 1f)); val s = Toggle(context, on); addView(s, lp(dp(52), dp(28))); setOnClickListener { s.on = !s.on; f(s.on) } }, lp(MATCH, WRAP)); form.addView(rule(), lp(MATCH, 1)) }
}
/** Our square switch. */
class Toggle(c: android.content.Context, on: Boolean) : View(c) {
    var on = on; set(v) { field = v; contentDescription = if (v) "On" else "Off"; invalidate() }
    private val p = android.graphics.Paint(1)
    override fun onDraw(c: android.graphics.Canvas) { val d = resources.displayMetrics.density; p.color = if (on) Ui.BLUE else 0xFF9A9A9A.toInt(); c.drawRoundRect(0f, 0f, 52 * d, 28 * d, 4 * d, 4 * d, p); p.color = -1; val x = if (on) 28 * d else 4 * d; c.drawRoundRect(x, 4 * d, x + 20 * d, 24 * d, 2 * d, 2 * d, p) }
}

/** Which service. */
class AddPage(host: MailActivity) : Form(host, "Add an account") {
    init {
        head("Email"); for (p in Providers.all) entry(context.tile(if (p.id == "other") "@" else p.name.take(1).uppercase(), colour(p)), p.name, if (p.id == "other") "Work, school, your own address, or any other service" else "") { if (p == Providers.OUTLOOK) host.go(OutlookPage(host)) else host.go(SignInPage(host, p, null)) }
        head("Social"); entry(ImageView(context).apply { setImageResource(ca.itsraiden.bramble.mail.R.drawable.m_sky); setColorFilter(-1); setPadding(dp(4), dp(4), dp(4), dp(4)); background = context.tile("", SKY_BLUE).background }, "Bluesky", "Replies and mentions in the Hub, and posting from it") { host.go(SkyInPage(host, null)) }
    }
}

class SignInPage(host: MailActivity, private val p: Provider, private val again: Account?) : Form(host, if (p.id == "other") "Email" else p.name) {
    private val mail: EditText; private val pass: EditText; private val go: TextView; private val said: TextView
    private val user: EditText; private val more: LinearLayout; private val ih: EditText; private val ip: EditText; private val sh: EditText; private val sp: EditText; private var il = Lock.SSL; private var sl = Lock.SSL; private var found = false; private var busy = false
    init {
        if (p.how.isNotEmpty()) { words("${p.name} wants a password made just for this app. It takes a minute, once:"); steps(p.how); button("Open ${p.name}'s page", false) { host.link(Uri.parse(p.page)) } }
        mail = field("Email address", host.box("", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)); pass = field(if (p.how.isEmpty()) "Password" else "The password it gave you", host.box("", PASSWORD))
        // What was typed has to survive a trip to the browser, but never ends up in a saved copy of this page.
        pass.isSaveEnabled = false; pass.importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        val here = form.childCount; user = field("Your name, as people will see it", host.box("", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS))
        val first = form.childCount; ih = field("Incoming server (IMAP)", host.box("imap.example.com", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)); ip = field("Its port", host.box("993", InputType.TYPE_CLASS_NUMBER)); sh = field("Outgoing server (SMTP)", host.box("smtp.example.com", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)); sp = field("Its port", host.box("465", InputType.TYPE_CLASS_NUMBER))
        more = col(host); val l = (first until form.childCount).map { form.getChildAt(it) }; l.forEach { form.removeView(it); more.addView(it) }; form.addView(more); more.visibility = GONE
        said = words("", 14f, Ui.SPARK).apply { visibility = GONE }; go = button("Sign in", true) { start() }
        if (again != null) { mail.setText(again.email); mail.isEnabled = false; user.setText(again.name); (here until first).forEach { form.getChildAt(it).visibility = GONE }; fill(again.imap, again.smtp) }
        pass.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI; pass.setOnEditorActionListener { _, _, _ -> start(); true }
    }
    private fun fill(i: Server, s: Server) { ih.setText(i.host); ip.setText("${i.port}"); il = i.lock; sh.setText(s.host); sp.setText("${s.port}"); sl = s.lock }
    private fun say(t: String) { said.text = t; said.visibility = if (t.isEmpty()) GONE else VISIBLE }
    private fun wait(on: Boolean, t: String = "Signing in\u2026") { busy = on; go.text = if (on) t else "Sign in"; go.alpha = if (on) .6f else 1f }
    private fun start() {
        if (busy) return; val m = mail.text.toString().trim(); if (!Address.ok(m)) { say("That isn't a whole email address"); return }; if (pass.text.isEmpty()) { say("Type the password"); return }
        host.hush(); say("")
        val known = if (again != null) null else if (p.id != "other") p else Providers.forMail(m)
        if (known === Providers.OUTLOOK) { host.go(OutlookPage(host, m)); return }
        if (known != null && known !== p) { host.swap(SignInPage(host, known, null).also { it.mail.setText(m) }); return }
        if (known != null) { enter(m, known.id, m, known.imap, known.smtp); return }
        if (again != null) { enter(m, again.kind, again.user, again.imap, again.smtp); return }
        if (more.visibility == VISIBLE) { fun lock(port: Int) = if (port == 587 || port == 143 || port == 25) Lock.STARTTLS else Lock.SSL
            val a = ip.text.toString().toIntOrNull() ?: 993; val b = sp.text.toString().toIntOrNull() ?: 465; if (ih.text.isBlank() || sh.text.isBlank()) { say("Both servers are needed"); return }; enter(m, "other", m, Server(ih.text.toString().trim(), a, lock(a)), Server(sh.text.toString().trim(), b, lock(b))); return }
        wait(true, "Looking for the server\u2026"); Thread { val f = Providers.find(m); host.runOnUiThread { wait(false); if (f != null) { fill(f.first, f.second); enter(m, "other", f.third, f.first, f.second) } else { more.visibility = VISIBLE; val d = m.substringAfter('@'); fill(Server("imap.$d", 993, Lock.SSL), Server("smtp.$d", 465, Lock.SSL)); say("Couldn't find the settings for $d. Check these with whoever runs it.") } } }.start()
    }
    private fun enter(m: String, kind: String, user: String, i: Server, s: Server) {
        wait(true); Post.signIn(Account(again?.id ?: 0, m, this.user.text.toString().trim(), kind, user, i, s, again?.signature ?: "Sent from my Titan Pocket", again?.notify ?: true), Providers.tidy(Providers.of(kind), pass.text.toString())) { id, e ->
            wait(false); if (id != null) { pass.setText(""); host.signedIn(id) } else say(when { Post.refused(e) -> if (p.how.isNotEmpty()) "${p.name} said no. Make sure it's the password its page gave you, not your usual one." else "That address or password wasn't right"; e is javax.mail.MessagingException && generateSequence<Throwable>(e) { (it as? javax.mail.MessagingException)?.nextException ?: it.cause }.any { it is javax.net.ssl.SSLException } -> "The connection to ${i.host} wasn't safe, so it was dropped"; else -> "Couldn't reach the mail server" })
        }
    }
}

/** Outlook signs in on Microsoft's own page. */
class OutlookPage(host: MailActivity, private val mail: String = "") : Form(host, "Outlook") {
    private val said: TextView
    init {
        if (Microsoft.ready) { words("Microsoft's own sign-in page opens in the browser, and brings you back here when it's done."); button("Sign in with Microsoft", true) { host.microsoft(mail) } }
        else words("Outlook, Hotmail and Live need Microsoft to approve an app before it can sign in, and this copy of BrambleOS hasn't been given its number yet.\n\nEvery other service here works now.")
        said = words("", 14f, Ui.SPARK)
    }
    fun say(t: String) { said.text = t }
}

class SkyInPage(host: MailActivity, again: Sky.Me?) : Form(host, "Bluesky") {
    init {
        words("Bluesky makes a password just for this app:"); steps(listOf("Open the page below and sign in.", "Tap Add App Password and name it Bramble.", "It shows you a password like abcd-efgh-ijkl-mnop. Type that in here.")); button("Open Bluesky's page", false) { host.link(Uri.parse(Sky.PASSWORDS)) }
        val who = field("Your handle", host.box("you.bsky.social", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)); val pass = field("The password it gave you", host.box("", PASSWORD)); pass.isSaveEnabled = false; pass.importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        if (again != null) { who.setText(again.handle); who.isEnabled = false }
        val said = words("", 14f, Ui.SPARK); var busy = false; lateinit var go: TextView
        fun start() {
            if (busy) return; if (who.text.isBlank()) { said.text = "Type your handle"; return }; if (!Sky.appPassword(pass.text.toString())) { said.text = "That isn't an app password. Keep your main one to yourself, and make one on the page above."; return }
            busy = true; go.text = "Signing in\u2026"; said.text = ""; host.hush(); Sky.signIn(who.text.toString(), pass.text.toString()) { id, e -> busy = false; go.text = "Sign in"; if (id != null) { pass.setText(""); host.signedIn(-1) } else said.text = Sky.why(e) }
        }
        go = button("Sign in", true) { start() }; pass.setOnEditorActionListener { _, _, _ -> start(); true }
    }
}

/** Everything that's signed in. */
class AccountsPage(host: MailActivity) : Form(host, "Accounts") {
    private var was = ""
    init { fresh() }
    override fun fresh() {
        val a = Post.db.accounts(); val s = Post.db.skies(); val now = "$a$s"; if (now == was) return; was = now; form.removeAllViews()
        for (x in a) { val p = Providers.of(x.kind); entry(context.tile(if (p.id == "other") "@" else p.name.take(1), colour(p)), x.email, if (x.trouble == "password") "Needs its password again" else p.name.takeIf { it != "Other" } ?: "Email") { host.go(OnePage(host, x.id)) } }
        for (x in s) entry(ImageView(context).apply { setImageResource(ca.itsraiden.bramble.mail.R.drawable.m_sky); setColorFilter(-1); setPadding(dp(4), dp(4), dp(4), dp(4)); background = context.tile("", SKY_BLUE).background }, "@${x.handle}", if (x.trouble == "password") "Needs its password again" else "Bluesky") { host.go(SkyOnePage(host, x.id)) }
        button("Add an account", true) { host.go(AddPage(host)) }
    }
}
class OnePage(host: MailActivity, private val id: Long) : Form(host, Post.db.account(id)?.email ?: "Account") {
    private val name: EditText; private val sign: EditText; private var notify = true
    init {
        val a = Post.db.account(id); notify = a?.notify ?: true
        if (a?.trouble == "password") button("Sign in again", true) { host.setUp(a) }
        name = field("Your name, as people will see it", host.box("", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)); name.setText(a?.name)
        sign = field("Signature, under what you write", host.box("None", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 4)); sign.layoutParams = lp(MATCH, WRAP); sign.setText(a?.signature)
        switch("Tell me about new mail", notify) { notify = it }
        button("Remove account", false) { host.ask("Remove ${a?.email}?", "Your mail stays with ${a?.let { Providers.of(it.kind).name }?.takeIf { it != "Other" } ?: "the mail service"}. Anything here that hasn't been sent is lost.", "Remove") { Post.remove(id); Accounts.match(context); host.removed() } }
    }
    override fun leaving() { if (Post.db.account(id) != null) { Post.db.change(id, name.text.toString().trim(), sign.text.toString().trim(), notify); Post.changed() } }
}
class SkyOnePage(host: MailActivity, private val id: Long) : Form(host, "Bluesky") {
    init {
        val m = Post.db.sky(id); var likes = m?.likes ?: true; var notify = m?.notify ?: true; if (m != null) words("@${m.handle}", 16f)
        if (m?.trouble == "password") button("Sign in again", true) { host.go(SkyInPage(host, m)) }
        fun keep() { Post.db.changeSky(id, likes, notify); Post.changed() }
        switch("Tell me when something happens", notify) { notify = it; keep() }; switch("Likes and reposts too", likes) { likes = it; keep() }
        button("Remove account", false) { host.ask("Remove @${m?.handle}?", "Your Bluesky account stays as it is.", "Remove") { Sky.remove(id); Accounts.match(context); host.removed() } }
    }
}

// ---- Bluesky itself

/** Something from Bluesky, and what to do about it. */
class SkyPage(host: MailActivity, private var n: Sky.Note) : Page(host) {
    private val body = col(host)
    init {
        title.text = n.did_; note.text = "Bluesky"; page.addView(ScrollView(host).apply { addView(body, fl(MATCH, WRAP)); clipToPadding = false; setPadding(0, 0, 0, dp(ActionBar.HEIGHT + ActionBar.RISE)) }, fl(MATCH, MATCH)); if (!n.read) Sky.read(listOf(n)); draw()
        val open = host.action(R.drawable.i_open, "Open") { host.link(n.link) }
        actions(if (n.talk) ActionBar(host, back(), host.action(ca.itsraiden.bramble.mail.R.drawable.m_heart, "Like") { like() }, ca.itsraiden.bramble.mail.R.drawable.m_reply, "Reply", host.action(ca.itsraiden.bramble.mail.R.drawable.m_repeat, "Repost") { Sky.repost(n) { host.toast(if (it == null) "Reposted" else Sky.why(it)) } }, host.icon(R.drawable.i_open, "Open in the browser", Ui.INK, 12) { host.link(n.link) }) { host.go(SkyWritePage(host, n.sky, n)) }
            else if (n.kind == "follow") ActionBar(host, back(), null, ca.itsraiden.bramble.mail.R.drawable.m_add, "Follow back", open, null) { Sky.follow(n) { host.toast(if (it == null) "Following ${n.who}" else Sky.why(it)) } }
            else ActionBar(host, back(), null, R.drawable.i_open, "Open", null, null) { host.link(n.link) })
    }
    private fun like() { if (n.liked) return; Sky.like(n) { host.toast(if (it == null) "Liked" else Sky.why(it)); Post.db.note(n.id)?.let { x -> n = x } } }
    private fun draw() {
        body.addView(row(context).apply { setPadding(dp(12), dp(10), dp(12), dp(6)); addView(context.tile(n.who.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "@", shade(n.did)), lp(dp(34), dp(34))); addView(col(context).apply { addView(context.label(n.who, 16f, Ui.INK, Ui.medium, 1)); addView(context.label("@${n.handle}  ${android.text.format.DateUtils.formatDateTime(context, n.time, android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_ABBREV_ALL)}", 12f, Ui.INK3, lines = 1)) }, lp(0, WRAP, 1f).apply { marginStart = dp(10) }) })
        body.addView(context.label(if (n.talk) n.text.ifBlank { "No words, only a picture or a link" } else if (n.about.isNotBlank()) n.about else n.did_, 17f, if (n.talk) Ui.INK else Ui.INK2).apply { setPadding(dp(12), dp(6), dp(12), dp(16)); setLineSpacing(0f, 1.12f); setTextIsSelectable(true) })
    }
    override fun key(e: KeyEvent): Boolean { when (e.keyCode) { KeyEvent.KEYCODE_R -> if (n.talk) host.go(SkyWritePage(host, n.sky, n)) else return false; KeyEvent.KEYCODE_L -> if (n.talk) like() else return false; else -> return false }; return true }
}

/** A post, or an answer to one. */
class SkyWritePage(host: MailActivity, private var sky: Long, private val to: Sky.Note? = null, start: String = "") : Page(host) {
    private val text = host.box(if (to == null) "What's up?" else "Reply to ${to.who}", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT, Int.MAX_VALUE).apply { gravity = Gravity.TOP; textSize = 18f }
    private val left = host.label("", 13f, Ui.INK2, Ui.medium); private val pics = row(host); private val mine = ArrayList<Sky.Pic>(); private var busy = false; private var done = false
    init {
        title.text = if (to == null) "Bluesky post" else "Reply"; top.addView(left, lp(WRAP, WRAP).apply { marginEnd = dp(12) }); val all = Post.db.skies()
        page.addView(col(host).apply {
            if (all.size > 1 && to == null) addView(host.label("From @${Post.db.sky(sky)?.handle}", 13.5f, Ui.INK2).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(12), 0); background = Ui.pressable(); setOnClickListener { host.menu("From", all.map { a -> MenuItem(R.drawable.i_user, "@${a.handle}", a.id == sky) { sky = a.id; this.text = "From @${a.handle}" } }) } }, lp(MATCH, dp(34)))
            if (to != null) addView(host.label(to.text, 13f, Ui.INK3, lines = 2).apply { setPadding(dp(12), dp(8), dp(12), dp(8)); setBackgroundColor(Ui.BAND) }, lp(MATCH, WRAP))
            addView(text, lp(MATCH, 0, 1f)); addView(HorizontalScrollView(host).apply { addView(pics.apply { setPadding(dp(8), 0, dp(8), 0) }) }, lp(MATCH, WRAP))
        }, fl(MATCH, MATCH).apply { bottomMargin = dp(ActionBar.HEIGHT + ActionBar.RISE) })
        actions(ActionBar(host, back(), host.action(ca.itsraiden.bramble.mail.R.drawable.m_picture, "Picture") { if (mine.size < 4) host.pick("image/*") { l -> l.take(4 - mine.size).forEach(::add) } }, R.drawable.i_send, "Post", null, null) { send() })
        text.heard { count() }; text.setText(start); count(); post { host.type(text) }
    }
    private fun count() { val n = Sky.MOST - Sky.count(text.text.toString()); left.text = "$n"; left.setTextColor(if (n < 0) Ui.SPARK else Ui.INK2) }
    fun add(u: Uri) = host.picture(u) { p -> if (p == null) host.toast("Couldn't use that picture") else if (mine.size < 4) { mine += p; show() } }
    private fun show() { pics.removeAllViews(); mine.forEachIndexed { i, p -> pics.addView(FrameLayout(context).apply {
        addView(ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(p.bytes, 0, p.bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })); contentDescription = p.alt.ifEmpty { "Picture" } }, fl(MATCH, MATCH)); addView(context.label(if (p.alt.isEmpty()) "Describe" else "Described", 10.5f, -1, Ui.medium).apply { gravity = Gravity.CENTER; setBackgroundColor(0xB0000000.toInt()) }, fl(MATCH, dp(18), Gravity.BOTTOM))
        addView(context.icon(R.drawable.i_close, "Take out", -1, 4) { mine.removeAt(i); show() }.apply { setBackgroundColor(0xB0000000.toInt()) }, fl(dp(22), dp(22), Gravity.TOP or Gravity.END))
        setOnClickListener { host.askWords("Describe it for people who can't see it", p.alt) { t -> mine[i] = Sky.Pic(p.bytes, p.type, p.w, p.h, t.trim()); show() } }
    }, lp(dp(76), dp(76)).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }) } }
    private fun send() {
        val t = text.text.toString().trim(); if (busy || t.isEmpty() && mine.isEmpty()) return; if (Sky.count(t) > Sky.MOST) { host.toast("That's too long for one post"); return }
        busy = true; note.text = "Posting\u2026"; Sky.post(sky, t, mine, to) { e -> busy = false; note.text = ""; if (e == null) { done = true; host.toast(if (to == null) "Posted" else "Reply posted"); host.close(this) } else host.toast(Sky.why(e)) }
    }
    override fun back(x: Unit): Boolean { if (done || text.text.isBlank() && mine.isEmpty()) return false; host.ask("Discard this post?", null, "Discard") { done = true; host.goBack() }; return true }
}
