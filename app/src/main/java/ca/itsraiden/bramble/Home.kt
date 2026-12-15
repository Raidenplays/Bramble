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
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; textAlign = Paint.Align.CENTER; textSize = 12.5f * resources.displayMetrics.scaledDensity; setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), 0xCC000000.toInt()) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val r = RectF()
    private val name = slot.folder ?: apps.all[slot.apps.first()]?.label.orEmpty()
    /** 0 none, 1 drop before, 2 drop after, 3 drop into */
    var mark = 0; set(v) { if (field != v) { field = v; invalidate() } }

    init { contentDescription = name; isClickable = true; isLongClickable = true; isFocusable = true }

    override fun drawableStateChanged() { super.drawableStateChanged(); animate().scaleX(if (isPressed) .93f else 1f).scaleY(if (isPressed) .93f else 1f).setDuration(80).start() }

    override fun onDraw(c: Canvas) {
        val s = dp(60).toFloat(); val cx = width / 2f; val top = (height - s - dp(24)) / 2f
        r.set(cx - s / 2, top, cx + s / 2, top + s)
        if (mark == 3) { paint.color = Ui.ACCENT; val g = dp(5).toFloat(); c.drawRoundRect(r.left - g, r.top - g, r.right + g, r.bottom + g, dp(10).toFloat(), dp(10).toFloat(), paint) }
        if (slot.folder == null) apps.all[slot.apps.first()]?.let { c.drawBitmap(it.icon, null, r, paint) }
        else {
            paint.color = 0xE6282C30.toInt(); c.drawRoundRect(r, dp(8).toFloat(), dp(8).toFloat(), paint)
            val m = s * .23f; val gap = (s - 3 * m) / 4
            slot.apps.take(9).forEachIndexed { i, k ->
                val x = r.left + gap + (i % 3) * (m + gap); val y = r.top + gap + (i / 3) * (m + gap)
                apps.all[k]?.let { c.drawBitmap(it.icon, null, RectF(x, y, x + m, y + m), paint) }
            }
        }
        val t = android.text.TextUtils.ellipsize(name, android.text.TextPaint(text), width - dp(8).toFloat(), android.text.TextUtils.TruncateAt.END).toString()
        c.drawText(t, cx, r.bottom + dp(18), text)
        if (slot.apps.any { k -> apps.all[k]?.let { NotifStore.spark(it.pkg) } == true }) Ui.spark(c, r.right - dp(1), r.top + dp(1), dp(8).toFloat())
        if (mark == 1 || mark == 2) { paint.color = Ui.ACCENT; val x = if (mark == 1) dp(2).toFloat() else width - dp(2).toFloat(); c.drawRoundRect(x - dp(2), r.top, x + dp(2), r.bottom, dp(2).toFloat(), dp(2).toFloat(), paint) }
    }
}

class IconPage(ctx: Context, private val cols: Int, private val rows: Int) : ViewGroup(ctx) {
    init { setPadding(dp(8), dp(12), dp(8), dp(Ui.BAR) + dp(4)); clipToPadding = false }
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
class FramesPage(ctx: Context, private val apps: Apps, private val launch: (String) -> Unit, private val allow: () -> Unit) : ScrollView(ctx) {
    private val box = col(ctx).apply { setPadding(dp(8), dp(12), dp(8), dp(Ui.BAR) + dp(8)) }
    init { addView(box, fl(MATCH, WRAP)); isFillViewport = true; isVerticalScrollBarEnabled = false }

    private val short get() = resources.configuration.screenHeightDp < 480

    fun rebuild() {
        box.removeAllViews()
        val recents = apps.recents
        if (recents.isEmpty()) {
            box.gravity = Gravity.CENTER
            box.addView(context.label("Apps you open show up here", 18f, Ui.TEXT, Ui.light).apply { gravity = Gravity.CENTER; setShadowLayer(8f, 0f, 2f, 0xAA000000.toInt()) }); ask(); return
        }
        box.gravity = Gravity.TOP
        val h = ((resources.displayMetrics.widthPixels - dp(40)) / 2 * if (short) .76f else 1.28f).toInt()
        recents.chunked(2).forEach { pair ->
            box.addView(row(context).apply {
                pair.forEach { k -> apps.all[k]?.let { addView(frame(it), lp(0, h, 1f).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) }) } }
                if (pair.size == 1) addView(View(context), lp(0, h, 1f).apply { setMargins(dp(6), 0, dp(6), 0) })
            }, lp(MATCH, WRAP))
        }
        ask()
    }
    /** Without usage access, only apps opened from here can appear. */
    private fun ask() {
        if (apps.canSeeUsage()) return
        box.addView(context.label("Show every app you use", 15f, face = Ui.medium).apply {
            gravity = Gravity.CENTER; background = Ui.pressable(0xE6282C30.toInt(), dp(4).toFloat()); setOnClickListener { allow() }
        }, lp(MATCH, dp(48)).apply { setMargins(dp(6), dp(14), dp(6), dp(6)) })
    }

    private fun frame(a: App): View {
        val n = NotifStore.latest(a.pkg)
        val meta = n?.media?.let { runCatching { MediaController(context, it).metadata }.getOrNull() }
        val art = meta?.let { it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART) }
        return FrameLayout(context).apply {
            outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(6).toFloat()) }
            clipToOutline = true; setBackgroundColor(a.tint); contentDescription = a.label
            val bar = dp(40)
            if (art != null) addView(ImageView(context).apply { setImageBitmap(art); scaleType = ImageView.ScaleType.CENTER_CROP }, fl(MATCH, MATCH).apply { bottomMargin = bar })
            if (n == null) addView(ImageView(context).apply { setImageBitmap(a.icon) }, fl(dp(if (short) 48 else 76), dp(if (short) 48 else 76), Gravity.CENTER).apply { bottomMargin = bar / 2 })
            else addView(col(context).apply {
                setPadding(dp(14), dp(14), dp(14), dp(12))
                if (art != null) background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xE6000000.toInt(), 0))
                addView(context.label(n.title, 17f, face = Ui.medium, lines = if (short) 1 else 2))
                addView(context.label(n.text, 14f, 0xE6FFFFFF.toInt(), lines = if (art != null || short) 1 else 6).apply { setPadding(0, dp(4), 0, 0) })
            }, fl(MATCH, WRAP, if (art != null) Gravity.BOTTOM else Gravity.TOP).apply { bottomMargin = bar })
            addView(row(context).apply {
                setBackgroundColor(0xF0181B1E.toInt()); setPadding(dp(10), 0, 0, 0)
                addView(ImageView(context).apply { setImageBitmap(a.icon) }, lp(dp(20), dp(20)))
                addView(context.label(a.label, 13f, lines = 1).apply { setPadding(dp(8), 0, 0, 0) }, lp(0, WRAP, 1f))
                if (NotifStore.spark(a.pkg)) addView(object : View(context) { override fun onDraw(c: Canvas) = Ui.spark(c, width / 2f, height / 2f, dp(5).toFloat()) }, lp(dp(16), dp(16)))
                addView(context.icon(R.drawable.i_close, "Close ${a.label}", Ui.DIM, 11) { apps.closeFrame(a.key) }, lp(bar, bar))
            }, fl(MATCH, bar, Gravity.BOTTOM))
            foreground = Ui.pressable(); setOnClickListener { launch(a.key) }
        }
    }
}

/** Phone and camera at the corners, page marks and search between them. */
class BottomBar(ctx: Context, private val go: (Int) -> Unit, phone: () -> Unit, search: () -> Unit, camera: () -> Unit) : LinearLayout(ctx) {
    private val marks = Marks(ctx)
    init {
        gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(0xB3101214.toInt()); isClickable = true
        addView(ctx.icon(R.drawable.i_phone, "Phone") { phone() }, lp(dp(64), MATCH))
        addView(marks, lp(0, MATCH, 1f))
        addView(ctx.icon(R.drawable.i_search, "Search") { search() }, lp(dp(56), MATCH))
        addView(ctx.icon(R.drawable.i_camera, "Camera") { camera() }, lp(dp(64), MATCH))
    }
    fun update(count: Int, pos: Float) { marks.count = count; marks.pos = pos; marks.invalidate() }

    inner class Marks(ctx: Context) : View(ctx) {
        var count = 0; var pos = 0f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val hub = ctx.getDrawable(R.drawable.i_hub)!!.mutate(); private val frames = ctx.getDrawable(R.drawable.i_frames)!!.mutate()
        private val step get() = (width.toFloat() / (count + 1)).coerceAtMost(dp(30).toFloat())
        private fun x(i: Int) = width / 2f + (i - (count - 1) / 2f) * step
        init { contentDescription = "Pages" }
        override fun onDraw(c: Canvas) {
            for (i in 0 until count) {
                val near = (1 - Math.abs(pos - i)).coerceIn(0f, 1f); val a = (120 + 135 * near).toInt(); val cx = x(i); val cy = height / 2f
                if (i < 2) { val s = dp(if (near > .5f) 11 else 9); (if (i == 0) hub else frames).apply { setTint(if (near > .5f) Ui.ACCENT else -1); alpha = a; setBounds((cx - s).toInt(), (cy - s).toInt(), (cx + s).toInt(), (cy + s).toInt()); draw(c) } }
                else { p.color = if (near > .5f) Ui.ACCENT else -1; p.alpha = a; c.drawCircle(cx, cy, dp(3) + dp(1.5) * near, p) }
            }
            if (count > 0 && NotifStore.spark()) Ui.spark(c, x(0) + dp(9), height / 2f - dp(9), dp(5).toFloat())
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
    private val name = EditText(ctx).apply { textSize = 22f; typeface = Ui.light; setTextColor(Ui.TEXT); background = null; isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_DONE; inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_CAP_WORDS }
    private val grid = GridLayout(ctx).apply { columnCount = 4 }
    val isOpen get() = visibility == VISIBLE
    init {
        visibility = GONE; setBackgroundColor(0xB3000000.toInt()); setOnClickListener { close() }
        addView(col(ctx).apply {
            isClickable = true; setPadding(dp(8), dp(8), dp(8), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Ui.SURFACE); cornerRadius = dp(6).toFloat() }
            addView(name, lp(MATCH, dp(56))); addView(ScrollView(ctx).apply { addView(grid, fl(MATCH, WRAP)) }, lp(MATCH, WRAP))
        }, fl(MATCH, WRAP, Gravity.CENTER).apply { setMargins(dp(16), dp(40), dp(16), dp(40)) })
        name.setOnEditorActionListener { _, _, _ -> commit(); name.clearFocus(); hideKeys(); false }
    }
    private fun hideKeys() = context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
    private fun commit() { slot?.let { if (it.folder != null && name.text.toString() != it.folder) apps.rename(it, name.text.toString()) } }
    fun open(s: Slot, edit: Boolean = false) {
        slot = s; name.setText(s.folder); fill(); visibility = VISIBLE; alpha = 0f; animate().alpha(1f).setDuration(120).start()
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
        hint = "Search apps, Hub and web"; setHintTextColor(Ui.DIM); setTextColor(Ui.TEXT); textSize = 18f; background = null; isSingleLine = true
        inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS; imeOptions = EditorInfo.IME_ACTION_GO
    }
    private val out = col(ctx)
    private var first: (() -> Unit)? = null
    val isOpen get() = visibility == VISIBLE
    init {
        orientation = VERTICAL; visibility = GONE; setBackgroundColor(Ui.BG); isClickable = true
        addView(row(ctx).apply {
            setBackgroundColor(Ui.SURFACE); addView(ctx.icon(R.drawable.i_back, "Back") { close() }, lp(dp(56), dp(60)))
            addView(input, lp(0, dp(60), 1f)); addView(ctx.icon(R.drawable.i_close, "Clear text", Ui.DIM) { input.setText("") }, lp(dp(56), dp(60)))
        }, lp(MATCH, dp(60)))
        addView(ScrollView(ctx).apply { addView(out, fl(MATCH, WRAP)) }, lp(MATCH, 0, 1f))
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable) = find(s.toString().trim())
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        input.setOnEditorActionListener { _, _, _ -> first?.invoke(); true }
    }
    fun open(typed: String = "") {
        visibility = VISIBLE; alpha = 0f; animate().alpha(1f).setDuration(120).start(); input.setText(typed); input.setSelection(typed.length); find(typed)
        input.requestFocus(); input.post { context.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0) }
    }
    fun close() { if (!isOpen) return; visibility = GONE; context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0) }

    fun match(q: String): List<App> {
        val l = apps.all.values
        if (q.isEmpty()) return apps.recents.mapNotNull { apps.all[it] }
        return l.filter { it.label.startsWith(q, true) } + l.filter { !it.label.startsWith(q, true) && it.label.split(' ').any { w -> w.startsWith(q, true) } } +
            l.filter { a -> a.label.contains(q, true) && a.label.split(' ').none { it.startsWith(q, true) } && !a.label.startsWith(q, true) }
    }
    private fun find(q: String) {
        out.removeAllViews(); first = null
        fun head(t: String) = out.addView(context.label(t, 13f, Ui.DIM, Ui.medium).apply { setPadding(dp(16), dp(14), 0, dp(6)) })
        fun line(title: String, sub: String?, img: (ImageView) -> Unit, run: () -> Unit) {
            val act = { close(); run() }; if (first == null && q.isNotEmpty()) first = act
            out.addView(row(context).apply {
                background = Ui.pressable(); setPadding(dp(16), dp(8), dp(16), dp(8)); setOnClickListener { act() }
                addView(ImageView(context).also(img), lp(dp(40), dp(40)))
                addView(col(context).apply { setPadding(dp(16), 0, 0, 0); addView(context.label(title, 16f, lines = 1)); if (sub != null) addView(context.label(sub, 13f, Ui.DIM, lines = 1)) }, lp(0, WRAP, 1f))
            }, lp(MATCH, WRAP))
        }
        val a = match(q).take(8)
        if (a.isNotEmpty()) head(if (q.isEmpty()) "Recent" else "Apps")
        a.forEach { x -> line(x.label, null, { it.setImageBitmap(x.icon) }) { host.open(x.key) } }
        if (q.isEmpty()) return
        val h = NotifStore.visible().filter { it.title.contains(q, true) || it.messages.any { m -> m.text.contains(q, true) } }.take(6)
        if (h.isNotEmpty()) head("Hub")
        h.forEach { i -> line(i.title, i.text, { it.setImageDrawable(host.appIcon(i.pkg)) }) { host.showInHub(i) } }
        head("Web")
        line("Search the web for \"$q\"", null, { it.setImageResource(R.drawable.i_web); it.setColorFilter(Ui.ACCENT); it.setPadding(dp(8), dp(8), dp(8), dp(8)) }) { host.web(q) }
    }
}
