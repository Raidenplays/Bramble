package ca.itsraiden.bramble

import ca.itsraiden.bramble.system.R
import android.content.Context
import android.graphics.drawable.Drawable
import android.view.*
import android.widget.*

/**
 * One finger down from the top of an app, as on BB10: that app's name and what can be done with it.
 * "Menu" opens whatever menu the app has of its own.
 */
class AppMenu(ctx: Context, val pkg: String, name: String, icon: Drawable?, private val acts: Acts) : FrameLayout(ctx) {
    interface Acts { fun own(); fun info(); fun alerts(); fun end(); fun gone() }
    private val scrim = View(ctx).apply { setBackgroundColor(0x8C000000.toInt()); alpha = 0f; contentDescription = "Close"; setOnClickListener { close() } }
    private val sheet = col(ctx).apply {
        setBackgroundColor(0xFF262626.toInt()); isClickable = true
        addView(row(ctx).apply {
            setPadding(dp(12), 0, dp(12), 0)
            addView(ImageView(ctx).apply { setImageDrawable(icon) }, lp(dp(26), dp(26)))
            addView(ctx.label(name, 17f, lines = 1).apply { setPadding(dp(10), 0, 0, 0) }, lp(0, WRAP, 1f))
        }, lp(MATCH, dp(40)))
        addView(line(ctx, 0xFF3E3E3E.toInt()), lp(MATCH, 1))
        addView(row(ctx).apply {
            fun item(res: Int, t: String, f: () -> Unit) = addView(col(ctx).apply {
                gravity = Gravity.CENTER; background = Ui.pressable(); contentDescription = t
                addView(ctx.icon(res, "", pad = 0), lp(dp(26), dp(26))); addView(ctx.label(t, 12.5f, lines = 1).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) }, lp(MATCH, WRAP))
                setOnClickListener { close(f) }
            }, lp(0, MATCH, 1f))
            item(R.drawable.i_menu, "Menu") { acts.own() }; item(R.drawable.i_bell, "Notifications") { acts.alerts() }
            item(R.drawable.i_info, "App info") { acts.info() }; item(R.drawable.i_close, "Close app") { acts.end() }
        }, lp(MATCH, dp(72)))
        addView(line(ctx, Ui.ACCENT), lp(MATCH, dp(2)))
    }
    private val high by lazy { (dp(40) + 1 + dp(72) + dp(2)).toFloat() }
    private var closing = false

    init { addView(scrim, fl(MATCH, MATCH)); addView(sheet, fl(MATCH, WRAP)); sheet.translationY = -high }
    fun inset(top: Int) = setPadding(0, top, 0, 0)
    /** Follows the finger: [dy] is how far it has been pulled. */
    fun drag(dy: Float) { if (!closing) { sheet.animate().cancel(); sheet.translationY = (dy - high).coerceIn(-high, 0f); scrim.alpha = 1 + sheet.translationY / high } }
    fun release(velocity: Float) { if (velocity > dp(250) || velocity > -dp(250) && sheet.translationY > -high * .6f) open() else close() }
    fun open() { if (closing) return; sheet.animate().translationY(0f).setDuration(150).start(); scrim.animate().alpha(1f).setDuration(150).start() }
    /** [then] runs once this is out of the way, because the app has to be in front again to get its own menu key. */
    fun close(then: () -> Unit = {}) {
        if (closing) return; closing = true
        scrim.animate().alpha(0f).setDuration(130).start(); sheet.animate().translationY(-high).setDuration(130).withEndAction { acts.gone(); then() }.start()
    }

    private var sy = 0f; private var pulling = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { sy = e.y; pulling = false }
        if (e.actionMasked == MotionEvent.ACTION_MOVE && sy - e.y > slop) pulling = true
        return pulling
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (pulling) when (e.actionMasked) { MotionEvent.ACTION_MOVE -> drag(high + e.y - sy); MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release(if (sy - e.y > high * .3f) -dp(400).toFloat() else 0f) }
        return true
    }
}

/**
 * Reads the Classic's edge gestures out of every touch on the screen:
 * up from the bottom for Active Frames, up and to the right to look in on the Hub, one finger down from the top for the
 * app's menu, two for quick settings.
 */
class EdgeTouch(private val d: Float, private val slop: Int, private val on: On) {
    interface On {
        fun size(): android.graphics.Point
        /** Whether something of ours is already up, and takes its own touches. */
        fun busy(): Boolean
        /** Bramble has taken over the pull-down, so the top edge is ours. */
        fun top(): Boolean
        fun bottom(): Boolean
        /** An app is in front that a menu can be about. If not, one finger gets quick settings as well. */
        fun app(): Boolean
        fun steal()
        fun quick(); fun quickDrag(dy: Float); fun quickEnd(v: Float)
        fun menu(); fun menuDrag(dy: Float); fun menuEnd(v: Float); fun menuDrop()
        fun peek(); fun peekDrag(x: Float); fun peekEnd(open: Boolean)
        fun frames()
        /** Where the finger has got to on the way up from the bottom edge, and that it let go without choosing anything. */
        fun lift(dx: Float, dy: Float) {}
        fun drop() {}
    }
    private enum class Mode { NONE, TOP, BOTTOM, QUICK, MENU, PEEK, IGNORE }
    private var mode = Mode.NONE; private var two = false
    private var sx = 0f; private var sy = 0f; private var vt: VelocityTracker? = null

    private var down = false; private var lastY = 0f
    /** The home screen felt a pull on its way down, so quick settings follows that finger from here. False if it has already gone. */
    fun adopt(): Boolean {
        if (!down || mode != Mode.IGNORE || on.busy()) return false
        on.steal(); on.quick(); sy = lastY; mode = Mode.QUICK; return true
    }
    fun touch(e: MotionEvent) {
        val b = on.size(); val x = e.rawX; val y = e.rawY; lastY = y
        if (e.actionMasked == MotionEvent.ACTION_DOWN) down = true else if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) down = false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sx = x; sy = y; two = false; vt?.recycle(); vt = VelocityTracker.obtain().also { it.addMovement(e) }
                mode = when { on.busy() -> Mode.IGNORE; y < TOP * d && on.top() -> Mode.TOP; y > b.y - BOTTOM * d && on.bottom() -> Mode.BOTTOM; else -> Mode.IGNORE }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Two fingers never land at quite the same moment, so the second can still change a menu into quick settings.
                val near = e.getY(e.actionIndex) < SECOND * d && y - sy < LATE * d
                if (mode == Mode.TOP) { if (near) two = true else mode = Mode.IGNORE }
                else if (mode == Mode.MENU && near) { on.menuDrop(); on.quick(); mode = Mode.QUICK }
                else if (mode == Mode.BOTTOM) mode = Mode.IGNORE
            }
            MotionEvent.ACTION_MOVE -> {
                vt?.addMovement(e); val dx = x - sx; val dy = y - sy
                if (mode == Mode.TOP && dy > slop && dy > Math.abs(dx)) { on.steal(); if (two || !on.app()) { on.quick(); mode = Mode.QUICK } else { on.menu(); mode = Mode.MENU } }
                if (mode == Mode.BOTTOM) { if (-dy > slop * 2) { on.steal(); on.peek(); mode = Mode.PEEK } else if (Math.abs(dx) > slop * 3) mode = Mode.IGNORE }
                when (mode) { Mode.QUICK -> on.quickDrag(dy); Mode.MENU -> on.menuDrag(dy); Mode.PEEK -> { on.peekDrag(dx - 24 * d); on.lift(dx, dy) }; else -> {} }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                vt?.computeCurrentVelocity(1000); val vx = vt?.xVelocity ?: 0f; val vy = vt?.yVelocity ?: 0f
                when (mode) {
                    Mode.QUICK -> on.quickEnd(vy); Mode.MENU -> on.menuEnd(vy)
                    Mode.PEEK -> {
                        val over = x - sx; val stopped = e.actionMasked == MotionEvent.ACTION_CANCEL
                        val open = !stopped && (over > b.x * .3f || over > 40 * d && vx > 500 * d)
                        // A quick flick is enough, and one back down at the end changes its mind.
                        val away = vy < 500 * d && (sy - y > b.y * .16f || sy - y > 24 * d && vy < -500 * d)
                        on.peekEnd(open); if (!open) { if (!stopped && over < 40 * d && away) on.frames() else on.drop() }
                    }
                    else -> {}
                }
                mode = Mode.NONE
            }
        }
    }
    private companion object { const val TOP = 28; const val BOTTOM = 22; const val SECOND = 110; const val LATE = 70 }
}
