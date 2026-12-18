package ca.itsraiden.bramble

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/** Buttons side by side along the bottom, as holding Power shows on a BlackBerry. Up to six in a row, then two even rows. */
class PowerRow @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : ViewGroup(ctx, attrs) {
    private fun shown() = (0 until childCount).map(::getChildAt).filter { it.visibility != View.GONE }
    private fun across(n: Int) = if (n <= MOST) n.coerceAtLeast(1) else (n + 1) / ((n + MOST - 1) / MOST).coerceAtLeast(2)
    override fun onMeasure(w: Int, h: Int) {
        val v = shown(); val k = across(v.size); val width = MeasureSpec.getSize(w); val cell = minOf(width / k, dp(96))
        for (c in v) c.measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        val high = v.maxOfOrNull { it.measuredHeight } ?: 0; setMeasuredDimension(width, resolveSize(high * ((v.size + k - 1) / k), h))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val v = shown(); val k = across(v.size); val high = v.maxOfOrNull { it.measuredHeight } ?: return
        v.chunked(k).forEachIndexed { y, row -> val cell = row[0].measuredWidth; val x = (width - cell * row.size) / 2; row.forEachIndexed { i, c -> c.layout(x + cell * i, high * y, x + cell * (i + 1), high * y + c.measuredHeight) } }
    }
    private companion object { const val MOST = 6 }
}
