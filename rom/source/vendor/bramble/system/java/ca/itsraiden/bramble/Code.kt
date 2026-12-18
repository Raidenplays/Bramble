package ca.itsraiden.bramble

import android.animation.ObjectAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.View

/** The box a PIN goes in: a white dot for each number typed, blue round the edge once there is one, red when it was wrong. */
open class CodeField(ctx: Context) : View(ctx) {
    var count = 0; set(v) { field = v.coerceAtLeast(0); if (v > 0) wrong = false; invalidate() }
    var wrong = false; set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density; val w = width.toFloat(); val h = height.toFloat(); val e = d * if (count > 0 || wrong) 2 else 1
        p.style = Paint.Style.FILL; p.color = 0x80000000.toInt(); c.drawRoundRect(0f, 0f, w, h, 2 * d, 2 * d, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = e; p.color = if (wrong) Ui.SPARK else if (count > 0) Ui.ACCENT else 0x99FFFFFF.toInt(); c.drawRoundRect(e / 2, e / 2, w - e / 2, h - e / 2, 2 * d, 2 * d, p)
        p.style = Paint.Style.FILL; p.color = -1
        // A long PIN moves closer together, so none of it is ever out of sight.
        val gap = minOf(22 * d, (w - 28 * d) / (count - 1).coerceAtLeast(1)); val r = minOf(5.5f * d, gap * .36f); val x = w / 2 - gap * (count - 1) / 2
        for (i in 0 until count) c.drawCircle(x + gap * i, h / 2, r, p)
    }
}

/** What Android's own PIN, pattern and password screens need to look and type like the rest of BrambleOS. They still do all the checking. */
object Codes {
    /** Laid out at Bramble's size on the Titan's screen, and always light on dark, as there's a picture behind. */
    @JvmStatic fun room(c: Context, theme: Int): Context = ContextThemeWrapper(c, theme).apply {
        Ui.init(c); applyOverrideConfiguration((c.roomier() ?: Configuration()).apply { uiMode = Configuration.UI_MODE_NIGHT_YES or (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) })
    }

    /** The number on a key, whether it's a number key or a letter with one printed on it. -1 if there isn't one. */
    @JvmStatic fun digit(e: KeyEvent): Int = when (e.keyCode) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> e.keyCode - KeyEvent.KEYCODE_0
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> e.keyCode - KeyEvent.KEYCODE_NUMPAD_0
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> (e.number - '0').takeIf { it in 0..9 } ?: (e.getUnicodeChar(KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON) - '0'.code).takeIf { it in 0..9 } ?: -1
        else -> -1
    }
    /** Something you'd type, as opposed to a volume key or a shortcut. */
    @JvmStatic fun wants(e: KeyEvent) = e.isPrintingKey && !e.isCtrlPressed && !e.isMetaPressed

    private var who: Any? = null; private var to: ((KeyEvent) -> Boolean)? = null
    private val kept = ArrayDeque<KeyEvent>()
    /** Typed before there was anywhere for it to go. It's kept for a moment, in memory only, and goes in once the PIN screen is up. */
    @JvmStatic fun hold(e: KeyEvent, showing: Boolean) {
        val t = to; if (showing && t != null) { t(e); return }
        old(e.eventTime); if (kept.size < 32) kept += KeyEvent(e)
    }
    private fun old(now: Long) { while (kept.isNotEmpty() && now - kept.first().eventTime > 3000) kept.removeFirst() }
    @JvmStatic fun listen(me: Any, f: (KeyEvent) -> Boolean) { who = me; to = f; old(SystemClock.uptimeMillis()); while (kept.isNotEmpty()) f(kept.removeFirst()) }
    @JvmStatic fun forget(me: Any) { if (who === me) { who = null; to = null; kept.clear() } }

    /** No, that wasn't it. */
    @JvmStatic fun shake(v: View) { val d = 9 * v.resources.displayMetrics.density
        ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0f, -d, d, -d * .7f, d * .7f, -d * .35f, 0f).setDuration(380).start() }
}
