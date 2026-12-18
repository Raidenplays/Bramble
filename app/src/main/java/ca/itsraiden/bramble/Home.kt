package ca.itsraiden.bramble

import android.content.Context
import android.graphics.*
import android.media.MediaMetadata
import android.media.session.MediaController
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** One icon or folder, drawn by hand so a page full of them stays cheap. */
class Cell(ctx: Context, private val apps: Apps, val slot: Slot, val index: Int) : View(ctx) {
    private val text = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = -1; typeface = Ui.regular; textSize = (if (ctx.square) 10.8f else 13f) * resources.displayMetrics.scaledDensity
        setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), 0xE6000000.toInt())
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val r = RectF()
    private val name = slot.folder ?: apps.all[slot.apps.first()]?.label.orEmpty()
    private var lines: android.text.StaticLayout? = null
    /** 0 none, 1 drop before, 2 drop after, 3 drop into */
    var mark = 0; set(v) { if (field != v) { field = v; invalidate() } }

    init { contentDescription = name; isClickable = true; isLongClickable = true; isFocusable = true }

    override fun drawableStateChanged() { super.drawableStateChanged(); alpha = if (isPressed) .6f else 1f }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        // Two words may wrap onto two lines. A single long one is cut instead of split.
        val max = if (' ' in name) 2 else 1
        lines = android.text.StaticLayout.Builder.obtain(name, 0, name.length, text, (w - dp(4)).coerceAtLeast(1)).setAlignment(android.text.Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(max).setEllipsize(android.text.TextUtils.TruncateAt.END).setIncludePad(false).build()
    }

    override fun onDraw(c: Canvas) {
        val s = dp(if (context.square) 42 else 58).toFloat(); val cx = width / 2f
        val one = text.fontSpacing
        val gap = dp(if (context.square) 6 else 4)
        // Two whole lines have to fit under it, down to the tail of a g.
        val top = if (context.square) minOf(dp(13).toFloat(), height - s - gap - one * 2 - dp(1)).coerceAtLeast(0f) else ((height - s - one * 1.6f) / 2f).coerceAtLeast(dp(4).toFloat())
        r.set(cx - s / 2, top, cx + s / 2, top + s)
        if (mark == 3) { paint.color = Ui.ACCENT; val g = dp(4).toFloat(); c.drawRect(r.left - g, r.top - g, r.right + g, r.bottom + g, paint); paint.color = -1 }
        if (slot.folder == null) apps.all[slot.apps.first()]?.let { c.drawBitmap(it.icon, null, r, paint) }
        else {
            paint.color = 0xD9141414.toInt(); c.drawRoundRect(r, s * .07f, s * .07f, paint); paint.color = -1
            val m = s * .25f; val gap = (s - 3 * m) / 4
            slot.apps.take(9).forEachIndexed { i, k ->
                val x = r.left + gap + (i % 3) * (m + gap); val y = r.top + gap + (i / 3) * (m + gap)
                apps.all[k]?.let { c.drawBitmap(it.icon, null, RectF(x, y, x + m, y + m), paint) }
            }
        }
        lines?.let { c.save(); c.translate((width - it.width) / 2f, r.bottom + gap); it.draw(c); c.restore() }
        if (slot.apps.any { k -> apps.all[k]?.let { NotifStore.spark(it.pkg) } == true }) Ui.spark(c, r.right - dp(1), r.top + dp(1), dp(if (context.square) 9 else 10).toFloat())
        if (mark == 1 || mark == 2) { paint.color = Ui.ACCENT; val x = if (mark == 1) dp(2).toFloat() else width - dp(2).toFloat(); c.drawRect(x - dp(1.5), r.top, x + dp(1.5), r.bottom, paint); paint.color = -1 }
    }
}

class IconPage(ctx: Context, private val cols: Int, private val rows: Int) : ViewGroup(ctx) {
    init { if (ctx.square) setPadding(dp(11), dp(7), dp(11), dp(Ui.bar(ctx))) else setPadding(dp(6), dp(4), dp(6), dp(Ui.BAR)); clipToPadding = false }
    override fun onMeasure(w: Int, h: Int) {
        val ww = MeasureSpec.getSize(w); val hh = MeasureSpec.getSize(h); setMeasuredDimension(ww, hh)
        val cw = (ww - paddingLeft - paddingRight) / cols; val ch = (hh - paddingTop - paddingBottom) / rows
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY))
    }
    override fun onLayout(x: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) getChildAt(i).let { v ->
            val a = paddingLeft + (i % cols) * v.measuredWidth; val d = paddingTop + (i / cols) * v.measuredHeight
            v.layout(a, d, a + v.measuredWidth, d + v.measuredHeight)
        }
    }
    /** Which cell is under a point, and which part of it. Past the last icon means "after the last icon". */
    fun hit(x: Float, y: Float): Pair<Cell, Int>? {
        if (childCount == 0) return null
        val f = getChildAt(0); val c = ((x - paddingLeft) / f.width).toInt().coerceIn(0, cols - 1); val r = ((y - paddingTop) / f.height).toInt().coerceIn(0, rows - 1)
        val i = r * cols + c
        if (i >= childCount) return (getChildAt(childCount - 1) as Cell) to 2
        val v = getChildAt(i) as Cell; val fx = (x - v.left) / v.width
        return v to if (fx < .28f) 1 else if (fx > .72f) 2 else 3
    }
    fun clearMarks() { for (i in 0 until childCount) (getChildAt(i) as Cell).mark = 0 }
}

/** Active Frames: the last apps you used, as live tiles. */
class FramesPage(ctx: Context, private val apps: Apps, private val launch: (Apps.Frame, View) -> Unit, private val allow: () -> Unit) : ScrollView(ctx) {
    private val box = col(ctx).apply { if (ctx.square) setPadding(dp(16), dp(0), dp(16), dp(Ui.bar(ctx))) else setPadding(dp(6), dp(4), dp(6), dp(Ui.BAR) + dp(4)) }
    init { addView(box, fl(MATCH, WRAP)); isFillViewport = true; isVerticalScrollBarEnabled = false }

    private val short get() = context.square
    /** Where the first frame's picture is on the screen, whenever that changes, so an app being put away can land on it. */
    var onPlace: (RectF) -> Unit = {}
    private var told = RectF()
    /** Says it again, for a SystemUI that has started over. */
    fun place() { told = RectF(); requestLayout() }
    private val at = IntArray(2)
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(ch, l, t, r, b); tell() }
    /** Measured from this page, as it may be off to one side. Frames are the second page in, which fills the screen's width. */
    private fun tell() {
        val f = (box.getChildAt(0) as? ViewGroup)?.getChildAt(0)?.takeIf { it.width > 0 && it is FrameLayout } ?: return
        getLocationOnScreen(at); val y = at[1].toFloat() + box.top + (f.parent as View).top + f.top; val x = box.left + (f.parent as View).left + f.left.toFloat()
        val n = RectF(x, y, x + f.width, y + f.height - dp(if (short) 22 else 34)); if (n != told) { told = n; onPlace(n) }
    }

    fun rebuild() {
        box.removeAllViews()
        val recents = apps.frames()
        shots.keys.retainAll(recents.mapNotNull { it.task }.toSet())
        if (recents.isEmpty()) {
            // With nothing open there's just the day, big and faint.
            box.gravity = Gravity.CENTER_HORIZONTAL
            box.addView(context.label(android.text.format.DateFormat.format(android.text.format.DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEMMMd"), System.currentTimeMillis()), 42f, 0x8CFFFFFF.toInt(), Ui.light, 1).apply { gravity = Gravity.CENTER; setPadding(0, dp(24), 0, 0) }); ask(); return
        }
        box.gravity = Gravity.TOP
        val h = if (short) dp(127) else ((resources.displayMetrics.widthPixels - dp(28)) / 2 * 1.24f).toInt(); val m = if (short) 4.5f else 4f
        recents.chunked(2).forEach { pair ->
            box.addView(row(context).apply {
                pair.forEach { f -> run { addView(frame(f), lp(0, h, 1f).apply { setMargins(dp(m), dp(m), dp(m), dp(m)) }) } }
                if (pair.size == 1) addView(View(context), lp(0, h, 1f).apply { setMargins(dp(m), 0, dp(m), 0) })
            }, lp(MATCH, WRAP))
        }
        ask()
    }
    /** Without usage access, only apps opened from here can appear. */
    private fun ask() {
        if (Powers.switcher(context) || apps.canSeeUsage()) return
        box.addView(context.label("Show every app you use", 15f, face = Ui.medium).apply {
            gravity = Gravity.CENTER; background = Ui.pressable(0xCC1A1A1A.toInt()); setOnClickListener { allow() }
        }, lp(MATCH, dp(48)).apply { setMargins(dp(6), dp(14), dp(6), dp(6)) })
    }

    private val shots = HashMap<Int, Bitmap>()
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    /** Fetches fresh pictures of the open apps, then redraws. */
    fun refreshShots() {
        if (!Powers.switcher(context)) return
        val ids = apps.frames().mapNotNull { it.task }
        io.execute { val m = ids.mapNotNull { id -> Powers.snapshot(id)?.let { id to it } }.toMap(); post { shots.clear(); shots.putAll(m); rebuild() } }
    }
    /** Fills the width and keeps the top of the app in view. */
    private inner class Shot(val b: Bitmap) : View(context) {
        private val p = Paint(Paint.FILTER_BITMAP_FLAG)
        override fun onDraw(c: Canvas) { val k = width.toFloat() / b.width; c.drawBitmap(b, null, RectF(0f, 0f, width.toFloat(), b.height * k), p) }
    }

    private fun frame(f: Apps.Frame): View {
        val a = f.app; val shot = f.task?.let { shots[it] }
        val n = NotifStore.latest(a.pkg)
        val meta = n?.media?.let { runCatching { MediaController(context, it).metadata }.getOrNull() }
        val art = meta?.let { it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART) }
        return FrameLayout(context).apply {
            val hsv = FloatArray(3).also { Color.colorToHSV(a.tint, it) }
            background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(a.tint, Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], hsv[2] * .55f)))); contentDescription = a.label
            val bar = dp(if (short) 22 else 34)
            if (art != null) addView(ImageView(context).apply { setImageBitmap(art); scaleType = ImageView.ScaleType.CENTER_CROP }, fl(MATCH, MATCH).apply { bottomMargin = bar })
            if (shot != null && art == null) addView(Shot(shot), fl(MATCH, MATCH).apply { bottomMargin = bar })
            if (shot != null && (n == null || !NotifStore.unread(n)) && art == null) Unit
            else if (n == null) addView(ImageView(context).apply { setImageBitmap(a.icon) }, fl(dp(if (short) 48 else 76), dp(if (short) 48 else 76), Gravity.CENTER).apply { bottomMargin = bar / 2 })
            else addView(col(context).apply {
                setPadding(dp(14), dp(14), dp(14), dp(12))
                if (art != null || shot != null) background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xE6000000.toInt(), 0))
                addView(context.label(n.title, 17f, face = Ui.medium, lines = if (short) 1 else 2))
                addView(context.label(n.text, 14f, 0xE6FFFFFF.toInt(), lines = if (art != null || shot != null || short) 1 else 6).apply { setPadding(0, dp(4), 0, 0) })
            }, fl(MATCH, WRAP, if (art != null || shot != null) Gravity.BOTTOM else Gravity.TOP).apply { bottomMargin = bar })
            addView(row(context).apply {
                setBackgroundColor(if (Ui.dark) 0xF5262626.toInt() else 0xF5FFFFFF.toInt()); setPadding(dp(if (short) 3 else 4), 0, 0, 0)
                addView(ImageView(context).apply { setImageBitmap(a.icon) }, lp(dp(if (short) 17 else 20), dp(if (short) 17 else 20)))
                addView(context.label(a.label, if (short) 12f else 14f, Ui.INK, lines = 1).apply { setPadding(dp(5), 0, 0, 0) }, lp(0, WRAP, 1f))
                if (NotifStore.spark(a.pkg)) addView(object : View(context) { override fun onDraw(c: Canvas) = Ui.spark(c, width / 2f, height / 2f, dp(7).toFloat()) }, lp(dp(16), dp(16)))
                addView(context.icon(R.drawable.i_close, "Close ${a.label}", Ui.INK2, if (short) 5 else 9) { apps.close(f) }, lp(if (short) dp(27) else bar, bar))
            }, fl(MATCH, bar, Gravity.BOTTOM))
            foreground = Ui.pressable(); setOnClickListener { launch(f, this) }
        }
    }
}

/** No bar, just a fade: one shortcut in each corner and page marks dead centre. */
class BottomBar(ctx: Context, private val go: (Int) -> Unit, phone: () -> Unit, camera: () -> Unit) : FrameLayout(ctx) {
    private val marks = Marks(ctx)
    init {
        background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xB3000000.toInt(), 0x59000000, 0)); isClickable = true
        addView(marks, fl(MATCH, MATCH).apply { marginStart = dp(64); marginEnd = dp(64) })
        // A keyboard phone puts its messages in the corner; a tall one puts the dialler there.
        if (ctx.square) addView(ctx.icon(R.drawable.i_hub, "Hub", pad = 19) { go(0) }, fl(dp(69), dp(65), Gravity.START or Gravity.BOTTOM))
        else addView(ctx.icon(R.drawable.i_phone, "Phone", pad = 14) { phone() }, fl(dp(60), dp(56), Gravity.START or Gravity.BOTTOM))
        addView(ctx.icon(R.drawable.i_camera, "Camera", pad = if (ctx.square) 18 else 14) { camera() }, fl(dp(if (ctx.square) 69 else 60), dp(if (ctx.square) 65 else 56), Gravity.END or Gravity.BOTTOM))
    }
    fun update(count: Int, pos: Float) { marks.count = count; marks.pos = pos; marks.invalidate() }

    inner class Marks(ctx: Context) : View(ctx) {
        var count = 0; var pos = 0f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111111.toInt(); textAlign = Paint.Align.CENTER; typeface = Ui.medium; textSize = 9.5f * resources.displayMetrics.density }
        private val hub = ctx.getDrawable(R.drawable.i_hub)!!.mutate(); private val frames = ctx.getDrawable(R.drawable.i_home)!!.mutate()
        private val step get() = (width.toFloat() / (count + 1)).coerceAtMost(dp(30).toFloat())
        private fun x(i: Int) = width / 2f + (i - (count - 1) / 2f) * step
        init { contentDescription = "Pages" }
        override fun onDraw(c: Canvas) {
            val cy = height / 2f
            for (i in 0 until count) {
                val near = (1 - Math.abs(pos - i)).coerceIn(0f, 1f); val cx = x(i)
                if (i < 2) { val s = dp(5) + dp(2) * near; (if (i == 0) hub else frames).apply { setTint(-1); alpha = (150 + 105 * near).toInt(); setBounds((cx - s).toInt(), (cy - s).toInt(), (cx + s).toInt(), (cy + s).toInt()); draw(c) } }
                else {
                    p.color = -1; p.alpha = (150 + 105 * near).toInt(); c.drawCircle(cx, cy, dp(3) + dp(3.4f) * near, p)
                    if (near > .5f) { t.alpha = ((near - .5f) * 510).toInt(); c.drawText("${i - 1}", cx, cy - (t.ascent() + t.descent()) / 2, t) }
                }
            }
            if (count > 0 && NotifStore.spark()) Ui.spark(c, x(0) + dp(8), cy - dp(8), dp(6).toFloat())
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_UP && count > 0) { performClick(); go(((e.x - x(0)) / step + .5f).toInt().coerceIn(0, count - 1)) }
            return true
        }
        override fun performClick(): Boolean { super.performClick(); return true }
    }
}

/** A folder opened over the home screen. */
class FolderView(ctx: Context, private val apps: Apps, private val host: LauncherActivity) : FrameLayout(ctx) {
    private var slot: Slot? = null
    private val name = EditText(ctx).apply { textSize = 22f; typeface = Ui.light; includeFontPadding = false; setTextColor(Ui.TEXT); background = null; isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_DONE; inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_CAP_WORDS }
    private val grid = GridLayout(ctx).apply { columnCount = 4 }
    val isOpen get() = visibility == VISIBLE
    init {
        visibility = GONE; setBackgroundColor(0x99000000.toInt()); setOnClickListener { close() }
        addView(col(ctx).apply {
            isClickable = true; setPadding(dp(8), dp(8), dp(8), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Ui.SURFACE) }
            addView(name, lp(MATCH, dp(56))); addView(ScrollView(ctx).apply { addView(grid, fl(MATCH, WRAP)) }, lp(MATCH, WRAP))
        }, fl(MATCH, WRAP, Gravity.CENTER).apply { setMargins(dp(16), dp(40), dp(16), dp(40)) })
        name.setOnEditorActionListener { _, _, _ -> commit(); name.clearFocus(); hideKeys(); false }
        naming(false); name.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_DOWN) naming(true); false }
    }
    private fun hideKeys() = context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
    /** The name only takes the cursor when it's being changed, or typing to search would rename the folder. */
    private fun naming(on: Boolean) { name.isFocusable = on; name.isFocusableInTouchMode = on }
    val renaming get() = name.hasFocus()
    private fun commit() { slot?.let { if (it.folder != null && name.text.toString() != it.folder) apps.rename(it, name.text.toString()) } }
    fun open(s: Slot, edit: Boolean = false) {
        naming(edit); slot = s; name.setText(s.folder); fill(); visibility = VISIBLE; alpha = 0f; animate().alpha(1f).setDuration(120).start()
        if (edit) { name.requestFocus(); name.selectAll(); name.post { context.getSystemService(InputMethodManager::class.java).showSoftInput(name, 0) } }
    }
    private fun fill() {
        val s = slot ?: return; grid.removeAllViews()
        val w = (resources.displayMetrics.widthPixels - dp(48)) / 4
        s.apps.forEach { k -> grid.addView(Cell(context, apps, Slot(null, mutableListOf(k)), -1).apply {
            setOnClickListener { close(); host.open(k) }
            setOnLongClickListener { buzz(); host.appMenu(k, MenuItem(R.drawable.i_folder, "Take out of folder") { apps.takeOut(s, k); if (s.folder == null) close() }); true }
        }, ViewGroup.LayoutParams(w, dp(104))) }
    }
    fun refresh() { if (isOpen) { if (slot !in apps.slots || slot?.folder == null) close() else fill() } }
    fun close() { if (!isOpen) return; visibility = GONE; hideKeys(); commit(); slot = null }
}

/** Finds apps and Hub messages, then offers the web. */
class SearchView(ctx: Context, private val apps: Apps, private val host: LauncherActivity) : LinearLayout(ctx) {
    private val input = EditText(ctx).apply {
        hint = "Search, or call, text, email"; setHintTextColor(Ui.DIM); setTextColor(Ui.TEXT); typeface = Ui.regular; textSize = 18f; background = null; isSingleLine = true
        inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS; imeOptions = EditorInfo.IME_ACTION_GO
    }
    private val out = col(ctx)
    private var first: (() -> Unit)? = null
    val isOpen get() = visibility == VISIBLE
    init {
        orientation = VERTICAL; visibility = GONE; setBackgroundColor(Ui.BG); isClickable = true
        addView(row(ctx).apply {
            val high = dp(if (ctx.square) 34 else 52)
            setBackgroundColor(0xFF1F1F1F.toInt()); addView(ctx.icon(R.drawable.i_back, "Back", pad = if (ctx.square) 8 else 15) { close() }, lp(dp(if (ctx.square) 34 else 52), high))
            input.setPadding(dp(4), 0, 0, 0); addView(input, lp(0, high, 1f)); addView(ctx.icon(R.drawable.i_cancel, "Clear text", -1, if (ctx.square) 8 else 15) { input.setText("") }, lp(dp(if (ctx.square) 40 else 52), high))
        }, lp(MATCH, WRAP).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        addView(ScrollView(ctx).apply { addView(out, fl(MATCH, WRAP)) }, lp(MATCH, 0, 1f))
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable) { waiting = false; more = false; find(s.toString()) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        input.setOnEditorActionListener { _, _, e -> if (e == null || e.action == KeyEvent.ACTION_DOWN) { if (first == null && People.all == null) waiting = true else first?.invoke() }; true }
    }
    fun open(typed: String = "") {
        visibility = VISIBLE; alpha = 0f; animate().alpha(1f).setDuration(120).start(); input.setText(typed); input.setSelection(typed.length); find(typed)
        People.all = null; People.load(context) { if (isOpen) { find(input.text.toString()); if (waiting) { waiting = false; first?.invoke() } } }
        // Already typing on real keys, so the screen's keyboard would only be in the way.
        input.requestFocus(); if (typed.isEmpty()) input.post { context.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0) }
    }
    /** A key that reached the home screen because the box had lost its cursor. Typing carries on at the end. */
    fun type(s: String) { if (input.hasFocus()) return; input.requestFocus(); input.append(s); input.setSelection(input.length()) }
    fun erase() { if (input.hasFocus()) return; input.requestFocus(); input.text.run { if (isNotEmpty()) delete(length - 1, length) }; input.setSelection(input.length()) }
    fun close() { if (!isOpen) return; visibility = GONE; context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0) }

    fun match(q: String): List<App> {
        val l = apps.all.values
        if (q.isEmpty()) return apps.recents.mapNotNull { apps.all[it] }
        return l.filter { it.label.startsWith(q, true) } + l.filter { !it.label.startsWith(q, true) && it.label.split(' ').any { w -> w.startsWith(q, true) } } +
            l.filter { a -> a.label.contains(q, true) && a.label.split(' ').none { it.startsWith(q, true) } && !a.label.startsWith(q, true) }
    }
    private val learned = Learned(ctx)
    /** Enter was pressed before Contacts had been read. */
    private var waiting = false
    /** Show every app that matched, not only the first row. */
    private var more = false
    private fun find(raw: String) {
        val q = raw.trim(); out.removeAllViews(); first = null
        /** A section, and how many there are in it. */
        fun head(t: String, n: Int = 0) {
            out.addView(row(context).apply { setBackgroundColor(0xFF000000.toInt()); setPadding(dp(12), 0, dp(12), 0); addView(context.label(t, 12.5f, 0xFF9A9A9A.toInt(), Ui.medium), lp(0, WRAP, 1f)); if (n > 1) addView(context.label("$n Results", 11f, 0xFF8A8A8A.toInt())) }, lp(MATCH, dp(24)))
            out.addView(line(context, 0xFF4A4A4A.toInt()), lp(MATCH, dp(1)))
        }
        /** The letters that matched, in blue. */
        fun lit(t: String): CharSequence {
            val at = if (q.isEmpty()) -1 else t.split(' ').runningFold(0) { a, w -> a + w.length + 1 }.dropLast(1).firstOrNull { t.startsWith(q, it, true) } ?: t.indexOf(q, 0, true)
            return if (at < 0) t else android.text.SpannableString(t).apply { setSpan(android.text.style.ForegroundColorSpan(Ui.ACCENT), at, at + q.length, 0) }
        }
        fun grid(l: List<App>) = l.chunked(4).forEach { four ->
            out.addView(row(context).apply {
                setPadding(dp(6), dp(8), dp(6), dp(4))
                four.forEach { x -> val act = { close(); host.open(x.key) }; if (first == null && q.isNotEmpty()) first = act
                    addView(col(context).apply { gravity = Gravity.CENTER_HORIZONTAL; background = Ui.pressable(); contentDescription = x.label; setOnClickListener { act() }
                        addView(ImageView(context).apply { setImageBitmap(x.icon) }, lp(dp(50), dp(50))); addView(context.label(lit(x.label), 11.5f, lines = 1).apply { gravity = Gravity.CENTER; setPadding(dp(2), dp(6), dp(2), dp(4)) }, lp(MATCH, WRAP)) }, lp(0, WRAP, 1f)) }
                repeat(4 - four.size) { addView(View(context), lp(0, 1, 1f)) }
            }, lp(MATCH, WRAP))
        }
        fun line(title: String, sub: String?, img: (ImageView) -> Unit, run: () -> Unit) {
            val act = { close(); run() }; if (first == null && q.isNotEmpty()) first = act
            out.addView(row(context).apply {
                background = Ui.pressable(); setPadding(0, 0, dp(12), 0); minimumHeight = dp(40); setOnClickListener { act() }
                addView(ImageView(context).also(img), lp(dp(38), dp(38)).apply { marginStart = dp(4); marginEnd = dp(8) })
                addView(col(context).apply { addView(context.label(lit(title), 16f, lines = 1)); if (sub != null) addView(context.label(sub, 12.5f, Ui.DIM, lines = 1)) }, lp(0, WRAP, 1f))
            }, lp(MATCH, WRAP)); out.addView(line(context, 0xFF262626.toInt()), lp(MATCH, 1))
        }
        fun plain(res: Int): (ImageView) -> Unit = { it.setImageResource(res); it.setColorFilter(Ui.ACCENT); it.setPadding(dp(8), dp(8), dp(8), dp(8)) }
        val shown = HashSet<String>()
        fun deed(d: Deed, kind: String?) { if (shown.add(d.verb.name + d.to)) line("${d.verb.title} ${d.name}", listOfNotNull(kind, d.to.takeIf { it != d.name }).joinToString("  ").ifEmpty { null }, plain(d.verb.icon)) { learned.did(q, d); host.act(d) } }
        val people = People.all.orEmpty(); val said = Verb.parse(raw.trimStart()); val again = learned.exact(q)
        if (said != null) {
            val (v, who) = said; head("Actions")
            if (again != null && again.verb == v) deed(again, null)
            if (who.isEmpty()) { learned.top(v).take(4).forEach { deed(it, null) }; line(when (v) { Verb.CALL -> "Open Phone"; Verb.TEXT -> "New text message"; Verb.EMAIL -> "New email" }, "or keep typing a name", plain(v.icon)) { host.start(v.intent("", false)) } }
            else {
                if (if (v == Verb.EMAIL) '@' in who && ' ' !in who else Verb.number(who)) deed(Deed(v, who, who), null)
                people.filter { v.ways(it).isNotEmpty() && it.matches(who) }.sortedByDescending { p -> v.ways(p).maxOf { learned.times(v, it.first) } }.take(6)
                    .flatMap { p -> v.ways(p).sortedByDescending { learned.times(v, it.first) }.map { (to, kind) -> Deed(v, p.name, to) to kind } }.take(8).forEach { (d, k) -> deed(d, k) }
                if (first == null) out.addView(context.label(if (People.all == null) "Looking through Contacts" else if (v == Verb.EMAIL) "No one by that name has an email address" else "No one by that name has a number", 15f, Ui.DIM).apply { setPadding(dp(16), dp(8), dp(16), dp(8)) })
            }
            return
        }
        if (again != null) { head("Actions"); deed(again, null) } else if (Verb.number(q)) { head("Actions"); deed(Deed(Verb.CALL, q, q), null); deed(Deed(Verb.TEXT, q, q), null) }
        if (q.replace(" ", "").equals("bramblebreaker", true)) line("Bramble Breaker", "You found it", plain(R.drawable.i_leaf)) { host.start(android.content.Intent(context, EggActivity::class.java)) }
        if (q.length > 2 && ("icon pack".startsWith(q, true) || "icons".equals(q, true))) line("Icons", "Change how downloaded apps look", plain(R.drawable.i_star)) { host.root.post { host.iconMenu() } }
        val found = match(q); val a = found.take(if (q.isEmpty()) 8 else if (more) found.size else 4)
        if (a.isNotEmpty()) head(if (q.isEmpty()) "Recent" else "Applications", if (q.isEmpty()) 0 else found.size)
        grid(a)
        if (q.isNotEmpty() && found.size > a.size) out.addView(context.label("More", 14f, Ui.ACCENT).apply { gravity = Gravity.CENTER; setBackgroundColor(0xFF121212.toInt()); setOnClickListener { more = true; find(input.text.toString()) } }, lp(MATCH, dp(28)))
        if (q.isEmpty()) return
        // "ca" could well be the start of "call", so offer the usual people.
        Verb.startingWith(q)?.let { v -> learned.top(v).take(3).takeIf { it.isNotEmpty() }?.let { l -> if (again == null) head("Actions"); l.forEach { deed(it, null) } } }
        val c = if (q.length < 2) emptyList() else people.filter { it.matches(q) }.take(5)
        if (c.isNotEmpty()) head("Contacts")
        c.forEach { p -> line(p.name, (p.phones + p.mails).firstOrNull()?.first, plain(R.drawable.i_user)) { person(p) } }
        val s = SettingsPages.find(q); if (s.isNotEmpty()) head("Settings")
        s.forEach { (t, i) -> line(t, null, plain(R.drawable.i_settings)) { host.start(android.content.Intent(i)) } }
        val h = NotifStore.visible().filter { it.title.contains(q, true) || it.messages.any { m -> m.text.contains(q, true) } }.take(6)
        if (h.isNotEmpty()) head("Hub")
        h.forEach { i -> line(i.title, i.text, { Kinds.draw(it, i, flat = -1); it.setPadding(it.dp(7), it.dp(7), it.dp(7), it.dp(7)) }) { host.showInHub(i) } }
        head("Extend search")
        line("Search the web for \"$q\"", null, plain(R.drawable.i_web)) { host.web(q) }
    }
    private fun person(p: Person) = host.menu(p.name, Verb.entries.flatMap { v -> v.ways(p).take(2).map { (to, kind) -> MenuItem(v.icon, "${v.title} $kind") { val d = Deed(v, p.name, to); learned.did(p.name, d); host.act(d) } } } + MenuItem(R.drawable.i_user, "Open contact") { host.start(People.card(p)) })
}
