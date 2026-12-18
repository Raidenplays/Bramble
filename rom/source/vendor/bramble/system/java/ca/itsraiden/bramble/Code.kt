package ca.itsraiden.bramble

import android.content.Context
import android.graphics.*
import android.view.View

/** The box a PIN goes in: a white dot for each number typed, blue round the edge once there is one, red when it was wrong. */
class CodeField(ctx: Context) : View(ctx) {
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
