package ca.itsraiden.bramble

import ca.itsraiden.bramble.system.R
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Knock Code, after LG's: four squares, tapped in an order only you know. To Android it's a PIN of 1 to 4, read like a page:
 * 1 and 2 on top, 3 and 4 below. So Android checks it and keeps count of wrong ones, and it can be typed too.
 */
class KnockPad @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    interface On {
        fun knock(number: Int)
        fun delete()
        fun done()
        /** Whether it takes a tap on the tick to finish. Not where the last knock does it. */
        fun needsDone(): Boolean
    }
    var on: On? = null
    var count = 0; set(v) { field = v.coerceAtLeast(0); if (v > 0) wrong = false; invalidate() }
    var wrong = false; set(v) { field = v; invalidate() }
    /** Lines and dots. White on the lock screen, dark on a light page. */
    var ink = -1; set(v) { field = v; invalidate() }
    /** Doesn't light up the square that was tapped, for anyone who has Android hide the numbers of a PIN. */
    var quiet = false
    private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val box = RectF(); private val tick = Path()
    private val lit = LongArray(4)

    init { contentDescription = context.getString(R.string.bramble_knock_title); isHapticFeedbackEnabled = true }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(resolveSize((220 * d).toInt(), w), resolveSize(((196 + STRIP) * d).toInt(), h))
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val s = minOf(w.toFloat(), h - STRIP * d, 210 * d).coerceAtLeast(0f); box.set((w - s) / 2, STRIP * d, (w + s) / 2, STRIP * d + s)
    }
    /** Which square is there, 1 to 4, or 0. */
    private fun at(x: Float, y: Float) = if (!box.contains(x, y)) 0 else 1 + (if (x > box.centerX()) 1 else 0) + (if (y > box.centerY()) 2 else 0)

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis(); val edge = if (wrong) Ui.SPARK else ink; var more = false
        p.style = Paint.Style.FILL; p.color = if (ink == -1) 0x59000000 else 0x0D000000; c.drawRoundRect(box, 2 * d, 2 * d, p)
        for (q in 0..3) { val t = (now - lit[q]) / LIGHT.toFloat(); if (lit[q] == 0L || t >= 1) continue; more = true
            val x = if (q % 2 == 0) box.left else box.centerX(); val y = if (q < 2) box.top else box.centerY(); val s = box.width() / 2; val a = 1 - t
            p.color = Ui.DEEP; p.alpha = (a * 180).toInt(); c.drawRect(x, y, x + s, y + s, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 3 * d; p.color = Ui.ACCENT; p.alpha = (a * 255).toInt(); c.drawCircle(x + s / 2, y + s / 2, (14 + 12 * t) * d, p); p.style = Paint.Style.FILL }
        p.style = Paint.Style.STROKE; p.strokeWidth = d; p.color = edge; if (!wrong) p.alpha = 153
        c.drawRoundRect(box, 2 * d, 2 * d, p); c.drawLine(box.centerX(), box.top, box.centerX(), box.bottom, p); c.drawLine(box.left, box.centerY(), box.right, box.centerY(), p)
        val y = STRIP * d / 2; p.style = Paint.Style.FILL; p.color = ink; val gap = minOf(14 * d, (box.width() - 90 * d) / (count - 1).coerceAtLeast(1))
        for (i in 0 until count) c.drawCircle(width / 2f + (i - (count - 1) / 2f) * gap, y, minOf(4 * d, gap * .4f), p)
        if (count > 0) { p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * d; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND
            // Take one back.
            val l = box.left + 6 * d; tick.rewind(); tick.moveTo(l, y); tick.lineTo(l + 6 * d, y - 6 * d); tick.lineTo(l + 20 * d, y - 6 * d); tick.lineTo(l + 20 * d, y + 6 * d); tick.lineTo(l + 6 * d, y + 6 * d); tick.close()
            tick.moveTo(l + 10 * d, y - 2.5f * d); tick.lineTo(l + 15 * d, y + 2.5f * d); tick.moveTo(l + 15 * d, y - 2.5f * d); tick.lineTo(l + 10 * d, y + 2.5f * d); c.drawPath(tick, p)
            if (on?.needsDone() == true) { val r = box.right - 24 * d; tick.rewind(); tick.moveTo(r, y); tick.lineTo(r + 6 * d, y + 6 * d); tick.lineTo(r + 18 * d, y - 6 * d); p.strokeWidth = 2 * d; p.color = Ui.ACCENT; c.drawPath(tick, p) } }
        if (more) postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val down = e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_POINTER_DOWN; if (!down) return true
        if (!isEnabled) return true
        val x = e.getX(e.actionIndex); val y = e.getY(e.actionIndex); parent?.requestDisallowInterceptTouchEvent(true)
        val q = at(x, y)
        if (q > 0) { if (!quiet) lit[q - 1] = SystemClock.uptimeMillis(); performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); on?.knock(q); invalidate() }
        else if (y < box.top && count > 0) { if (x < box.left + 50 * d) on?.delete() else if (x > box.right - 50 * d && on?.needsDone() == true) on?.done() }
        return true
    }

    companion object { private const val STRIP = 36; private const val LIGHT = 320L }
}

/** Whether a PIN is meant to be knocked, and how Android's messages about it read then. */
object Knock {
    /** In Settings.Secure. The code itself isn't kept anywhere but where Android keeps every PIN. */
    const val KEY = "bramble_knock"
    /** Four squares have fewer codes in them than ten numbers do, so it takes more of them. */
    const val LEAST = 6
    /** What to say in place of one of Android's lines about a PIN, going by that line's name. 0 to leave it. */
    @JvmStatic fun word(name: String): Int = when (name) {
        "keyguard_enter_pin", "kg_bio_try_again_or_pin" -> R.string.bramble_knock_unlock
        "kg_unlock_with_pin_or_fp" -> R.string.bramble_knock_or_finger
        "kg_wrong_pin_try_again", "kg_wrong_pin" -> R.string.bramble_knock_wrong
        "kg_prompt_reason_restart_pin" -> R.string.bramble_knock_restart
        "kg_primary_auth_locked_out_pin", "kg_bio_too_many_attempts_pin" -> R.string.bramble_knock_many
        "kg_prompt_after_user_lockdown_pin", "kg_prompt_added_security_pin", "kg_prompt_pin_auth_timeout" -> R.string.bramble_knock_security
        else -> 0
    }
}
