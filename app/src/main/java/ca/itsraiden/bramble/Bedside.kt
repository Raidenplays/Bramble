package ca.itsraiden.bramble

import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.BatteryManager
import android.os.Bundle
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.view.*
import android.widget.*
import java.util.Calendar
import kotlin.math.*

/**
 * The bedside clock: pulled down over the lock screen, red on black so it doesn't light up a dark room. The ring and the
 * alarm fade after a few seconds, and a tap brings them back. The screen only stays on while the phone is charging.
 * While it's up the screen is at its dimmest and new messages are quiet. Alarms still ring, and so does whoever Do Not
 * Disturb lets through. On the lock screen it also comes by itself, see [Night].
 */
class Bedside(ctx: Context, private val gone: () -> Unit = {}) : FrameLayout(ctx) {
    private val face = Face(ctx)
    private val add = ctx.icon(R.drawable.i_alarm, "Alarms", -1, 6) { alarms() }.apply { setBackgroundColor(0xFF262626.toInt()) }
    private val alarm = row(ctx).apply { setPadding(dp(8), 0, dp(8), 0); setOnClickListener { alarms() } }
    private val foot = col(ctx).apply { addView(line(ctx, 0xFF262626.toInt()), lp(MATCH, 1)); addView(alarm, lp(MATCH, dp(43))) }
    private val rest = Runnable { for (v in listOf(add, foot)) v.animate().alpha(0f).setDuration(600).withEndAction { v.visibility = INVISIBLE }.start(); face.calm = true }
    private val tick = object : Runnable { override fun run() { face.invalidate(); postDelayed(this, 1000 - System.currentTimeMillis() % 1000) } }
    val isOpen get() = visibility == VISIBLE

    init {
        visibility = GONE; setBackgroundColor(0xFF000000.toInt()); isClickable = true; contentDescription = "Bedside clock. Swipe up to put it away."
        addView(face, fl(MATCH, MATCH)); addView(add, fl(dp(33), dp(33), Gravity.TOP or Gravity.END).apply { topMargin = dp(5); marginEnd = dp(5) }); addView(foot, fl(MATCH, WRAP, Gravity.BOTTOM))
    }
    private fun alarms() = Unlock.run(context) { runCatching { context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

    private fun wake() {
        removeCallbacks(rest); for (v in listOf(add, foot)) { v.animate().cancel(); v.visibility = VISIBLE; v.alpha = 1f }; face.calm = false; postDelayed(rest, 6000)
        alarm.removeAllViews(); val next = context.getSystemService(AlarmManager::class.java).nextAlarmClock
        if (next == null) alarm.addView(context.label("No alarm set", 16f, 0xFFE0E0E0.toInt()))
        else { alarm.addView(context.label(DateFormat.getTimeFormat(context).format(next.triggerTime), 16f, -1, Ui.medium)); alarm.addView(context.label(DateFormat.format("EEEE", next.triggerTime), 16f, 0xFFE0E0E0.toInt()).apply { setPadding(dp(10), 0, 0, 0) }) }
        val on = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        keepScreenOn = on != 0
    }
    /** Without a finger: from quick settings, or by itself at night. */
    fun open() { if (isOpen) return; visibility = VISIBLE; wake(); animate().cancel(); translationY = 0f; alpha = 0f; animate().alpha(1f).setDuration(700).withEndAction(null).start(); settled() }
    private fun settled() { removeCallbacks(tick); tick.run(); dim(true); Night.quiet(context, true) }
    /** Only this window, so the brightness that's been chosen is there again afterwards. */
    private fun dim(on: Boolean) {
        val to = if (on) .01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; val root = rootView; val lp = root.layoutParams as? WindowManager.LayoutParams ?: return
        if (lp.screenBrightness != to) { lp.screenBrightness = to; runCatching { context.getSystemService(WindowManager::class.java).updateViewLayout(root, lp) } }
    }
    /** Follows the finger down. */
    fun drag(dy: Float) { if (!isOpen) { visibility = VISIBLE; wake() }; animate().cancel(); translationY = (dy - height.coerceAtLeast(resources.displayMetrics.heightPixels)).coerceAtMost(0f) }
    fun release(open: Boolean) { if (open) { animate().translationY(0f).setDuration(170).withEndAction(null).start(); settled() } else shut() }
    fun shut(now: Boolean = false) {
        if (!isOpen) return; removeCallbacks(rest); removeCallbacks(tick); keepScreenOn = false; dim(false); Night.quiet(context, false); alpha = 1f; gone()
        if (now) { animate().cancel(); visibility = GONE } else animate().translationY(-height.toFloat()).setDuration(160).withEndAction { visibility = GONE }.start()
    }
    override fun onDetachedFromWindow() { removeCallbacks(rest); removeCallbacks(tick); if (isOpen) Night.quiet(context, false); super.onDetachedFromWindow() }

    private var sy = 0f; private var up = false
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { sy = e.rawY; up = false }
        if (sy - e.rawY > dp(10)) up = true
        return up
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val dy = e.rawY - sy
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> { if (-dy > dp(10)) up = true; if (up) translationY = dy.coerceAtMost(0f) }
            MotionEvent.ACTION_UP -> if (up) release(-dy < height * .15f) else wake()
            MotionEvent.ACTION_CANCEL -> release(true)
        }
        return true
    }

    private class Face(ctx: Context) : View(ctx) {
        var calm = false; set(v) { field = v; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        /** How far the rounded square's edge is in a direction, where 1 is straight across. */
        private fun reach(a: Double) = (1 / (abs(cos(a)).pow(N) + abs(sin(a)).pow(N)).pow(1 / N)).toFloat()
        override fun onDraw(c: Canvas) {
            val now = Calendar.getInstance(); val s = minOf(width, height).toFloat(); val x = width / 2f; val y = if (height > width * 1.25f) height * .42f else s * .423f; val r = s * .28f
            if (!calm) { p.style = Paint.Style.STROKE; p.strokeWidth = s * .016f; p.color = 0xFF242424.toInt(); val ring = Path(); for (k in 0..180) { val a = k * PI / 90; val q = r * 1.05f * reach(a); if (k == 0) ring.moveTo(x + q * cos(a).toFloat(), y + q * sin(a).toFloat()) else ring.lineTo(x + q * cos(a).toFloat(), y + q * sin(a).toFloat()) }; ring.close(); c.drawPath(ring, p); p.style = Paint.Style.FILL }
            p.color = RED; p.strokeCap = Paint.Cap.BUTT
            for (m in 0 until 60) {
                val a = m * PI / 30 - PI / 2; val big = m % 5 == 0; if (m % 15 == 0 || m % 30 in listOf(1, 29)) continue
                val q = r * .99f * reach(a); val l = s * if (big) .03f else .016f; p.strokeWidth = s * if (big) .011f else .0045f; val cx = cos(a).toFloat(); val cy = sin(a).toFloat()
                c.drawLine(x + q * cx, y + q * cy, x + (q - l) * cx, y + (q - l) * cy, p)
            }
            p.typeface = Ui.medium; p.textSize = s * .068f; val base = p.textSize * .36f; val o = r * .88f
            c.drawText("12", x, y - o + base, p); c.drawText("3", x + o, y + base, p); c.drawText("6", x, y + o + base, p); c.drawText("9", x - o, y + base, p)
            p.typeface = Ui.regular; p.textSize = s * .031f
            c.drawText(DateFormat.format("d EEE", now).toString().uppercase(), x + r * .45f, y + p.textSize * .36f, p)
            if (!DateFormat.is24HourFormat(context)) c.drawText(DateFormat.format("a", now).toString().uppercase(), x, y + r * .52f, p)
            fun hand(turn: Float, len: Float, w: Float, color: Int, tail: Float = 0f) { val a = turn * 2 * PI - PI / 2; val cx = cos(a).toFloat(); val cy = sin(a).toFloat(); p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = s * w
                p.color = color; c.drawLine(x - r * tail * cx, y - r * tail * cy, x + r * len * cx, y + r * len * cy, p) }
            val m = now[Calendar.MINUTE] + now[Calendar.SECOND] / 60f; val h = (now[Calendar.HOUR] + m / 60f) / 12
            hand(h, .16f, .009f, 0xFF333333.toInt()); hand(m / 60, .22f, .005f, 0xFF333333.toInt())
            fun lit(turn: Float, from: Float, to: Float, w: Float) { val a = turn * 2 * PI - PI / 2; val cx = cos(a).toFloat(); val cy = sin(a).toFloat(); p.strokeWidth = s * w; p.color = LIT; c.drawLine(x + r * from * cx, y + r * from * cy, x + r * to * cx, y + r * to * cy, p) }
            lit(h, .17f, .5f, .0115f); lit(m / 60, .23f, .75f, .0055f); hand(now[Calendar.SECOND] / 60f, .9f, .0025f, 0xFF3A3A3A.toInt(), .14f)
            p.color = 0xFF3A3A3A.toInt(); c.drawCircle(x, y, s * .0175f, p); p.color = 0xFF2A2A2A.toInt(); c.drawCircle(x, y, s * .009f, p)
        }
        private companion object { const val N = 3.6; const val RED = 0xFF7E2409.toInt(); const val LIT = 0xFFFF4F0A.toInt() }
    }
}

/** When the bedside clock comes by itself: in the evening or at night, on the charger, with an alarm set for the morning. */
object Night {
    const val ACTION = "ca.itsraiden.bramble.BEDSIDE"
    fun due(c: Context, now: Long = System.currentTimeMillis()): Boolean {
        val hour = Calendar.getInstance().apply { timeInMillis = now }[Calendar.HOUR_OF_DAY]; if (hour in 10..19) return false
        val alarm = c.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime ?: return false
        return alarm - now in 0..14 * 3600_000L && charging(c)
    }
    fun charging(c: Context) = (c.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    /** Turns Do Not Disturb on, and off again only if it was this that turned it on. Written down, in case Bramble restarts in between. */
    fun quiet(c: Context, on: Boolean) {
        val p = c.getSharedPreferences("bedside", 0); val n = c.getSystemService(NotificationManager::class.java); if (!n.isNotificationPolicyAccessGranted) return
        runCatching {
            if (on && n.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) { p.edit().putBoolean("ours", true).commit(); n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY) }
            else if (!on && p.getBoolean("ours", false)) { p.edit().remove("ours").commit(); n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL) }
        }
    }
}

/** The same clock from quick settings. On the lock screen it's the lock screen's own that opens. */
class BedsideActivity : Activity() {
    private var clock: Bedside? = null
    override fun attachBaseContext(c: Context) { super.attachBaseContext(c); c.roomier()?.let(::applyOverrideConfiguration) }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Ui.init(this); LockView.showing?.let { it.bedtime(); finish(); return }
        window.setDecorFitsSystemWindows(false); window.attributes = window.attributes.apply { screenBrightness = .01f }
        clock = Bedside(this) { finish() }.also { setContentView(it); it.open() }
    }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) window.insetsController?.run { systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsets.Type.systemBars()) } }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) clock?.shut(true) }
}
