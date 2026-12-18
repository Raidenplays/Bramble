package ca.itsraiden.bramble.messenger

import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.text.InputType
import android.text.TextUtils
import android.text.util.Linkify
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*

private const val INK = MessengerActivity.INK; private const val DIM = MessengerActivity.DIM; private const val BLUE = MessengerActivity.BLUE; private const val LINE = 0xFFDCDCDC.toInt()
private const val DEEP = MessengerActivity.DEEP; private const val SKY = 0xFFC8DDE3.toInt(); private const val TINT = 0xFFCCE0E5.toInt()
private val BOLD: Typeface = Typeface.create(Typeface.SANS_SERIF, 600, false)

/** A view that only changes what it has to, so scrolling stays smooth. */
private abstract class Rows<T> : BaseAdapter() {
    var list: List<T> = emptyList(); set(v) { if (field != v) { field = v; notifyDataSetChanged() } }
    override fun getCount() = list.size
    override fun getItem(i: Int) = list[i]
    override fun getItemId(i: Int) = i.toLong()
}

/** Someone's picture, square like BlackBerry's, with their first letter until it arrives. */
class Face(c: Context) : View(c) {
    private var shot: Bitmap? = null; private var name = ""; private var pic = ""
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = BOLD }
    fun show(id: String, who: String) {
        name = who; if (id != pic || shot == null) { pic = id; shot = null; if (id.isNotEmpty()) Pictures.get(id, Pictures.FACE) { if (pic == id) { shot = it; invalidate() } } }
        invalidate()
    }
    override fun onDraw(c: Canvas) {
        shot?.let { c.drawBitmap(it, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), p); return }
        p.color = COLOURS[Math.floorMod(name.hashCode(), COLOURS.size)]; c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        p.color = Color.WHITE; p.textSize = height * .5f; c.drawText(name.trim().firstOrNull { it.isLetter() }?.uppercase() ?: "#", width / 2f, height / 2f - (p.ascent() + p.descent()) / 2, p)
    }
    companion object { private val COLOURS = intArrayOf(0xFF4C7FA6.toInt(), 0xFF6B8E4E.toInt(), 0xFFB0644B.toInt(), 0xFF7A68A6.toInt(), 0xFF3E8E8C.toInt(), 0xFFA65C7A.toInt(), 0xFF8A7446.toInt()) }
}

/** Light, with a blue rule underneath, and a word on the right about the link when there's something to say. */
class Title(c: Context) : LinearLayout(c) {
    private val name = context.words("", 17f, true).apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.END }
    private val note = context.words("", 12.5f, color = DIM).apply { isSingleLine = true }
    init { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(10), dp(2)); background = TitleBar(resources.displayMetrics.density); addView(name, LayoutParams(0, -2, 1f)); addView(note) }
    fun show(t: String, n: String = "") { name.text = t; note.text = n }
}

fun Context.words(t: CharSequence, size: Float, bold: Boolean = false, color: Int = INK) = TextView(this).apply { text = t; textSize = size; setTextColor(color); if (bold) typeface = BOLD }
private fun ListView.plain() = apply { divider = ColorDrawable(LINE); dividerHeight = 1; selector = ColorDrawable(0); cacheColorHint = 0; overScrollMode = View.OVER_SCROLL_NEVER; isVerticalScrollBarEnabled = true }

/** Every chat, newest first. Typing on the keys narrows it down. */
class ChatsScreen(c: Context, private val open: (Chat) -> Unit, more: () -> Unit) : LinearLayout(c) {
    private val title = Title(c); private var all: List<Chat> = emptyList(); private var note = ""; private var typed = ""
    private val empty = c.words("", 15f, color = DIM).apply { gravity = Gravity.CENTER; setPadding(dp(20), 0, dp(20), 0) }
    private val rows = object : Rows<Chat>() { override fun getView(i: Int, old: View?, p: ViewGroup) = ((old as? Row) ?: Row(context)).also { it.show(list[i]) } }
    val list = ListView(c).plain().apply {
        adapter = rows; setOnItemClickListener { _, _, i, _ -> rows.list.getOrNull(i)?.let(open) }; clipToPadding = false; setPadding(0, 0, 0, dp(22))
        setOnScrollListener(object : AbsListView.OnScrollListener {
            private var at = 0
            override fun onScrollStateChanged(v: AbsListView, s: Int) {}
            override fun onScroll(v: AbsListView, first: Int, n: Int, total: Int) { if (total > n && first + n >= total - 2 && typed.isEmpty()) { if (at != total) { at = total; more() } } }
        })
    }
    init {
        orientation = VERTICAL; setBackgroundColor(Color.WHITE); isClickable = true
        addView(title, LayoutParams(-1, dp(40))); addView(FrameLayout(c).apply { addView(list, FrameLayout.LayoutParams(-1, -1)); addView(empty, FrameLayout.LayoutParams(-1, -1)) }, LayoutParams(-1, 0, 1f)); list.emptyView = empty
    }
    fun show(l: List<Chat>?, n: String) { all = l ?: emptyList(); note = n; empty.setText(if (l == null) R.string.getting else if (typed.isEmpty()) R.string.no_chats else R.string.no_match); fill() }
    private fun fill() { title.show(if (typed.isEmpty()) context.getString(R.string.chats) else typed, note); rows.list = if (typed.isEmpty()) all else all.filter { c -> c.name.contains(typed, true) || c.last.contains(typed, true) } }
    fun type(s: String) { typed = s; empty.setText(R.string.no_match); fill() }
    fun key(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_DEL && typed.isNotEmpty()) { type(typed.dropLast(1)); return true }
        val c = e.unicodeChar; if (c <= 32 && (c != 32 || typed.isEmpty()) || e.isCtrlPressed) return false
        type(typed + String(Character.toChars(c))); return true
    }
    fun clear(): Boolean { if (typed.isEmpty()) return false; type(""); return true }

    private class Row(c: Context) : LinearLayout(c) {
        val face = Face(c); val name = c.words("", 16f).one(); val last = c.words("", 13.5f, color = DIM).one(); val time = c.words("", 12f, color = DIM); val dot = View(c)
        init {
            gravity = Gravity.CENTER_VERTICAL; background = MessengerActivity.pressed(Color.WHITE, TINT); minimumHeight = dp(56)
            addView(dot, LayoutParams(dp(5), -1)); addView(face, LayoutParams(dp(42), dp(42)).apply { leftMargin = dp(6); topMargin = dp(7); bottomMargin = dp(7) })
            addView(LinearLayout(c).apply { orientation = VERTICAL; addView(name); addView(last) }, LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
            addView(time, LayoutParams(-2, -1).apply { leftMargin = dp(8); rightMargin = dp(10); topMargin = dp(10) })
        }
        fun show(t: Chat) {
            face.show(t.face, t.name); name.text = t.name; last.text = t.last; time.text = if (t.muted) "${t.time}\n${context.getString(R.string.muted)}" else t.time; time.gravity = Gravity.END
            name.typeface = if (t.unread) BOLD else Typeface.SANS_SERIF; last.setTextColor(if (t.unread) INK else DIM); time.setTextColor(if (t.unread) BLUE else DIM); dot.setBackgroundColor(if (t.unread) BLUE else 0)
        }
        private fun TextView.one() = apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.END }
    }
}

/** What's being sent, shown until the page has it. */
data class Going(val n: Int, val text: String, val files: Int, val failed: Boolean = false)

/** One conversation on cards, the way BlackBerry's messenger had them: yours to the left with a grey rule, theirs to the right with a blue one. */
class ChatScreen(c: Context, private val older: () -> Unit, private val send: () -> Unit, private val drop: () -> Unit, private val act: (Message, Part?, Boolean) -> Unit, private val again: (Going) -> Unit) : LinearLayout(c) {
    var talk = Talk(""); private set
    private val title = Title(c); private var going: List<Going> = emptyList(); private var asked = ""
    private val typing = c.words("", 12.5f, color = DIM).apply { setPadding(dp(12), dp(3), dp(12), dp(3)); setBackgroundColor(SKY); visibility = GONE }
    private val rows = object : Rows<Any>() {
        override fun getViewTypeCount() = 2
        override fun getItemViewType(i: Int) = if ((list[i] as? Message)?.line == true) 1 else 0
        override fun getView(i: Int, old: View?, p: ViewGroup): View = when (val m = list[i]) {
            is Message -> if (m.line) ((old as? TextView) ?: context.words("", 12.5f, color = DIM).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(6), dp(24), dp(6)) }).apply { text = m.text }
                else ((old as? Card) ?: Card(context, act)).apply { show(m, talk.title) }
            else -> ((old as? Card) ?: Card(context, act)).apply { show(m as Going, again) }
        }
    }
    val list = ListView(c).plain().apply {
        divider = null; dividerHeight = 0; setBackgroundColor(SKY); adapter = rows; transcriptMode = ListView.TRANSCRIPT_MODE_NORMAL; isStackFromBottom = true; clipToPadding = false; setPadding(0, dp(4), 0, dp(4))
        setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(v: AbsListView, s: Int) { if (s != AbsListView.OnScrollListener.SCROLL_STATE_FLING) reach() }
            override fun onScroll(v: AbsListView, first: Int, n: Int, total: Int) {}
        })
    }
    private fun reach() { val k = talk.messages.firstOrNull()?.id ?: return; if (list.firstVisiblePosition == 0 && asked != k) { asked = k; older() } }
    val box = EditText(c).apply {
        background = null; textSize = 16f; setTextColor(INK); setHintTextColor(0xFF8A8A8A.toInt()); maxLines = 4; setPadding(dp(10), dp(8), dp(6), dp(8))
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        // The keyboard's Enter sends. With Shift it starts a new line.
        setOnKeyListener { _, k, e -> if (k == KeyEvent.KEYCODE_ENTER && !e.isShiftPressed && !e.isAltPressed) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) send(); true } else false }
    }
    private val files = c.words("", 13f, true, Color.WHITE).apply { setPadding(dp(8), dp(3), dp(8), dp(3)); background = MessengerActivity.pressed(BLUE, DEEP); visibility = GONE; setOnClickListener { drop() } }
    private val write = LinearLayout(c).apply {
        gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(0xFFF5F5F5.toInt())
        addView(files, LayoutParams(-2, -2).apply { leftMargin = dp(10) }); addView(box, LayoutParams(0, -2, 1f))
    }
    private val closed = c.words("", 13f, color = DIM).apply { setPadding(dp(12), dp(10), dp(12), dp(10)); setBackgroundColor(0xFFF5F5F5.toInt()); gravity = Gravity.CENTER; visibility = GONE }
    init {
        orientation = VERTICAL; setBackgroundColor(SKY); isClickable = true
        addView(title, LayoutParams(-1, dp(40))); addView(list, LayoutParams(-1, 0, 1f)); addView(typing, LayoutParams(-1, -2)); addView(write, LayoutParams(-1, -2)); addView(closed, LayoutParams(-1, -2)); addView(View(c).apply { setBackgroundColor(0xFFBFC6C8.toInt()) }, LayoutParams(-1, dp(2)))
    }
    fun show(t: Talk, out: List<Going>, note: String) {
        val was = talk; val same = was.id == t.id
        // Older messages come in on top, so hold on to the one being looked at.
        val grew = same && was.messages.isNotEmpty() && t.messages.size > was.messages.size && t.messages.lastOrNull()?.id == was.messages.lastOrNull()?.id
        val first = list.firstVisiblePosition; val top = list.getChildAt(0)?.top ?: 0; val seen = was.messages.getOrNull(first)?.id
        talk = t; going = out; if (!same) asked = ""
        title.show(t.title, note); rows.list = t.messages + going
        if (grew) { val at = t.messages.indexOfFirst { it.id == seen }; if (at > 0) list.setSelectionFromTop(at, top) } else if (!same || going.isNotEmpty() && was.messages.size != t.messages.size) end()
        typing.visibility = if (t.typing) VISIBLE else GONE; typing.text = context.getString(R.string.typing, t.title)
        closed.visibility = if (t.closed.isEmpty()) GONE else VISIBLE; closed.text = t.closed; write.visibility = if (t.closed.isEmpty()) VISIBLE else GONE
        box.hint = t.hint.ifEmpty { context.getString(R.string.write) }
    }
    fun files(n: Int) { files.visibility = if (n > 0) VISIBLE else GONE; files.text = resources.getQuantityString(R.plurals.files, n, n) + "  \u00d7" }
    /** Again once new cards have been laid out, as the list holds its place when they arrive. */
    fun end() { list.setSelection(rows.count - 1); later.post { list.setSelection(rows.count - 1) } }
    private val later = android.os.Handler(android.os.Looper.getMainLooper())

    private class Card(c: Context, private val act: (Message, Part?, Boolean) -> Unit) : FrameLayout(c) {
        private val rule = Paint(); private var mine = false
        private val body = LinearLayout(c).apply { orientation = VERTICAL }; private val who = c.words("", 14f, true).apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.END }
        private val time = c.words("", 11f, color = DIM); private val face = Face(c); private val mark = Mark(c)
        private val card = object : LinearLayout(c) { override fun dispatchDraw(k: Canvas) { super.dispatchDraw(k); k.drawRect(0f, height - dp(2f), width.toFloat(), height.toFloat(), rule) } }
        init {
            card.orientation = LinearLayout.VERTICAL; card.setBackgroundColor(Color.WHITE); card.setPadding(dp(10), dp(4), dp(8), dp(8))
            card.addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; addView(who, LinearLayout.LayoutParams(0, -2, 1f)); addView(time, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(6) }); addView(face, LinearLayout.LayoutParams(dp(24), dp(24)).apply { leftMargin = dp(6) }) }, LinearLayout.LayoutParams(-1, dp(26)))
            card.addView(LinearLayout(c).apply { addView(mark, LinearLayout.LayoutParams(dp(14), dp(14)).apply { topMargin = dp(3); rightMargin = dp(5) }); addView(body, LinearLayout.LayoutParams(0, -2, 1f)) })
            addView(card, LayoutParams(-1, -2))
        }
        private fun side(m: Boolean) { mine = m; rule.color = if (m) 0xFF8F9496.toInt() else 0xFF0A78AB.toInt(); (card.layoutParams as LayoutParams).apply { setMargins(dp(if (m) 8 else 34), dp(4), dp(if (m) 34 else 8), dp(4)) }; card.requestLayout(); face.visibility = if (m) GONE else VISIBLE }
        fun show(m: Message, title: String) {
            side(m.mine); who.text = if (m.mine) context.getString(R.string.me) else m.who.ifEmpty { title }; face.show(m.face, m.who.ifEmpty { title }); time.text = if (m.edited) context.getString(R.string.edited, m.time) else m.time; mark.state = if (m.mine) m.state else "in"
            body.removeAllViews()
            if (m.quote.isNotEmpty()) body.addView(context.words(m.quote, 13f, color = DIM).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(8), dp(2), dp(4), dp(2)); background = LayerDrawable(arrayOf(ColorDrawable(0xFFF2F2F2.toInt()), GradientDrawable().apply { setColor(BLUE) })).apply { setLayerWidth(1, dp(2)); setLayerGravity(1, Gravity.START or Gravity.FILL_VERTICAL) } }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
            for (p in m.parts) body.addView(when (p.kind) {
                "text" -> words(p.text, m, p)
                "picture" -> Shot(context).apply { show(p.pic); setOnClickListener { act(m, p, false) }; setOnLongClickListener { act(m, p, true); true } }
                else -> context.words(label(p), 14f, true, BLUE).apply { setPadding(0, dp(6), 0, dp(6)); setOnClickListener { act(m, p, false) } }
            }, LinearLayout.LayoutParams(-1, -2))
            for (p in m.parts) if (p.note.isNotEmpty()) body.addView(context.words(p.note, 12.5f, color = DIM).apply { maxLines = 3; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(6), dp(4), dp(6), dp(4)); setBackgroundColor(0xFFF2F2F2.toInt()) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
            if (m.likes.isNotEmpty()) body.addView(context.words(m.likes, 14f).apply { setPadding(0, dp(4), 0, 0) })
            if (m.state == "failed") body.addView(context.words(context.getString(R.string.failed), 12.5f, true, 0xFFC0392B.toInt()).apply { setPadding(0, dp(4), 0, 0); setOnClickListener { act(m, null, false) } })
            setOnLongClickListener { act(m, m.parts.firstOrNull(), true); true }
        }
        fun show(g: Going, again: (Going) -> Unit) {
            side(true); who.setText(R.string.me); time.text = ""; mark.state = if (g.failed) "failed" else "sending"; body.removeAllViews(); setOnLongClickListener(null)
            if (g.text.isNotEmpty()) body.addView(context.words(g.text, 15f, color = DIM))
            if (g.files > 0) body.addView(context.words(resources.getQuantityString(R.plurals.files, g.files, g.files), 13f, color = DIM))
            if (g.failed) body.addView(context.words(context.getString(R.string.failed), 12.5f, true, 0xFFC0392B.toInt()).apply { setPadding(0, dp(4), 0, 0); setOnClickListener { again(g) } })
        }
        private fun label(p: Part) = context.getString(when (p.kind) { "video" -> R.string.a_video; "audio" -> R.string.a_voice; "contact" -> R.string.a_contact; "file" -> R.string.a_file; else -> R.string.a_card }) + if (p.text.isEmpty()) "" else "  ${p.text}"
        private fun words(t: String, m: Message, p: Part) = context.words(t, if (t.length <= 12 && t.isNotEmpty() && t.none { it.code < 0x2000 }) 28f else 15f).apply {
            setLinkTextColor(BLUE); autoLinkMask = 0; if (Linkify.addLinks(this, Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES or Linkify.PHONE_NUMBERS)) movementMethod = android.text.method.LinkMovementMethod.getInstance()
            setOnLongClickListener { act(m, p, true); true }
        }
        private fun dp(v: Float) = v * resources.displayMetrics.density
    }
    /** D for delivered, R for read, as on a BlackBerry. */
    class Mark(c: Context) : View(c) {
        var state = ""; set(v) { field = v; contentDescription = when (v) { "in" -> null; else -> v }; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.SANS_SERIF, 700, true) }
        override fun onDraw(c: Canvas) {
            val r = width / 2f; val big = state in setOf("read", "delivered", "failed")
            p.color = when (state) { "read" -> 0xFF779933.toInt(); "delivered" -> BLUE; "failed" -> 0xFFC0392B.toInt(); else -> 0xFFB4B4B4.toInt() }
            if (state == "sending") { p.style = Paint.Style.STROKE; p.strokeWidth = r * .25f; c.drawCircle(r, r, r * .5f, p); p.style = Paint.Style.FILL } else c.drawCircle(r, r, if (big) r else r * .5f, p)
            if (big) { p.color = Color.WHITE; p.textSize = r * 1.4f; c.drawText(when (state) { "read" -> "R"; "delivered" -> "D"; else -> "!" }, r, r - (p.ascent() + p.descent()) / 2, p) }
        }
    }
    /** A picture in a message, as wide as the card and never taller than it is wide. */
    private class Shot(c: Context) : ImageView(c) {
        private var pic = ""
        init { adjustViewBounds = true; maxHeight = dp(230); scaleType = ScaleType.FIT_START; minimumHeight = dp(60); contentDescription = c.getString(R.string.a_picture); setPadding(0, dp(3), 0, dp(3)) }
        fun show(p: String) { pic = p; setImageDrawable(null); if (p.isNotEmpty()) Pictures.get(p, Pictures.SHOT) { if (pic == p) setImageBitmap(it) } }
    }
}

/** Who to write to. The names are the other phone's contacts. */
class NewScreen(c: Context, find: (String) -> Unit, private val pick: (Int) -> Unit, group: () -> Unit, next: (String) -> Unit) : LinearLayout(c) {
    private val title = Title(c); private var people = People()
    val box = field(R.string.who).apply { addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) {}
        override fun afterTextChanged(s: android.text.Editable) { if (!quiet) find(s.toString()) }
    }) }
    private var quiet = false
    private val label = field(R.string.group_name).apply { visibility = GONE }
    private val picked = c.words("", 13f, true, BLUE).apply { setPadding(dp(12), dp(4), dp(12), dp(4)); visibility = GONE }
    private val many = c.button(R.string.group) { group() }; private val go = c.button(R.string.next) { next(label.text.toString().trim()) }.apply { visibility = GONE }
    private val none = c.words(c.getString(R.string.nobody), 14.5f, color = DIM).apply { gravity = Gravity.CENTER; visibility = GONE }
    private val rows = object : Rows<Someone>() { override fun getView(i: Int, old: View?, p: ViewGroup) = ((old as? Row) ?: Row(context)).also { it.show(list[i]) } }
    private val list = ListView(c).plain().apply { adapter = rows; setOnItemClickListener { _, _, i, _ -> pick(if (people.to.isNotEmpty()) i - 1 else i) } }
    private fun field(h: Int) = EditText(context).apply { setHint(h); textSize = 16f; isSingleLine = true; background = null; setPadding(dp(12), dp(8), dp(12), dp(8)); setTextColor(INK); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_CAP_WORDS }
    init {
        orientation = VERTICAL; setBackgroundColor(Color.WHITE); isClickable = true; title.show(c.getString(R.string.new_chat))
        fun rule() = View(c).apply { setBackgroundColor(LINE) }
        addView(title, LayoutParams(-1, dp(40))); addView(box, LayoutParams(-1, dp(42))); addView(rule(), LayoutParams(-1, 1)); addView(picked, LayoutParams(-1, -2)); addView(label, LayoutParams(-1, dp(42)))
        addView(many, LayoutParams(-1, dp(36)).apply { setMargins(dp(10), dp(6), dp(10), dp(6)) }); addView(go, LayoutParams(-1, dp(36)).apply { setMargins(dp(10), dp(6), dp(10), dp(6)) })
        addView(FrameLayout(c).apply { addView(list, FrameLayout.LayoutParams(-1, -1)); addView(none, FrameLayout.LayoutParams(-1, -1)) }, LayoutParams(-1, 0, 1f))
    }
    fun clear() { quiet = true; box.setText(""); label.setText(""); quiet = false; show(People()) }
    fun show(p: People) {
        people = p; rows.list = (if (p.to.isNotEmpty()) listOf(Someone(p.to, "")) else emptyList()) + p.rows
        many.visibility = if (p.group && !p.next && p.picked.isEmpty() && box.text.isEmpty()) VISIBLE else GONE; go.visibility = if (p.next) VISIBLE else GONE; label.visibility = if (p.naming) VISIBLE else GONE
        picked.visibility = if (p.picked.isEmpty()) GONE else VISIBLE; picked.text = p.picked.joinToString(", "); none.visibility = if (p.none && rows.count == 0) VISIBLE else GONE
    }
    private class Row(c: Context) : LinearLayout(c) {
        val face = Face(c); val name = c.words("", 16f); val number = c.words("", 13f, color = DIM)
        init {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(48); background = MessengerActivity.pressed(Color.WHITE, TINT)
            addView(face, LayoutParams(dp(34), dp(34)).apply { leftMargin = dp(10) }); addView(LinearLayout(c).apply { orientation = VERTICAL; addView(name); addView(number) }, LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
        }
        fun show(s: Someone) { name.text = s.name.ifEmpty { s.number }; number.text = if (s.name.isEmpty()) "" else s.number; number.visibility = if (number.text.isEmpty()) GONE else VISIBLE; face.show(s.face, s.name); setBackgroundColor(if (s.on) TINT else Color.WHITE) }
    }
}
