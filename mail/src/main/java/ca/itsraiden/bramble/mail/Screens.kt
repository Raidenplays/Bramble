package ca.itsraiden.bramble.mail

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.method.LinkMovementMethod
import android.text.util.Linkify
import android.view.*
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.*
import ca.itsraiden.bramble.*
import ca.itsraiden.bramble.MenuItem
import ca.itsraiden.bramble.system.R
import java.io.File

private const val YELLOW = 0xFFF5B800.toInt(); private const val GREY = 0xFF929292.toInt()
private val Context.bar get() = if (square) 40 else 50
private val Context.foot get() = ActionBar.HEIGHT + ActionBar.RISE

/** What every page has: a title bar, the page, and an action bar over the bottom of it. */
abstract class Page(val host: MailActivity) : FrameLayout(host) {
    protected val title = host.label("", 17f, Ui.INK, Ui.medium, 1); protected val note = host.label("", 11.5f, Ui.INK2, lines = 1)
    protected val top = row(host).apply { background = Ui.titleBar(host); setPadding(dp(10), 0, 0, dp(2)); addView(title, lp(0, WRAP, 1f)); addView(note, lp(WRAP, WRAP).apply { marginEnd = dp(10) }) }
    protected val page = FrameLayout(host)
    init { setBackgroundColor(Ui.PAPER); isClickable = true; addView(col(host).apply { addView(this@Page.top, lp(MATCH, dp(host.bar))); addView(page, lp(MATCH, 0, 1f)) }, fl(MATCH, MATCH)) }
    protected fun actions(b: ActionBar) = addView(b, fl(MATCH, dp(context.foot), Gravity.BOTTOM))
    protected fun back() = host.icon(R.drawable.i_back, "Back", Ui.INK, 14) { host.goBack() }
    protected fun barLine() { top.addView(line(context, Ui.EDGE), lp(1, MATCH).apply { topMargin = dp(7); bottomMargin = dp(5) }) }
    /** Something in the store changed. */
    open fun fresh() {}
    /** Back was pressed. False when there's nothing left to close here. */
    open fun back(x: Unit): Boolean = false
    open fun key(e: KeyEvent): Boolean = false
    open fun leaving() {}
    protected fun rule() = line(context, Ui.PLINE)
}

fun Context.key(t: String, main: Boolean, run: () -> Unit) = label(t, 16f, if (main) -1 else Ui.INK, Ui.medium).apply { gravity = Gravity.CENTER; background = Ui.pressable(if (main) Ui.BLUE else Ui.KEY, dp(4).toFloat()); setOnClickListener { run() } }
fun Context.box(hint: String, type: Int, lines: Int = 1) = EditText(this).apply {
    this.hint = hint; inputType = type; textSize = 16f; typeface = Ui.regular; setTextColor(Ui.INK); setHintTextColor(Ui.INK3); background = null; setPadding(dp(12), dp(8), dp(12), dp(8)); if (lines == 1) isSingleLine = true else maxLines = lines
    imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN; filterTouchesWhenObscured = true
}
fun EditText.heard(f: (String) -> Unit) = addTextChangedListener(object : TextWatcher { override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}; override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}; override fun afterTextChanged(s: Editable) = f(s.toString()) })
/** A square with a letter, for a service or a person. Never anyone's logo. */
fun Context.tile(letter: String, color: Int, size: Float = 16f) = label(letter, size, -1, Ui.medium).apply { gravity = Gravity.CENTER; background = GradientDrawable().apply { setColor(color); cornerRadius = dp(2).toFloat() } }
private val SHADES = intArrayOf(0xFF4C7FA6.toInt(), 0xFF6B8E4E.toInt(), 0xFFB0644B.toInt(), 0xFF7A68A6.toInt(), 0xFF3E8E8C.toInt(), 0xFFA65C7A.toInt(), 0xFF8A7446.toInt())
fun shade(s: String) = SHADES[Math.floorMod(s.lowercase().hashCode(), SHADES.size)]
fun size(n: Long) = if (n < 1000) "$n B" else if (n < 1_000_000) "${n / 1000} KB" else String.format("%.1f MB", n / 1e6)

/** A folder, newest first, drawn like the Hub. */
class ListPage(host: MailActivity, private var folder: Folder?) : Page(host) {
    private val find = host.box("Search", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS).apply { visibility = GONE; imeOptions = imeOptions or EditorInfo.IME_ACTION_SEARCH }
    private val empty = host.label("", 16f, Ui.INK2, Ui.light).apply { gravity = Gravity.CENTER; setPadding(dp(24), 0, dp(24), dp(40)) }
    private var rows: List<Any> = emptyList(); private var words: String? = null; private var asking = false; private var searched = ""
    private val list = ListView(host); private val say = Say(host)
    private val all get() = folder?.let { listOf(it.id) } ?: Post.db.inboxes().map { it.id }
    private val whose get() = folder?.let { listOf(it.account) } ?: Post.db.accounts().map { it.id }
    private val adapter = object : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(i: Int) = rows[i]
        override fun getItemId(i: Int) = (rows[i] as? Mail)?.id ?: -i - 1L
        override fun getViewTypeCount() = 3
        override fun getItemViewType(i: Int) = when (rows[i]) { is Mail -> 0; is Draft -> 0; is Ask -> 2; else -> 1 }
        override fun areAllItemsEnabled() = false
        override fun isEnabled(i: Int) = rows[i] !is String
        override fun getView(i: Int, old: View?, p: ViewGroup): View = when (val r = rows[i]) {
            is Mail -> ((old as? MailRow) ?: MailRow(context)).apply { show(r, sentBox) }
            is Draft -> ((old as? MailRow) ?: MailRow(context)).apply { show(r) }
            is Ask -> ((old as? TextView) ?: context.label("", 14f, Ui.BLUE, Ui.medium).apply { gravity = Gravity.CENTER; layoutParams = AbsListView.LayoutParams(MATCH, dp(44)) }).apply { text = r.text }
            else -> ((old as? Head) ?: Head(context)).apply { name.text = r as String }
        }
    }
    private val sentBox get() = folder?.role == Role.SENT || folder?.role == Role.DRAFTS
    private class Ask(val text: String, val run: () -> Unit)
    private class Head(c: Context) : LinearLayout(c) { val name = c.label("", 11.5f, Ui.HEAD, Ui.medium).apply { setPadding(dp(8), 0, dp(8), 0); gravity = Gravity.CENTER_VERTICAL }; init { orientation = VERTICAL; addView(name, lp(MATCH, dp(19))); addView(line(c, Ui.RULE), lp(MATCH, dp(1))) } }

    init {
        top.addView(find, 0, lp(0, MATCH, 1f)); barLine(); top.addView(host.icon(R.drawable.i_readall, "Mark all read", Ui.INK, 9) { Post.read(Post.db.mails(all, Line.KEEP)) }, lp(dp(57), MATCH))
        list.adapter = adapter; list.divider = null; list.selector = ColorDrawable(0); list.clipToPadding = false; list.setPadding(0, 0, 0, dp(context.foot)); list.overScrollMode = OVER_SCROLL_NEVER; list.emptyView = empty
        list.setOnItemClickListener { _, _, i, _ -> when (val r = rows.getOrNull(i)) { is Mail -> host.read(r); is Draft -> host.write(r); is Ask -> r.run() } }
        list.setOnItemLongClickListener { _, _, i, _ -> (rows.getOrNull(i) as? Mail)?.let { host.mailMenu(it); true } ?: false }
        page.addView(col(host).apply { addView(say, lp(MATCH, WRAP)); addView(FrameLayout(host).apply { addView(list, fl(MATCH, MATCH)); addView(empty, fl(MATCH, MATCH)) }, lp(MATCH, 0, 1f)) }, fl(MATCH, MATCH))
        actions(ActionBar(host, host.icon(R.drawable.i_menu, "Folders", Ui.INK, 14) { folders() }, host.action(R.drawable.i_search, "Search") { search(true) }, R.drawable.i_edit, "Compose", host.action(ca.itsraiden.bramble.mail.R.drawable.m_refresh, "Refresh") { refresh() }, host.icon(R.drawable.i_more, "More", Ui.INK, 12) { more() }) { host.write(Draft(account = folder?.account ?: 0)) })
        find.heard { if (words != null) { words = it; fresh(); list.setSelection(0) } }
        find.setOnEditorActionListener { _, _, _ -> deeper(); true }
        refresh()
    }
    private fun refresh() { val f = folder; if (f == null) Post.checkAll() else { Post.open(f); if (f.role == Role.INBOX) Post.outbox(f.account) } }
    private fun search(on: Boolean) { words = if (on) "" else null; searched = ""; find.visibility = if (on) VISIBLE else GONE; title.visibility = if (on) GONE else VISIBLE; find.setText(""); if (on) host.type(find) else host.hush(); fresh() }
    /** On from what's on the phone to everything on the server. */
    private fun deeper() { val w = words?.trim().orEmpty(); if (w.isEmpty()) return; host.hush(); searched = w; asking = true; fresh(); var n = all.size; all.mapNotNull { Post.db.folder(it) }.forEach { f -> Post.search(f, w) { if (--n == 0) { asking = false; fresh() } } } }
    override fun fresh() {
        folder?.let { folder = Post.db.folder(it.id) ?: return host.goBack() }; val f = folder; val w = words; val acc = Post.db.accounts()
        title.text = f?.name ?: "All mail"; note.text = if (Post.busy(whose)) "Checking\u2026" else if (w == null) acc.firstOrNull { it.id == f?.account && acc.size > 1 }?.let { Providers.of(it.kind).name } ?: "" else ""
        val bad = acc.firstOrNull { it.id in whose && it.trouble == "password" }
        say.show(if (bad != null) "${bad.email} needs its password again" else if (Post.away(whose)) "No connection to the mail server" else "") { if (bad != null) host.setUp(bad) else refresh() }
        val out = ArrayList<Any>()
        if (w == null) {
            if (f == null || f.role == Role.INBOX || f.role == Role.DRAFTS) Post.db.drafts(f?.account).filter { it.state != Draft.WRITING || f?.role == Role.DRAFTS }.let { if (it.isNotEmpty()) { out.add(if (f?.role == Role.DRAFTS) "On this phone" else "Not sent yet"); out.addAll(it) } }
            days(Post.db.mails(all), out); if (f != null && Post.db.done(f.id) == 1) out += Ask("Older messages") { Post.older(f) {} }
        } else if (w.isNotBlank()) { days(Post.db.search(all, w), out); if (searched != w.trim()) out += Ask("Search the server for \u201C${w.trim()}\u201D") { deeper() } else if (asking) out += "Searching\u2026" else if (out.isEmpty()) out += "Nothing found" }
        empty.text = if (w != null) "Type a name or a word" else if (Post.busy(whose)) "Getting your mail\u2026" else "Nothing here"
        rows = out; adapter.notifyDataSetChanged()
    }
    private fun days(l: List<Mail>, out: ArrayList<Any>) { var day = ""; for (m in l) { val d = DateUtils.formatDateTime(context, m.time, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR); if (d != day) { day = d; out += d }; out += m } }
    private fun folders() = host.menu("Mail", buildList {
        val acc = Post.db.accounts(); if (acc.size > 1) add(MenuItem(R.drawable.i_hub, "All mail", folder == null) { go(null) })
        for (a in acc) for (f in Post.db.folders(a.id)) add(MenuItem(when (f.role) { Role.INBOX -> R.drawable.i_mail; Role.SENT -> R.drawable.i_send; Role.DRAFTS -> R.drawable.i_edit; Role.JUNK -> R.drawable.i_cancel; else -> R.drawable.i_folder },
            (if (f.role == Role.INBOX && acc.size > 1) Providers.of(a.kind).name + " inbox" else f.name) + if (f.unread > 0) "  (${f.unread})" else "", f.id == folder?.id) { go(f) })
    })
    private fun go(f: Folder?) { folder = f; if (words != null) search(false); list.setSelection(0); fresh(); refresh() }
    private fun more() = host.menu(title.text.toString(), buildList {
        add(MenuItem(R.drawable.i_hub, "Hub") { host.hub() }); add(MenuItem(R.drawable.i_settings, "Accounts") { host.accounts() })
        val f = folder; if (f != null && (f.role == Role.TRASH || f.role == Role.JUNK) && Post.db.count(f.id) > 0) add(MenuItem(R.drawable.i_trash, "Empty ${f.name}") { host.ask("Empty ${f.name}?", "The messages shown here will be deleted for good.", "Empty") { Post.delete(Post.db.mails(listOf(f.id), Line.KEEP)) } })
    })
    override fun back(x: Unit): Boolean { if (words == null) return false; search(false); return true }
    override fun key(e: KeyEvent): Boolean {
        if (words != null) return false
        val mails = rows.filterIsInstance<Mail>()
        when (e.keyCode) {
            KeyEvent.KEYCODE_C -> host.write(Draft(account = folder?.account ?: 0)); KeyEvent.KEYCODE_S -> search(true); KeyEvent.KEYCODE_U -> mails.firstOrNull { !it.read }?.let(host::read)
            KeyEvent.KEYCODE_T -> list.setSelection(0); KeyEvent.KEYCODE_B -> list.setSelection(rows.size - 1); KeyEvent.KEYCODE_SPACE -> list.smoothScrollBy(list.height * 9 / 10 * if (e.isShiftPressed) -1 else 1, 200)
            else -> return false
        }
        return true
    }
    /** The message after or before this one, for N and P. */
    fun beside(id: Long, by: Int): Mail? { val l = rows.filterIsInstance<Mail>(); val i = l.indexOfFirst { it.id == id }; return if (i < 0) null else l.getOrNull(i + by) }
}

/** A strip across the top with something that needs doing. */
class Say(c: Context) : LinearLayout(c) {
    private val t = c.label("", 13f, -1, Ui.medium, 1)
    init { visibility = GONE; gravity = Gravity.CENTER_VERTICAL; background = Ui.pressable(0xFFB0301F.toInt()); setPadding(dp(10), 0, dp(10), 0); minimumHeight = dp(32); addView(t, lp(0, WRAP, 1f)) }
    fun show(s: String, run: () -> Unit) { visibility = if (s.isEmpty()) GONE else VISIBLE; t.text = s; setOnClickListener { run() } }
}

class MailRow(c: Context) : FrameLayout(c) {
    private val pic = ImageView(c); private val who = c.label("", 15.5f, Ui.INK, Ui.regular, 1); private val time = c.label("", 11f, Ui.INK3); private val about = c.label("", 12.8f, Ui.INK3, lines = 1); private val mark = ImageView(c).apply { setColorFilter(YELLOW); setImageResource(R.drawable.i_star) }; private val clip = ImageView(c).apply { setImageResource(ca.itsraiden.bramble.mail.R.drawable.m_clip); setColorFilter(GREY) }
    init {
        addView(row(c).apply {
            background = Ui.pressable(Ui.PAPER); setPadding(0, dp(4), dp(10), dp(4)); minimumHeight = dp(if (c.square) 46 else 56)
            addView(pic, lp(dp(25), dp(25)).apply { marginStart = dp(12); marginEnd = dp(10) })
            addView(col(c).apply { addView(row(c).apply { addView(who, lp(0, WRAP, 1f)); addView(time, lp(WRAP, WRAP).apply { marginStart = dp(8) }) }); addView(row(c).apply { addView(about, lp(0, WRAP, 1f)); addView(clip, lp(dp(13), dp(13)).apply { marginStart = dp(4) }); addView(mark, lp(dp(13), dp(13)).apply { marginStart = dp(4) }) }, lp(MATCH, WRAP).apply { topMargin = dp(2) }) }, lp(0, WRAP, 1f))
        }, fl(MATCH, WRAP)); addView(line(c, Ui.PLINE), fl(MATCH, 1, Gravity.BOTTOM))
    }
    private fun put(icon: Int, tint: Int, name: String, sub: CharSequence, at: Long, bold: Boolean, star: Boolean, file: Boolean) {
        pic.setImageResource(icon); pic.setColorFilter(tint); who.text = name; who.typeface = if (bold) Ui.medium else Ui.regular; about.text = sub; time.text = if (at == 0L) "" else DateFormat.getTimeFormat(context).format(at); time.setTextColor(if (bold) Ui.BLUE else Ui.INK3)
        mark.visibility = if (star) VISIBLE else GONE; clip.visibility = if (file) VISIBLE else GONE; contentDescription = "${if (bold) "Unread, " else ""}$name, $sub, ${time.text}"
    }
    fun show(m: Mail, sent: Boolean) {
        val s = android.text.SpannableStringBuilder(m.subject.ifEmpty { "No subject" }).apply { setSpan(android.text.style.ForegroundColorSpan(if (m.read) Ui.INK2 else Ui.INK), 0, length, 0); if (m.preview.isNotEmpty()) append("  ${m.preview}") }
        put(if (m.answered) ca.itsraiden.bramble.mail.R.drawable.m_answered else if (m.read) ca.itsraiden.bramble.mail.R.drawable.m_open else R.drawable.i_mail, if (m.read) GREY else YELLOW, if (sent) "To " + Address.list(m.to).joinToString(", ") { it.shown } else m.from.shown, s, m.time, !m.read, m.star, m.files)
    }
    fun show(d: Draft) = put(R.drawable.i_edit, if (d.state == Draft.FAILED) Ui.SPARK else GREY, d.to.ifBlank { "No one yet" }, when (d.state) { Draft.FAILED -> "Not sent: ${d.why}"; Draft.WAITING -> "Sending\u2026  ${d.subject}"; else -> d.subject.ifBlank { d.body.trim().ifEmpty { "No subject" } } }, d.time, d.state == Draft.FAILED, false, d.files.isNotEmpty())
}

/** One message. */
@SuppressLint("ViewConstructor")
class ReadPage(host: MailActivity, var mail: Mail) : Page(host) {
    private val body = col(host); private val scroll = ScrollView(host).apply { addView(body, fl(MATCH, WRAP)); clipToPadding = false; setPadding(0, 0, 0, dp(host.foot)) }
    private var shown: Body? = null; private var pictures = false; private var failed = ""; private var asked = false; private var web: WebView? = null
    init {
        page.addView(scroll, fl(MATCH, MATCH)); title.textSize = 16f
        actions(ActionBar(host, back(), host.action(ca.itsraiden.bramble.mail.R.drawable.m_replyall, "Reply all") { host.answer(mail, true) }, ca.itsraiden.bramble.mail.R.drawable.m_reply, "Reply", host.action(R.drawable.i_trash, "Delete") { bin() }, host.icon(R.drawable.i_more, "More", Ui.INK, 12) { host.mailMenu(mail, true) }) { host.answer(mail, false) })
        Post.read(listOf(mail)); fresh()
    }
    private fun bin() = host.bin(mail) { host.goBack() }
    override fun fresh() {
        mail = Post.db.mail(mail.id) ?: return host.gone(this); val b = Post.db.body(mail.id)
        if (!b.whole && !asked) { asked = true; Post.body(mail) { e -> if (e != null) { failed = if (e is javax.mail.MessageRemovedException) "This message has been deleted" else "Couldn't get this message"; asked = false; draw(Body("", "", false)) } } }
        if (shown == null || shown!!.whole != b.whole) draw(b)
    }
    private fun draw(b: Body) {
        shown = b; title.text = Post.db.folder(mail.folder)?.name ?: "Message"; body.removeAllViews(); web?.destroy(); web = null
        body.addView(row(context).apply {
            setPadding(dp(12), dp(8), dp(12), dp(8)); addView(context.tile(mail.from.shown.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "@", shade(mail.from.mail)), lp(dp(34), dp(34)))
            addView(col(context).apply {
                addView(row(context).apply { addView(context.label(mail.from.shown, 15.5f, Ui.INK, Ui.medium, 1), lp(0, WRAP, 1f)); addView(context.label(DateUtils.formatDateTime(context, mail.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL), 11f, Ui.INK3), lp(WRAP, WRAP).apply { marginStart = dp(8) }) })
                val to = context.label("To " + (Address.list(mail.to) + Address.list(mail.cc)).joinToString(", ") { it.shown }, 12.5f, Ui.INK3, lines = 1); addView(to, lp(MATCH, WRAP).apply { topMargin = dp(2) })
                // The short names hide who it really is. A tap shows every address in full.
                var open = false; this.setOnClickListener { open = !open; to.maxLines = if (open) 40 else 1; to.text = if (open) "From ${mail.from}\nTo ${mail.to}" + if (mail.cc.isEmpty()) "" else "\nCc ${mail.cc}" else "To " + (Address.list(mail.to) + Address.list(mail.cc)).joinToString(", ") { it.shown } }
            }, lp(0, WRAP, 1f).apply { marginStart = dp(10) })
        }); body.addView(rule(), lp(MATCH, 1))
        body.addView(context.label(mail.subject.ifEmpty { "No subject" }, 17f, Ui.INK, Ui.medium).apply { setPadding(dp(12), dp(9), dp(12), dp(3)); setTextIsSelectable(true) })
        val files = if (b.whole) Post.db.parts(mail.id).filter { it.cid.isEmpty() } else emptyList()
        files.forEach { body.addView(FileRow(it), lp(MATCH, dp(44))) }
        when {
            !b.whole -> body.addView(context.label(failed.ifEmpty { "Getting the message\u2026" }, 15f, Ui.INK2).apply { setPadding(dp(12), dp(12), dp(12), dp(12)); if (failed.isNotEmpty()) setOnClickListener { failed = ""; shown = null; fresh() } })
            b.html.isNotBlank() && host.webs -> { if (!pictures && Regex("(?i)(src|background)\\s*=\\s*[\"']?\\s*https?:|url\\(\\s*[\"']?https?:").containsMatchIn(b.html)) body.addView(context.label("Show pictures", 13.5f, Ui.BLUE, Ui.medium).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(12), 0); background = Ui.pressable(); setOnClickListener { pictures = true; draw(b) } }, lp(MATCH, dp(34))); body.addView(web(b.html), lp(MATCH, WRAP)) }
            else -> body.addView(context.label(b.text.ifBlank { Words.plain(b.html) }.trim().ifEmpty { "This message is empty" }, 15.5f, Ui.INK).apply { setPadding(dp(12), dp(6), dp(12), dp(16)); setLineSpacing(0f, 1.12f); setLinkTextColor(Ui.BLUE); setTextIsSelectable(true); if (Linkify.addLinks(this, Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES or Linkify.PHONE_NUMBERS)) movementMethod = LinkMovementMethod.getInstance() })
        }
    }
    /** The sender's own page. It can't run anything, and nothing is fetched until pictures are asked for, as that tells the sender you looked. */
    private fun web(html: String) = WebView(context).also { web = it }.apply {
        settings.apply { javaScriptEnabled = false; allowFileAccess = false; allowContentAccess = false; blockNetworkLoads = !pictures; setGeolocationEnabled(false); cacheMode = WebSettings.LOAD_NO_CACHE; useWideViewPort = true; loadWithOverviewMode = true; layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING; mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW; if (android.os.Build.VERSION.SDK_INT >= 33) isAlgorithmicDarkeningAllowed = Ui.dark }
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false); isVerticalScrollBarEnabled = false; setBackgroundColor(Ui.PAPER)
        val inline = Post.db.parts(mail.id).filter { it.cid.isNotEmpty() }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean { if (r.hasGesture()) host.link(r.url); return true }
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                val none = WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                return when (r.url.scheme) {
                    "cid" -> { val id = r.url.toString().removePrefix("cid:").let(android.net.Uri::decode); val p = inline.firstOrNull { it.cid == id && it.type.startsWith("image/") } ?: return none; wait(p)?.let { WebResourceResponse(p.type, null, it.inputStream()) } ?: none }
                    "https", "http" -> if (pictures && !r.isForMainFrame) null else none
                    "data", "about" -> null
                    else -> none
                }
            }
        }
        loadDataWithBaseURL("about:blank", "<meta name=viewport content='width=device-width'><style>body{margin:10px 12px;font:15.5px/1.4 sans-serif;word-wrap:break-word;${if (Ui.dark) "" else "color:#262626"}}img{max-width:100%;height:auto}a{color:#0092CC}pre{white-space:pre-wrap}blockquote{margin:0 0 0 6px;padding-left:8px;border-left:2px solid #0092CC}</style>$html", "text/html", "utf-8", null)
    }
    private fun wait(p: Part): File? { val f = Post.fileOf(p); if (f.exists()) return f; val l = java.util.concurrent.CountDownLatch(1); Post.work(mail.account, quiet = true) { try { if (!f.exists()) it.part(mail, p, f) } finally { l.countDown() } }; l.await(40, java.util.concurrent.TimeUnit.SECONDS); return f.takeIf { it.exists() } }
    private inner class FileRow(p: Part) : LinearLayout(context) {
        init {
            gravity = Gravity.CENTER_VERTICAL; background = Ui.pressable(Ui.BAND); setPadding(dp(12), 0, dp(12), 0)
            addView(ImageView(context).apply { setImageResource(ca.itsraiden.bramble.mail.R.drawable.m_clip); setColorFilter(Ui.INK2) }, lp(dp(20), dp(20))); addView(context.label(p.name, 14.5f, Ui.INK, lines = 1).apply { ellipsize = TextUtils.TruncateAt.MIDDLE }, lp(0, WRAP, 1f).apply { marginStart = dp(10) })
            val s = context.label(size(p.size.toLong()), 11.5f, Ui.INK3); addView(s, lp(WRAP, WRAP).apply { marginStart = dp(8) })
            fun get(f: (File) -> Unit) { s.text = "Getting it\u2026"; Post.file(mail, p) { x, _ -> s.text = if (x == null) "Try again" else size(x.length()); if (x != null) f(x) } }
            setOnClickListener { get { host.openFile(it, p) } }; setOnLongClickListener { buzz(); host.menu(p.name, listOf(MenuItem(R.drawable.i_open, "Open") { get { host.openFile(it, p) } }, MenuItem(R.drawable.i_folder, "Save to Downloads") { get { host.saveFile(it, p) } })); true }
        }
    }
    override fun key(e: KeyEvent): Boolean {
        val by = scroll.height * 8 / 10
        when (e.keyCode) {
            KeyEvent.KEYCODE_R -> host.answer(mail, false); KeyEvent.KEYCODE_L -> host.answer(mail, true); KeyEvent.KEYCODE_F -> host.forward(mail); KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DEL -> bin()
            KeyEvent.KEYCODE_U -> { Post.read(listOf(mail), false); host.goBack() }; KeyEvent.KEYCODE_N -> host.beside(mail, 1); KeyEvent.KEYCODE_P -> host.beside(mail, -1)
            KeyEvent.KEYCODE_T -> scroll.smoothScrollTo(0, 0); KeyEvent.KEYCODE_B -> scroll.fullScroll(FOCUS_DOWN); KeyEvent.KEYCODE_SPACE -> scroll.smoothScrollBy(0, if (e.isShiftPressed) -by else by)
            else -> return false
        }
        return true
    }
    override fun leaving() { web?.destroy(); web = null }
}

/** Writing one. It's kept as a draft whenever this page goes away. */
class WritePage(host: MailActivity, private var draft: Draft) : Page(host) {
    private val mail = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
    private val to = people(); private val cc = people(); private val bcc = people(); private val subject = host.box("Subject", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
    private val text = host.box("Message", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT, Int.MAX_VALUE).apply { gravity = Gravity.TOP; minimumHeight = dp(120) }
    private val from = host.label("", 14f, Ui.INK).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(12), 0); background = Ui.pressable() }
    private val ccRow = line("Cc", cc); private val bccRow = line("Bcc", bcc); private val files = col(host); private var done = false
    private val start: String
    private fun people() = MultiAutoCompleteTextView(host).apply {
        inputType = mail or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; textSize = 15.5f; typeface = Ui.regular; setTextColor(Ui.INK); background = null; setPadding(0, dp(8), dp(12), dp(8)); isSingleLine = true; threshold = 1; setTokenizer(MultiAutoCompleteTextView.CommaTokenizer()); imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_NEXT
        setAdapter(People(host)); setDropDownBackgroundDrawable(GradientDrawable().apply { setColor(Ui.BAND); setStroke(1, Ui.RULE) }); dropDownWidth = MATCH
    }
    private fun line(n: String, e: View) = row(host).apply { addView(context.label(n, 13.5f, Ui.INK3).apply { setPadding(dp(12), 0, 0, 0) }, lp(dp(42), WRAP)); addView(e, lp(0, dp(40), 1f)) }
    init {
        if (draft.account == 0L || Post.db.account(draft.account) == null) draft = draft.copy(account = Post.db.accounts().firstOrNull()?.id ?: 0)
        if (draft.id == 0L && draft.body.isBlank()) draft = draft.copy(body = Post.db.account(draft.account)?.let { Words.sign(it) }?.ifEmpty { null }?.let { "\n\n" + it.trimEnd() } ?: "")
        title.text = if (draft.replied > 0) "Reply" else if (draft.forward > 0) "Forward" else "New message"
        val many = Post.db.accounts().size > 1
        val all = ScrollView(host); page.addView(all.apply { clipToPadding = false; setPadding(0, 0, 0, dp(host.foot)); isFillViewport = true; addView(col(host).apply {
            if (many) { addView(from, lp(MATCH, dp(34))); addView(rule(), lp(MATCH, 1)); from.setOnClickListener { pickFrom() } }
            addView(line("To", to).apply { addView(context.icon(R.drawable.i_down, "Cc and Bcc", Ui.INK2, 11) { more(true) }, lp(dp(42), dp(40))) }); addView(rule(), lp(MATCH, 1)); addView(ccRow); addView(bccRow); addView(subject, lp(MATCH, dp(40))); addView(rule(), lp(MATCH, 1)); addView(files); addView(text, lp(MATCH, WRAP))
        }, fl(MATCH, WRAP)) }, fl(MATCH, MATCH))
        actions(ActionBar(host, host.icon(R.drawable.i_back, "Back", Ui.INK, 14) { host.goBack() }, host.action(ca.itsraiden.bramble.mail.R.drawable.m_clip, "Attach") { host.pick { l -> l.forEach(::attach) } }, R.drawable.i_send, "Send", host.action(R.drawable.i_trash, "Discard") { discard() }, null) { send() })
        to.setText(draft.to.ready()); cc.setText(draft.cc.ready()); bcc.setText(draft.bcc.ready()); subject.setText(draft.subject); text.setText(draft.body); text.setSelection(0); more(draft.cc.isNotBlank() || draft.bcc.isNotBlank()); who(); listFiles(); start = now().toString()
        post { if (draft.to.isBlank()) host.type(to) else if (draft.subject.isBlank()) host.type(subject) else { host.type(text); all.post { all.scrollTo(0, 0) } } }
    }
    private fun String.ready() = if (isBlank()) "" else trimEnd(' ', ',') + ", "
    private fun more(on: Boolean) { val v = if (on) VISIBLE else GONE; ccRow.visibility = v; bccRow.visibility = v }
    private fun who() { Post.db.account(draft.account)?.let { from.text = "From ${it.email}" } }
    private fun pickFrom() = host.menu("From", Post.db.accounts().map { a -> MenuItem(R.drawable.i_mail, a.email, a.id == draft.account) { draft = draft.copy(account = a.id); who() } })
    private fun now() = draft.copy(to = to.text.toString().trim().trimEnd(','), cc = cc.text.toString().trim().trimEnd(','), bcc = bcc.text.toString().trim().trimEnd(','), subject = subject.text.toString().trim(), body = text.text.toString())
    fun attach(u: android.net.Uri) = host.copyIn(u) { a -> if (done) return@copyIn; if (a != null) { draft = draft.copy(files = draft.files + a); listFiles() } }
    fun attach(a: Attached) { draft = draft.copy(files = draft.files + a); listFiles() }
    private fun listFiles() { files.removeAllViews(); draft.files.forEach { f -> files.addView(row(context).apply { setPadding(dp(12), 0, 0, 0); setBackgroundColor(Ui.BAND); addView(context.label(f.name, 14f, Ui.INK, lines = 1).apply { ellipsize = TextUtils.TruncateAt.MIDDLE }, lp(0, WRAP, 1f)); addView(context.label(size(f.size), 11.5f, Ui.INK3), lp(WRAP, WRAP).apply { marginStart = dp(8) }); addView(context.icon(R.drawable.i_close, "Take out ${f.name}", Ui.INK2, 10) { draft = draft.copy(files = draft.files - f); File(f.file).parentFile?.deleteRecursively(); listFiles() }, lp(dp(40), dp(38))) }, lp(MATCH, dp(38))) } }
    private fun send() {
        val d = now(); val all = Address.list(d.to) + Address.list(d.cc) + Address.list(d.bcc); val bad = all.firstOrNull { !Address.ok(it.mail) }
        if (all.isEmpty()) { host.toast("Who is it for?"); host.type(to); return }; if (bad != null) { host.toast("\u201C${bad.mail}\u201D isn't a whole address"); return }
        if (d.files.sumOf { it.size } > Post.MOST) { host.toast("Those files are too big to send together"); return }
        if (d.subject.isEmpty() && d.replied == 0L) host.ask("Send without a subject?", null, "Send") { go(d) } else go(d)
    }
    private fun go(d: Draft) { done = true; Post.send(d); host.toast("Sending\u2026"); host.goBack() }
    private fun discard() { fun x() { done = true; Post.throwAway(now()); host.goBack() }; if (draft.id == 0L && now().toString() == start) x() else host.ask("Discard this message?", null, "Discard") { x() } }
    /** Keeps it if there's anything new in it. */
    fun keep() { if (done) return; val d = now(); if (d.empty || draft.id == 0L && d.toString() == start) return; draft = Post.keep(d) }
    override fun leaving() { if (!done) { val d = now(); if (d.empty || draft.id == 0L && d.toString() == start) d.files.forEach { File(it.file).parentFile?.deleteRecursively() } else { keep(); host.toast("Kept in Drafts") } }; done = true }
}

/** Suggests people as you type: contacts first, then whoever has written. */
class People(private val c: Context) : BaseAdapter(), Filterable {
    private var l: List<Address> = emptyList()
    override fun getCount() = l.size
    override fun getItem(i: Int) = l[i].toString()
    override fun getItemId(i: Int) = i.toLong()
    override fun getView(i: Int, old: View?, p: ViewGroup): View = ((old as? LinearLayout) ?: col(c).apply { setPadding(dp(12), dp(6), dp(12), dp(6)); addView(c.label("", 15f, Ui.INK, lines = 1)); addView(c.label("", 12f, Ui.INK3, lines = 1)) }).apply { (getChildAt(0) as TextView).text = l[i].shown; (getChildAt(1) as TextView).text = l[i].mail }
    override fun getFilter() = object : Filter() {
        override fun performFiltering(s: CharSequence?) = FilterResults().apply { val r = if (s.isNullOrBlank()) emptyList() else find(c, s.trim().toString()); values = r; count = r.size }
        @Suppress("UNCHECKED_CAST") override fun publishResults(s: CharSequence?, r: FilterResults) { l = r.values as? List<Address> ?: emptyList(); notifyDataSetChanged() }
    }
    companion object {
        fun find(c: Context, s: String): List<Address> {
            val out = ArrayList<Address>()
            if (c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED) runCatching {
                c.contentResolver.query(android.net.Uri.withAppendedPath(android.provider.ContactsContract.CommonDataKinds.Email.CONTENT_FILTER_URI, android.net.Uri.encode(s)), arrayOf("display_name", "data1"), null, null, null)?.use { while (it.moveToNext() && out.size < 8) out += Address(it.getString(0).orEmpty().let { n -> if ('@' in n) "" else n }, it.getString(1) ?: continue) }
            }
            return (out + Post.db.wrote(s)).distinctBy { it.mail.lowercase() }.take(10)
        }
    }
}
