package ca.itsraiden.bramble.messenger

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.*
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/** BRM's screens, with the steps for linking a phone in front of them until one is, and Google's page behind. */
class MessengerActivity : Activity(), Link.Host {
    private lateinit var web: GeckoView; private lateinit var bar: Bar; private lateinit var trouble: View; private lateinit var busy: ProgressBar; private lateinit var steps: Steps
    private lateinit var chats: ChatsScreen; private lateinit var chat: ChatScreen; private lateinit var new: NewScreen
    private var picked: ((List<Uri>) -> Unit)? = null
    private var at = LIST; private var id = ""; private val drafts = HashMap<String, String>()
    /** The page is about to open a chat that wasn't picked here: from a notification, or someone new. */
    private var follow = false
    private var asking: AlertDialog? = null; private var asked: Question? = null

    /** The Titan counts its small screen as 524 dp across, which leaves everything tiny. Lay out as if it were 360. */
    override fun attachBaseContext(c: Context) {
        val m = c.resources.displayMetrics; val k = c.resources.configuration; val w = k.screenWidthDp * m.density; val h = k.screenHeightDp * m.density
        if (k.screenWidthDp <= 400 || h >= w * 1.25f || w >= h * 1.25f || w > 1100) return super.attachBaseContext(c)
        val d = w / 360f
        super.attachBaseContext(c.createConfigurationContext(Configuration().apply { densityDpi = (d * 160).toInt(); screenWidthDp = 360; screenHeightDp = (h / d).toInt(); smallestScreenWidthDp = minOf(360, screenHeightDp) }))
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        web = GeckoView(this); steps = Steps(this) { Link.signing = true; if (Link.screen.name != "signin") Link.signIn() else Link.job("signin") }; trouble = trouble()
        chats = ChatsScreen(this, ::open) { Link.job("more") }
        chat = ChatScreen(this, { Link.job("older") }, ::send, { Link.job("unfile") }, ::act) { g -> Link.forget(g); Link.send(id, g.text, g.files) }
        new = NewScreen(this, { t -> Link.job("find") { put("text", t) } }, { i -> follow = true; Link.job("pick") { put("row", i) } }, { Link.job("group") }, { n -> follow = true; Link.job("next") { put("name", n) } })
        bar = Bar(this, ::goBack, ::attach, ::send, { go(NEW) }, ::menu)
        busy = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { isIndeterminate = true; visibility = View.GONE }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK); clipChildren = false
            addView(FrameLayout(context).apply {
                setBackgroundColor(Color.WHITE)
                val fill = FrameLayout.LayoutParams(-1, -1); for (v in listOf(web, chats, chat, new, steps, trouble)) addView(v, fill)
                addView(busy, FrameLayout.LayoutParams(-1, dp(14), Gravity.TOP))
            }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(bar, LinearLayout.LayoutParams(-1, dp(48)))
        }
        root.setOnApplyWindowInsetsListener { v, i -> val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout()); v.setPadding(b.left, b.top, b.right, b.bottom); WindowInsets.CONSUMED }
        setContentView(root)
        onBackInvokedDispatcherCompat()
        Link.channels(this)
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != 0) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        s?.let { at = it.getString("at", LIST).let { a -> if (a == NEW) LIST else a }; id = it.getString("id", "") }
        chat.box.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, n: Int) {}
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, n: Int) {}
            override fun afterTextChanged(t: android.text.Editable) { if (at == CHAT && Link.show(this@MessengerActivity) == Link.Show.OURS) bar.show(CHAT, t.isNotBlank() || (Link.talk(id)?.files ?: 0) > 0) }
        })
        Link.start(this); intent?.let(::tapped); changed(Link.screen)
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putString("at", at); o.putString("id", id) }
    private fun onBackInvokedDispatcherCompat() { if (android.os.Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { goBack() } }
    @Deprecated("") override fun onBackPressed() = goBack()
    private fun goBack() {
        when (Link.show(this)) {
            Link.Show.PAGE -> if (Link.peek) { Link.peek = false; if (at == LIST) Link.job("list") else if (at == CHAT) Link.job("open") { put("id", id) } } else if (Link.signing && Link.screen.name == "signin") Link.signing = false else if (!Link.back()) moveTaskToBack(true)
            Link.Show.STEPS -> moveTaskToBack(true)
            Link.Show.OURS -> if (at != LIST) go(LIST) else if (!chats.clear()) moveTaskToBack(true)
        }
    }

    // ---- getting around
    private fun open(c: Chat) { id = c.id; go(CHAT); Link.job("open") { put("id", c.id) } }
    private fun go(to: String) {
        if (at == CHAT) { drafts[draftOf] = chat.box.text.toString(); chat.box.setText("") }
        val was = at; at = to; follow = false
        when (to) { LIST -> if (was != LIST) Link.job("list"); NEW -> { new.clear(); Link.job("new") } }
        if (to == CHAT) { draftOf = id; chat.box.setText(drafts[id].orEmpty()); chat.box.setSelection(chat.box.text.length) }
        changed(Link.screen)
        when (to) { CHAT -> { chat.box.requestFocus(); chat.end() }; NEW -> new.box.requestFocus(); else -> { currentFocus?.clearFocus(); getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(chats.windowToken, 0) } }
    }
    private var draftOf = ""
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN && at == LIST && Link.show(this) == Link.Show.OURS && chats.key(e)) return true
        return super.dispatchKeyEvent(e)
    }
    private fun send() {
        val t = chat.box.text.toString().trim(); val n = Link.talk(id)?.files ?: 0
        if (t.isEmpty() && n == 0) return
        chat.box.setText(""); drafts.remove(id); Link.send(id, t, n); chat.end()
    }
    private fun attach() { val to = id; pickFiles(true, arrayOf("*/*")) { if (it.isNotEmpty()) Link.attach(to, it) } }
    private fun menu() {
        val page = getString(R.string.page); val all = ArrayList<Pair<String, () -> Unit>>()
        if (at == CHAT) all += getString(R.string.options) to { Link.peek = true; Link.job("menu") }
        all += page to { Link.peek = true }; all += getString(R.string.refresh) to { Link.reload() }
        choose(null, all)
    }
    private fun choose(t: String?, all: List<Pair<String, () -> Unit>>) = AlertDialog.Builder(this).setTitle(t).setItems(all.map { it.first }.toTypedArray()) { _, i -> all[i].second() }.show().let { }
    /** A message was tapped, or held. */
    private fun act(m: Message, p: Part?, held: Boolean) {
        if (!held) when {
            p == null -> Link.job("resend") { put("id", m.id) }
            p.kind == "picture" -> picture(p.pic)
            else -> Link.peek = true
        } else {
            val all = ArrayList<Pair<String, () -> Unit>>()
            if (m.text.isNotEmpty()) all += getString(R.string.copy) to { getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.app), m.text)) }
            m.parts.firstOrNull { it.kind == "picture" }?.let { all += getString(R.string.save_picture) to { Pictures.whole(it.pic) { b, t -> if (b != null) Link.keep(b, t) } } }
            if (m.state == "failed") all += getString(R.string.retry) to { Link.job("resend") { put("id", m.id) } }
            all += getString(R.string.page) to { Link.peek = true }
            choose(null, all)
        }
    }
    private fun picture(pic: String) {
        val d = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen); val v = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; setOnClickListener { d.dismiss() } }
        var all: ByteArray? = null; var type = ""
        Pictures.get(pic, Pictures.SHOT) { if (all == null) v.setImageBitmap(it) }
        Pictures.whole(pic) { b, t -> if (b != null) { all = b; type = t; val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o); o.inJustDecodeBounds = false; o.inSampleSize = maxOf(1, maxOf(o.outWidth, o.outHeight) / 2048); BitmapFactory.decodeByteArray(b, 0, b.size, o)?.let(v::setImageBitmap) } }
        d.setContentView(FrameLayout(this).apply { addView(v, FrameLayout.LayoutParams(-1, -1)); addView(button(R.string.save_picture) { all?.let { Link.keep(it, type) } }, FrameLayout.LayoutParams(dp(150), dp(38), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(10) }) }); d.show()
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); tapped(i) }
    private fun tapped(i: Intent) { if (i.action == "open") i.getStringExtra("tag")?.let { follow = true; Link.opened(it) } }
    override fun onStart() { super.onStart(); Link.host = this; Link.session?.let(::attach); Link.visible(true); changed(Link.screen); said("question") }
    override fun onStop() { Link.visible(false); if (Link.host === this) Link.host = null; if (web.session != null) web.releaseSession(); super.onStop() }

    override fun attach(s: GeckoSession) { if (web.session !== s) { if (web.session != null) web.releaseSession(); web.setSession(s) } }
    private var first = true
    override fun changed(s: Screen) {
        val show = Link.show(this); val ours = show == Link.Show.OURS; val note = if (s.linked) "" else getString(if (offline) R.string.no_network else R.string.status_wait)
        fun View.on(b: Boolean) { visibility = if (b) View.VISIBLE else View.GONE }
        chats.on(ours && at == LIST); chat.on(ours && at == CHAT); new.on(ours && at == NEW); steps.on(show == Link.Show.STEPS); trouble.on(offline && show != Link.Show.OURS); steps.lost(Link.lostWhy)
        if (!ours) busy.on(loading && show == Link.Show.PAGE) else busy.on(false)
        chats.show(Link.chats, note); if (at == CHAT) draw(note); if (at == NEW) new.show(Link.people)
        bar.show(if (ours) at else if (Link.peek) PAGE else "", chat.box.text.isNotBlank() || (Link.talk(id)?.files ?: 0) > 0)
        // The link came up with a chat already on screen: have the page open the same one.
        if (s.linked && first) { first = false; if (at == CHAT && !follow) Link.job("open") { put("id", id) } }
    }
    private fun draw(note: String) {
        val t = Link.talk(id) ?: Talk(id, Link.chats?.firstOrNull { it.id == id }?.name.orEmpty(), ready = true)
        chat.show(t, Link.going(id), note.ifEmpty { if (Link.talk(id) == null) getString(R.string.getting) else "" }); chat.files(t.files)
    }
    override fun said(what: String) {
        when (what) {
            "screen" -> return
            "chat" -> if (follow && Link.open.isNotEmpty()) { follow = false; id = Link.open; go(CHAT) }
            "question" -> ask(Link.question)
        }
        changed(Link.screen)
    }
    /** The page has a question of its own, like which window to use. */
    private fun ask(q: Question?) {
        if (q == asked) return
        asked = q; asking?.setOnDismissListener(null); asking?.dismiss(); asking = null
        if (q == null || Link.show(this) == Link.Show.PAGE) return
        var yes = false
        asking = AlertDialog.Builder(this).setTitle(q.title.ifEmpty { null }).setMessage(q.text).apply { if (q.yes.isNotEmpty()) setPositiveButton(q.yes) { _, _ -> yes = true }; if (q.no.isNotEmpty()) setNegativeButton(q.no, null) }
            .setOnDismissListener { Link.job("answer") { put("yes", yes || q.no.isEmpty()) } }.show()
    }
    private var loading = false; private var offline = false
    override fun loading(on: Boolean) { loading = on; changed(Link.screen) }
    override fun failed(on: Boolean) { offline = on; changed(Link.screen) }

    override fun pickFiles(many: Boolean, types: Array<String>, done: (List<Uri>) -> Unit) {
        picked?.invoke(emptyList()); picked = done
        val t = types.filter { '/' in it }
        try { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(t.singleOrNull() ?: "*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many).apply { if (t.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, t.toTypedArray()) }, 2) }
        catch (_: Exception) { picked = null; done(emptyList()) }
    }
    @Deprecated("") override fun onActivityResult(r: Int, code: Int, d: Intent?) {
        if (r != 2) return super.onActivityResult(r, code, d)
        val f = picked ?: return; picked = null
        f(if (code != RESULT_OK || d == null) emptyList() else d.clipData?.let { c -> List(c.itemCount) { c.getItemAt(it).uri } } ?: listOfNotNull(d.data))
    }
    override fun ask(title: String?, text: String?, done: (Boolean) -> Unit) {
        var yes = false
        AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton(android.R.string.ok) { _, _ -> yes = true }.setNegativeButton(android.R.string.cancel, null).setOnDismissListener { done(yes) }.show()
    }

    private fun trouble() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.WHITE); isClickable = true; visibility = View.GONE
        addView(context.text(R.string.no_network, 20f)); addView(context.button(R.string.retry) { failed(false); Link.reload() }, LinearLayout.LayoutParams(dp(160), dp(44)).apply { topMargin = dp(16) })
    }

    companion object {
        const val LIST = "list"; const val CHAT = "chat"; const val NEW = "new"; const val PAGE = "page"
        const val BLUE = 0xFF0092CC.toInt(); const val DEEP = 0xFF087099.toInt(); const val INK = 0xFF262626.toInt(); const val DIM = 0xFF5C5C5C.toInt(); const val BAND = 0xFFEFEFEF.toInt()
        fun pressed(up: Int, down: Int) = StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(down)); addState(intArrayOf(), ColorDrawable(up)) }
    }
}

fun View.dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
fun Context.dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()

class TitleBar(private val d: Float) : Drawable() {
    private val p = Paint()
    override fun draw(c: Canvas) { val b = bounds; p.color = MessengerActivity.BAND; c.drawRect(b, p); p.color = MessengerActivity.BLUE; c.drawRect(b.left.toFloat(), b.bottom - 2 * d, b.right.toFloat(), b.bottom.toFloat(), p) }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = PixelFormat.OPAQUE
}

/** Light, with the slanted blue line by Back. */
class Bar(c: Context, goBack: () -> Unit, attach: () -> Unit, sendIt: () -> Unit, start: () -> Unit, menu: () -> Unit) : FrameLayout(c) {
    private val back = icon(R.drawable.ic_back, "Back") { goBack() }
    private val slant = object : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MessengerActivity.BLUE; strokeWidth = dp(2).toFloat() }
        override fun onDraw(k: Canvas) = k.drawLine(width - dp(2).toFloat(), 0f, dp(2).toFloat(), height.toFloat(), p)
    }
    private val people = action(R.drawable.ic_clip, "Attach") { attach() }
    private val send = action(R.drawable.ic_send, "Send") { sendIt() }
    private val new = icon(R.drawable.ic_new, "New chat") { start() }.apply {
        setColorFilter(Color.WHITE); elevation = dp(2).toFloat(); translationY = -dp(14).toFloat()
        background = StateListDrawable().apply { for ((on, c) in listOf(true to MessengerActivity.DEEP, false to MessengerActivity.BLUE)) addState(if (on) intArrayOf(android.R.attr.state_pressed) else intArrayOf(), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c) }) }
    }
    private val more = icon(R.drawable.ic_more, "More") { menu() }
    init {
        setBackgroundColor(MessengerActivity.BAND); visibility = GONE; clipChildren = false
        addView(back, LayoutParams(dp(50), -1)); addView(slant, LayoutParams(dp(14), -1).apply { leftMargin = dp(50) })
        addView(people, LayoutParams(dp(80), -1, Gravity.CENTER_HORIZONTAL).apply { rightMargin = dp(30) }); addView(send, LayoutParams(dp(80), -1, Gravity.CENTER_HORIZONTAL).apply { leftMargin = dp(52) })
        addView(new, LayoutParams(dp(48), dp(48), Gravity.CENTER_HORIZONTAL)); addView(more, LayoutParams(dp(48), -1, Gravity.END))
    }
    fun show(at: String, canSend: Boolean) {
        fun View.on(b: Boolean) { visibility = if (b) VISIBLE else GONE }
        this.on(at.isNotEmpty()); val chat = at == MessengerActivity.CHAT; val list = at == MessengerActivity.LIST
        back.on(!list); slant.on(!list); people.on(chat); send.on(chat); new.on(list); more.on(chat || list)
        send.isEnabled = canSend; send.alpha = if (canSend) 1f else .4f
    }
    private fun icon(r: Int, d: String, run: () -> Unit) = ImageView(context).apply {
        setImageResource(r); setColorFilter(MessengerActivity.INK); contentDescription = d; scaleType = ImageView.ScaleType.CENTER
        background = MessengerActivity.pressed(0, 0xFFB9DCEA.toInt()); setOnClickListener { run() }
    }
    private fun action(r: Int, t: String, run: () -> Unit) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; contentDescription = t; background = MessengerActivity.pressed(0, 0xFFB9DCEA.toInt()); setOnClickListener { if (isEnabled) run() }
        addView(ImageView(context).apply { setImageResource(r); setColorFilter(MessengerActivity.INK) }, LinearLayout.LayoutParams(dp(24), dp(24)))
        addView(TextView(context).apply { text = t; textSize = 11f; gravity = Gravity.CENTER; setTextColor(MessengerActivity.INK) })
    }
}

/** How to link a phone, before handing over to Google's own sign-in. */
class Steps(c: Context, go: () -> Unit) : LinearLayout(c) {
    private val gone = context.text(R.string.lost, 13.5f, true, 0xFFC0392B.toInt()).apply { visibility = GONE; setPadding(0, 0, 0, dp(6)) }
    fun lost(why: String?) { gone.visibility = if (why == null) GONE else VISIBLE; gone.text = context.getString(R.string.lost) + if (why.isNullOrEmpty()) "" else " ($why)" }
    init {
        orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE); isClickable = true
        addView(context.text(R.string.link_title, 18f, true).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(10), dp(2)); background = TitleBar(resources.displayMetrics.density) }, LinearLayout.LayoutParams(-1, dp(40)))
        addView(ScrollView(context).apply { addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(12)); addView(gone)
            listOf(R.string.link_1, R.string.link_2, R.string.link_3).forEachIndexed { n, t -> addView(LinearLayout(context).apply {
                setPadding(0, dp(5), 0, dp(5)); isBaselineAligned = false
                addView(TextView(context).apply { text = "${n + 1}"; textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; typeface = Typeface.create(Typeface.SANS_SERIF, 600, false); background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(BLUE) } }, LinearLayout.LayoutParams(dp(24), dp(24)))
                addView(context.text(t, 14.5f).apply { setPadding(dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
            }) }
            addView(context.button(R.string.link_go, go), LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8) })
            addView(context.text(R.string.app_long, 12.5f, true, DIM).apply { setPadding(0, dp(12), 0, 0) })
            addView(context.text(R.string.link_note, 12.5f, color = DIM).apply { setPadding(0, dp(2), 0, 0) })
        }) }, LinearLayout.LayoutParams(-1, 0, 1f))
    }
}

private const val INK = MessengerActivity.INK; private const val DIM = MessengerActivity.DIM; private const val BLUE = MessengerActivity.BLUE
fun Context.text(res: Int, size: Float, bold: Boolean = false, color: Int = INK) = TextView(this).apply { setText(res); textSize = size; setTextColor(color); if (bold) typeface = Typeface.create(Typeface.SANS_SERIF, 600, false) }
fun Context.button(res: Int, run: () -> Unit) = text(res, 16f, true, Color.WHITE).apply {
    gravity = Gravity.CENTER; background = MessengerActivity.pressed(BLUE, MessengerActivity.DEEP); setOnClickListener { run() }
}
