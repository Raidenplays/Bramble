package ca.itsraiden.bramble

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.*
import android.widget.*

/**
 * Teaches the swipes by having you do them, as BB10 did the first time it was turned on. The last page of setup opens it,
 * and so does "Take the tour" in the Hub's menu.
 */
class TourActivity : Activity() {
    private lateinit var tour: Tour
    override fun attachBaseContext(c: Context) { super.attachBaseContext(c); c.roomier()?.let(::applyOverrideConfiguration) }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Ui.init(this); Unlock.other = UnlockActivity::ask; NotifStore.init(this); window.setDecorFitsSystemWindows(false)
        tour = Tour(this, Powers.switcher(this) && resources.configuration.keyboard == android.content.res.Configuration.KEYBOARD_QWERTY) { setResult(RESULT_OK); finish() }
        b?.let { tour.show(it.getInt("page")) }; setContentView(tour)
    }
    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putInt("page", tour.page) }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) window.insetsController?.run { systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsets.Type.systemBars()) } }
    override fun onResume() { super.onResume(); inFront = true }
    override fun onPause() { inFront = false; super.onPause() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (!tour.back()) { setResult(RESULT_CANCELED); finish() } }
    companion object { /** The phone's own swipes stay out of the way while they're being practised. */ var inFront = false; private set }
}

/**
 * Laid out like BB10's own "Essential Gestures": a lime bar, what to do, a drawing of this phone, and "Tap here to try it",
 * which opens a clock with a note on it saying what to do next. [keys] adds the pages about the Titan's own buttons.
 */
class Tour(ctx: Context, keys: Boolean, private val done: () -> Unit) : FrameLayout(ctx) {
    enum class Do { READ, UP, PEEK, MENU, QUICK }
    class Page(val act: Do, val name: String, val text: String, val note: String = "", val well: String = "", val bar: String = "Essential Gestures", val draw: Boolean = true, val home: Boolean = false, val list: List<Pair<String, String>> = emptyList())
    val pages = listOfNotNull(
        Page(Do.READ, "Getting around", "Bramble runs on swipes that start off the edge of the screen.\n\nThe next few pages let you try each one, where nothing can go wrong."),
        Page(Do.UP, "How to leave an app", "Touch the bottom edge of the glass and swipe up. The app keeps waiting for you as an Active Frame.", "To leave the Clock app, touch the bottom edge of the screen and swipe up.", "That's an Active Frame"),
        Page(Do.PEEK, "How to peek at the Hub", "Swipe up, then turn right without lifting your finger. Your messages are there from any app.", "To peek at the Hub, swipe up from the bottom edge, then right.", "There's the Hub"),
        Page(Do.MENU, "How to show an app's menu", "Touch the top edge of the glass and slide one finger down.", "To show this app's menu, slide one finger down from the top edge.", "Every app has one"),
        Page(Do.QUICK, "How to show quick settings", "Touch the top edge of the glass with two fingers, side by side, and slide them down.", "To show quick settings, slide two fingers down from the top edge.", "Wi-Fi, flashlight and more"),
        if (keys) Page(Do.READ, "The home key", "It reads your finger to unlock the phone, so a touch does nothing else.\n\nIf you ever get lost, hold it to go home.", home = true) else null,
        if (keys) Page(Do.READ, "Keys that do more", "", draw = false, list = listOf("Fn" to "The Hub. Hold it for the flashlight.", "Side key" to "Camera. Hold it to search.", "Sym" to "Search.",
            "Alt + letter" to "Apps: P is Phone, M Messages.", "Just type" to "At home, to search or \u201Ccall sam\u201D.")) else null,
        Page(Do.READ, "", "You're ready to use Bramble.\n\nTo see this again, open the Hub's menu and choose Take the tour.", bar = "That's it!"))
    var page = 0; private set
    private val now get() = pages[page]
    /** A swipe worked, and the next page is on its way. */
    var resting = false; private set
    private val d = resources.displayMetrics.density

    private val title = ctx.label("", 21f, -1, Ui.medium, 1)
    private val name = ctx.label("", 13.5f, 0xFF7A7A7A.toInt(), lines = 1)
    private val text = ctx.label("", 15.5f, Ui.INK).apply { setLineSpacing(dp(2).toFloat(), 1f) }
    private val list = col(ctx)
    private val nudge = ctx.label("", 14.5f, 0xFF5F7A00.toInt(), Ui.medium).apply { accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE }
    private val mini = Mini(ctx)
    private fun button(t: String, main: Boolean = false, click: () -> Unit) = context.label(t, 14f, if (main) -1 else Ui.INK, Ui.medium, 1).apply {
        gravity = Gravity.CENTER; setOnClickListener { if (!resting) click() }
        fun c(v: Int) = android.graphics.drawable.ColorDrawable(v)
        background = android.graphics.drawable.StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_pressed), c(if (main) Ui.DEEP else 0xFFD0D0D0.toInt())); addState(intArrayOf(), c(if (main) Ui.BLUE else 0xFFECECEC.toInt())) }
    }
    private val tryIt = button("Tap here to try it", true) { trying(true) }
    private val prev = button("Previous") { if (page == 0) done() else show(page - 1) }
    private val next = button("Next", true) { go() }
    private val skip = button("Skip") { go() }
    private val lesson = col(ctx).apply {
        setBackgroundColor(Ui.PAPER)
        addView(FrameLayout(ctx).apply { setBackgroundColor(LIME); addView(title, fl(WRAP, WRAP, Gravity.BOTTOM).apply { leftMargin = dp(12); bottomMargin = dp(6) }); addView(ctx.icon(R.drawable.i_check, "", 0xD9FFFFFF.toInt(), 0), fl(dp(38), dp(38), Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dp(14) }) }, lp(MATCH, dp(56)))
        addView(row(ctx).apply { gravity = Gravity.TOP; setPadding(dp(12), dp(7), dp(12), 0)
            addView(col(ctx).apply { addView(name, lp(MATCH, WRAP)); addView(text, lp(MATCH, WRAP).apply { topMargin = dp(5) }); addView(nudge, lp(MATCH, WRAP).apply { topMargin = dp(8) }); addView(list, lp(MATCH, WRAP)) }, lp(0, WRAP, 1f))
            addView(mini, lp(dp(104), dp(168)).apply { marginStart = dp(14); topMargin = dp(6) }) }, lp(MATCH, 0, 1f))
        addView(tryIt, lp(MATCH, dp(36)).apply { setMargins(dp(8), 0, dp(8), dp(6)) })
        addView(row(ctx).apply { addView(prev, lp(0, dp(36), 1f).apply { marginEnd = dp(6) }); addView(next, lp(0, dp(36), 1f)); addView(skip, lp(0, dp(36), 1f)) }, lp(MATCH, dp(36)).apply { setMargins(dp(8), 0, dp(8), dp(8)) })
    }
    /** What to do, over the clock. */
    private val note = ctx.label("", 15f, 0xFF262626.toInt()).apply { setBackgroundColor(LIME); setPadding(dp(16), dp(12), dp(16), dp(12)); setLineSpacing(dp(2).toFloat(), 1f); accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE }
    private val clock = FrameLayout(ctx).apply { addView(Clock(ctx), fl(MATCH, MATCH)); addView(note, fl(MATCH, WRAP, Gravity.CENTER).apply { setMargins(dp(26), 0, dp(26), 0) }) }
    private var practising = false
    private fun trying(on: Boolean) { practising = on; clock.visibility = if (on) VISIBLE else INVISIBLE; lesson.visibility = if (on) INVISIBLE else VISIBLE; hint.act = if (on) now.act else Do.READ; note.visibility = VISIBLE; if (on) note.text = now.note }
    private val app = FrameLayout(ctx).apply { setBackgroundColor(Ui.PAPER); addView(lesson, fl(MATCH, MATCH)); addView(clock, fl(MATCH, MATCH)) }
    private val hub = col(ctx).apply {
        setBackgroundColor(Ui.PAPER)
        addView(ctx.label("Hub", 17f, Ui.INK, Ui.medium, 1).apply { background = Ui.titleBar(ctx); gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), 0, 0, dp(2)) }, lp(MATCH, dp(42)))
        for ((who, what) in listOf("Bramble" to "Hello. This is where everything arrives.", "Messages" to "Texts land here", "Email" to "So does mail", "Phone" to "And the calls you missed")) addView(row(ctx).apply {
            setPadding(dp(14), 0, dp(14), 0); addView(View(ctx).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Ui.ACCENT) } }, lp(dp(10), dp(10)))
            addView(col(ctx).apply { setPadding(dp(14), 0, 0, 0); addView(ctx.label(who, 15.5f, Ui.INK, Ui.medium, 1)); addView(ctx.label(what, 13.5f, Ui.INK2, lines = 1).apply { setPadding(0, dp(3), 0, 0) }) })
        }, lp(MATCH, dp(56))).also { addView(line(ctx, Ui.PLINE), lp(MATCH, 1)) }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private val quick = QuickPanel(ctx).apply { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
    private val room = FrameLayout(ctx)
    private var menu: AppMenu? = null
    private val hint = Hint(ctx)
    private val well = Well(ctx)

    init {
        setBackgroundColor(Ui.BG)
        room.addView(Slots(ctx), fl(MATCH, MATCH)); room.addView(app, fl(MATCH, MATCH)); room.addView(hub, fl(MATCH, MATCH)); room.addView(quick, fl(MATCH, MATCH))
        hub.visibility = INVISIBLE; quick.visibility = INVISIBLE
        addView(room, fl(MATCH, MATCH)); addView(hint, fl(MATCH, MATCH)); addView(well, fl(WRAP, WRAP, Gravity.CENTER))
        show(0)
    }

    fun show(n: Int) {
        page = n.coerceIn(0, pages.lastIndex); resting = false; removeCallbacks(advance)
        title.text = now.bar; name.text = now.name; name.visibility = if (now.name.isEmpty()) GONE else VISIBLE; text.text = now.text; text.visibility = if (now.text.isEmpty()) GONE else VISIBLE
        list.removeAllViews(); for ((k, v) in now.list) list.addView(row(context).apply {
            addView(context.label(k, 14f, 0xFF5F7A00.toInt(), Ui.medium, 1), lp(dp(88), WRAP)); addView(context.label(v, 14f, Ui.INK, lines = 2), lp(0, WRAP, 1f))
        }, lp(MATCH, WRAP).apply { topMargin = dp(11) })
        val read = now.act == Do.READ
        mini.visibility = if (now.draw) VISIBLE else GONE; mini.act = now.act; mini.home = now.home; mini.invalidate()
        tryIt.visibility = if (read) GONE else VISIBLE; trying(false); say("")
        prev.text = if (page == 0) "Skip tour" else "Previous"; next.text = if (page == 0) "Start" else if (page == pages.lastIndex) "Finish" else "Next"; next.visibility = if (read) VISIBLE else GONE; skip.visibility = if (read) GONE else VISIBLE
        menu?.close(); quick.close(); hub.animate().cancel(); hub.visibility = INVISIBLE; well.hide()
        app.animate().cancel(); app.scaleX = 1f; app.scaleY = 1f; app.translationX = 0f; app.translationY = 0f; app.alpha = 1f
        announceForAccessibility("${now.bar}. ${now.name}. ${now.text}")
    }
    private fun go() { if (page == pages.lastIndex) { done(); return }; val w = width.toFloat(); show(page + 1); if (w > 0) { app.translationX = w; app.animate().translationX(0f).setDuration(200).start() } }
    private val advance = Runnable { go() }
    fun back(): Boolean { if (practising) { show(page); return true }; if (page == 0) return false; show(page - 1); return true }

    private fun say(s: String) { nudge.text = s; nudge.visibility = if (s.isEmpty()) GONE else VISIBLE; if (practising) note.text = s.ifEmpty { now.note } }
    private fun win() { if (resting) return; resting = true; say(""); if (practising) note.visibility = INVISIBLE; hint.act = Do.READ; well.show(now.well); buzz(); postDelayed(advance, 1500) }

    /** How far an app has shrunk towards its place among the frames, from 0 to 1. */
    private fun shrink(f: Float) {
        val s = 1 - .56f * f; app.scaleX = s; app.scaleY = s
        app.translationX = -f * (app.width * .5f - app.width * .26f); app.translationY = -f * (app.height * .5f - app.height * .27f)
    }
    private fun grow() = app.animate().scaleX(1f).scaleY(1f).translationX(0f).translationY(0f).setDuration(180).start()
    private var y0 = 0f; private var y = 0f
    private val short = Runnable { if (!resting) { grow(); say(if (now.act == Do.UP) "Almost! Go a bit further up." else "Almost! Up first, then right.") } }

    private val edge = EdgeTouch(d, ViewConfiguration.get(ctx).scaledTouchSlop, object : EdgeTouch.On {
        override fun size() = Point(width, height)
        override fun busy() = resting
        override fun top() = now.act == Do.MENU || now.act == Do.QUICK
        override fun bottom() = now.act == Do.UP || now.act == Do.PEEK
        override fun app() = true
        override fun steal() { stolen = true }
        override fun peek() { removeCallbacks(short); say(""); hub.translationX = -width.toFloat(); hub.visibility = VISIBLE }
        override fun peekDrag(x: Float) {
            hub.translationX = (x.coerceAtLeast(0f) * 1.25f - width).coerceAtMost(0f)
            if (now.act == Do.UP) shrink(((y0 - y) / height / .5f).coerceIn(0f, 1f) * (1 + hub.translationX / width).let { 1 - it })
        }
        override fun peekEnd(open: Boolean) {
            val right = now.act == Do.PEEK && open
            hub.animate().translationX(if (right) 0f else -width.toFloat()).setDuration(180).start()
            when { right -> win(); open -> { grow(); say("That was the Hub. Go straight up this time.") }; else -> postDelayed(short, 30) }
        }
        override fun frames() {
            removeCallbacks(short)
            if (now.act == Do.UP) { val a = android.animation.ValueAnimator.ofFloat(1 - (app.scaleX - .44f) / .56f, 1f); a.duration = 180; a.addUpdateListener { shrink(it.animatedValue as Float) }; a.start(); win() }
            else say("That leaves the app. Turn right before you lift.")
        }
        override fun menu() {
            say(""); val m = AppMenu(context, context.packageName, "Clock", runCatching { context.packageManager.getApplicationIcon(CLOCK) }.recoverCatching { context.packageManager.getApplicationIcon(context.packageName) }.getOrNull(), object : AppMenu.Acts {
                override fun own() {}; override fun info() {}; override fun alerts() {}; override fun end() {}; override fun gone() { menu?.let { room.removeView(it) }; menu = null }
            }).apply { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
            this@Tour.menu?.let { room.removeView(it) }; this@Tour.menu = m; room.addView(m, fl(MATCH, MATCH))
        }
        override fun menuDrag(dy: Float) { this@Tour.menu?.drag(dy) }
        override fun menuEnd(v: Float) {
            if (now.act == Do.QUICK) { this@Tour.menu?.close(); say("That was one finger. Use two, side by side."); return }
            this@Tour.menu?.release(v); postDelayed({ if (this@Tour.menu != null) win() else if (!resting) say("Almost! Pull it down a bit further.") }, 260)
        }
        override fun menuDrop() { this@Tour.menu?.let { room.removeView(it) }; this@Tour.menu = null }
        override fun quick() { say("") }
        override fun quickDrag(dy: Float) { quick.drag(dy) }
        override fun quickEnd(v: Float) {
            if (now.act == Do.MENU) { quick.close(); say("That was two fingers. Just one this time."); return }
            quick.release(v); postDelayed({ if (quick.isOpen) win() else if (!resting) say("Almost! Pull it down a bit further.") }, 260)
        }
    })

    // The practice swipes take over from the page once they start, as the phone's do from an app.
    private var stolen = false
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (resting) return true
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { stolen = false; y0 = e.y }
        y = e.y; val was = stolen; edge.touch(e)
        if (e.actionMasked == MotionEvent.ACTION_DOWN) hint.held = true else if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) hint.held = false
        if (!stolen) { super.dispatchTouchEvent(e); return true }
        if (!was) { val c = MotionEvent.obtain(e); c.action = MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(c); c.recycle() }
        return true
    }

    /** Where the frames go, behind the app. */
    private class Slots(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E1E1E.toInt() }
        override fun onDraw(c: Canvas) { val w = width * .44f; val h = height * .44f
            for (i in 0..3) { val x = width * (if (i % 2 == 0) .26f else .74f); val y = height * (if (i < 2) .27f else .75f); c.drawRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, p) } }
    }
    /** The pretend app: a plain clock at the time it is. */
    private class Clock(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; textAlign = Paint.Align.CENTER; typeface = Ui.medium }
        private val time = java.util.Calendar.getInstance()
        override fun onDraw(c: Canvas) {
            c.drawColor(0xFF000000.toInt()); val x = width / 2f; val y = height * .46f; val r = height * .38f
            fun hand(turn: Float, from: Float, to: Float, w: Double, col: Int) { val a = turn * 2 * Math.PI - Math.PI / 2; val cs = Math.cos(a).toFloat(); val sn = Math.sin(a).toFloat(); p.color = col; p.strokeWidth = dp(w).toFloat(); c.drawLine(x + cs * r * from, y + sn * r * from, x + cs * r * to, y + sn * r * to, p) }
            p.textSize = r * .2f
            for (h in 1..12) if (h % 3 != 0) hand(h / 12f, .9f, 1f, 2.0, 0xFFDDDDDD.toInt()) else { val a = h / 12.0 * 2 * Math.PI - Math.PI / 2; p.color = -1; c.drawText("$h", x + (Math.cos(a) * r * .93).toFloat(), y + (Math.sin(a) * r * .93).toFloat() + p.textSize * .36f, p) }
            val m = time.get(java.util.Calendar.MINUTE); hand((time.get(java.util.Calendar.HOUR) + m / 60f) / 12, 0f, .45f, 3.5, -1); hand(m / 60f, 0f, .72f, 2.5, -1); hand(.18f, 0f, .85f, 1.0, Ui.ACCENT)
            p.color = Ui.ACCENT; c.drawCircle(x, y, dp(4).toFloat(), p)
        }
    }
    /** This phone, drawn small, and where the swipe goes. */
    private class Mini(ctx: Context) : View(ctx) {
        var act = Do.READ; var home = false
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
        private fun dot(c: Canvas, x: Float, y: Float, u: Float) { p.style = Paint.Style.FILL; p.color = -1; c.drawCircle(x, y, u * 7.6f, p); p.color = LIME; c.drawCircle(x, y, u * 5.6f, p) }
        private fun arrow(c: Canvas, u: Float, vararg at: Pair<Float, Float>) {
            val (x1, y1) = at[at.size - 2]; val (x2, y2) = at.last(); val dx = Math.signum(x2 - x1); val dy = Math.signum(y2 - y1)
            p.color = LIME; p.style = Paint.Style.STROKE; p.strokeWidth = u * 2.6f; c.drawPath(Path().apply { moveTo(at[0].first, at[0].second); at.drop(1).forEach { lineTo(it.first, it.second) } }, p)
            p.style = Paint.Style.FILL; c.drawPath(Path().apply { moveTo(x2 + dx * u * 10, y2 + dy * u * 10); lineTo(x2 - dy * u * 6, y2 + dx * u * 6); lineTo(x2 + dy * u * 6, y2 - dx * u * 6); close() }, p)
            dot(c, at[0].first, at[0].second, u)
        }
        override fun onDraw(c: Canvas) {
            val u = minOf(width / 104f, height / 168f); c.translate((width - 104 * u) / 2, 0f); fun r(x: Float, y: Float, w: Float, h: Float, q: Float, col: Int) { p.style = Paint.Style.FILL; p.color = col; c.drawRoundRect(x * u, y * u, (x + w) * u, (y + h) * u, q * u, q * u, p) }
            r(0f, 0f, 104f, 168f, 11f, 0xFF3A3D42.toInt()); r(1.5f, 1.5f, 101f, 165f, 10f, 0xFF1C1E21.toInt()); r(40f, 6f, 24f, 2f, 1f, 0xFF4A4D52.toInt())
            r(7f, 14f, 90f, 90f, 1f, -1)
            r(9f, 109f, 26f, 8f, 2f, 0xFF3A3D42.toInt()); r(39f, 109f, 26f, 8f, 4f, 0xFF6A6E74.toInt()); r(69f, 109f, 26f, 8f, 2f, 0xFF3A3D42.toInt())
            for (k in 0..2) for (i in 0..9) r(7.5f + i * 9f, 121f + k * 10.5f, 7.6f, 8.4f, 1.6f, 0xFF3A3D42.toInt())
            r(7.5f, 152.5f, 16.6f, 8.4f, 1.6f, 0xFF3A3D42.toInt()); r(25.5f, 152.5f, 52.6f, 8.4f, 1.6f, 0xFF3A3D42.toInt()); r(79.5f, 152.5f, 16.6f, 8.4f, 1.6f, 0xFF3A3D42.toInt())
            when (act) {
                Do.UP -> arrow(c, u, 52 * u to 104 * u, 52 * u to 58 * u)
                Do.PEEK -> arrow(c, u, 32 * u to 104 * u, 32 * u to 62 * u, 72 * u to 62 * u)
                Do.MENU -> arrow(c, u, 52 * u to 14 * u, 52 * u to 56 * u)
                Do.QUICK -> { arrow(c, u, 40 * u to 14 * u, 40 * u to 56 * u); arrow(c, u, 64 * u to 14 * u, 64 * u to 56 * u) }
                Do.READ -> if (home) dot(c, 52 * u, 113 * u, u) else { p.color = LIME; p.style = Paint.Style.STROKE; p.strokeWidth = u * 6; p.strokeCap = Paint.Cap.ROUND; c.drawPath(Path().apply { moveTo(34 * u, 60 * u); lineTo(47 * u, 73 * u); lineTo(71 * u, 45 * u) }, p) }
            }
        }
    }
    private companion object { /** The colour BB10 taught in. */ const val LIME = 0xFF96B800.toInt(); const val CLOCK = "com.android.deskclock" }
    /** The tick when a swipe works. */
    private class Well(ctx: Context) : LinearLayout(ctx) {
        private val t = ctx.label("", 16f, 0xFF262626.toInt(), Ui.medium).apply { gravity = Gravity.CENTER; accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_ASSERTIVE }
        init {
            gravity = Gravity.CENTER; background = GradientDrawable().apply { setColor(LIME) }; setPadding(dp(18), dp(12), dp(20), dp(12)); visibility = INVISIBLE
            addView(ctx.icon(R.drawable.i_check, "", 0xFF262626.toInt(), 0), lp(dp(26), dp(26))); addView(t, lp(WRAP, WRAP).apply { marginStart = dp(10) })
        }
        fun show(s: String) { t.text = s; visibility = VISIBLE; alpha = 0f; scaleX = .9f; scaleY = .9f; animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start() }
        fun hide() { animate().cancel(); visibility = INVISIBLE }
    }
    /** A fingertip that does the swipe over and over until you try it. */
    class Hint(ctx: Context) : View(ctx) {
        var act = Do.READ; set(v) { field = v; t0 = SystemClock.uptimeMillis(); invalidate() }
        var held = false; set(v) { field = v; t0 = SystemClock.uptimeMillis(); invalidate() }
        private var t0 = SystemClock.uptimeMillis()
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat() }
        private val trail = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        private fun path(): List<PointF> { val w = width.toFloat(); val h = height.toFloat(); val x = w * .72f
            return when (act) { Do.UP -> listOf(PointF(x, h), PointF(x, h * .72f)); Do.PEEK -> listOf(PointF(w * .4f, h), PointF(w * .34f, h * .78f), PointF(w * .84f, h * .78f)); Do.MENU, Do.QUICK -> listOf(PointF(x, 0f), PointF(x, h * .34f)); Do.READ -> emptyList() } }
        override fun onDraw(c: Canvas) {
            val pts = path(); if (pts.isEmpty() || held) return
            postInvalidateOnAnimation()
            val t = ((SystemClock.uptimeMillis() - t0) % 2300) / 1500f; if (t > 1.15f) return
            val k = t.coerceAtMost(1f).let { it * it * (3 - 2 * it) }; val a = (minOf(t * 8, (1.15f - t) * 7, 1f).coerceIn(0f, 1f) * 255).toInt()
            val road = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            val m = PathMeasure(road, false); val at = FloatArray(2); m.getPosTan(m.length * k, at, null); val seg = Path(); m.getSegment(m.length * (k - .45f).coerceAtLeast(0f), m.length * k, seg, true)
            for (dx in if (act == Do.QUICK) listOf(-dp(21), dp(21)) else listOf(0)) {
                c.save(); c.translate(dx.toFloat(), 0f)
                trail.strokeWidth = dp(20).toFloat(); trail.color = LIME; trail.alpha = a / 3; c.drawPath(seg, trail)
                fill.color = LIME; fill.alpha = a * 8 / 9; c.drawCircle(at[0], at[1], dp(17).toFloat(), fill); ring.color = -1; ring.alpha = a; c.drawCircle(at[0], at[1], dp(17).toFloat(), ring)
                c.restore()
            }
        }
    }
}
