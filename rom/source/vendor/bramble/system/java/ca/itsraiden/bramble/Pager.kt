package ca.itsraiden.bramble

import android.animation.ValueAnimator
import android.content.Context
import android.view.*
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.roundToInt

/** Sideways pages that follow the finger: Hub, Active Frames, then the app pages. */
class Pager(ctx: Context) : ViewGroup(ctx) {
    var onScroll: (Float) -> Unit = {}
    var onSettle: (Int) -> Unit = {}
    var page = 0; private set
    val position get() = if (width == 0) page.toFloat() else scrollX / width.toFloat()
    private val slop = ViewConfiguration.get(ctx).scaledPagingTouchSlop
    private var sx = 0f; private var sy = 0f; private var start = 0; private var dragging = false
    private var vt: VelocityTracker? = null
    private var anim: ValueAnimator? = null

    override fun onMeasure(w: Int, h: Int) {
        val ww = MeasureSpec.getSize(w); val hh = MeasureSpec.getSize(h); setMeasuredDimension(ww, hh)
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(ww, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(hh, MeasureSpec.EXACTLY))
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) getChildAt(i).layout(i * (r - l), 0, (i + 1) * (r - l), b - t)
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { if (w != ow) { scrollTo(page * w, 0); onScroll(page.toFloat()) } }

    fun go(p: Int, smooth: Boolean = true) {
        val to = p.coerceIn(0, (childCount - 1).coerceAtLeast(0)); page = to
        anim?.cancel(); anim = null
        if (!smooth || width == 0 || scrollX == to * width) { scrollTo(to * width, 0); onScroll(to.toFloat()); onSettle(to); return }
        val left = abs(scrollX - to * width) / width.toFloat()
        anim = ValueAnimator.ofInt(scrollX, to * width).apply {
            duration = (140 + 160 * left.coerceAtMost(1f)).toLong(); interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { scrollTo(it.animatedValue as Int, 0); onScroll(position); if (it.animatedFraction == 1f) onSettle(page) }
            start()
        }
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sx = e.x; sy = e.y; start = scrollX; vt?.recycle(); vt = VelocityTracker.obtain().also { it.addMovement(e) }
                dragging = anim?.isRunning == true && abs(scrollX - page * width) > dp(24)
                if (dragging) anim?.cancel()
                return dragging
            }
            MotionEvent.ACTION_MOVE -> {
                vt?.addMovement(e); val dx = e.x - sx
                val room = if (dx > 0) scrollX > 0 else scrollX < (childCount - 1) * width
                if (room && abs(dx) > slop && abs(dx) > abs(e.y - sy) * 1.2f) {
                    anim?.cancel(); dragging = true; start = scrollX; sx = e.x; parent.requestDisallowInterceptTouchEvent(true); return true
                }
            }
        }
        return false
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        vt?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(e.x - sx) > slop && abs(e.x - sx) > abs(e.y - sy) * 1.2f) { dragging = true; sx = e.x; start = scrollX; parent.requestDisallowInterceptTouchEvent(true) }
                if (dragging) { scrollTo((start + sx - e.x).roundToInt().coerceIn(0, (childCount - 1) * width), 0); onScroll(position) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                dragging = false; vt?.computeCurrentVelocity(1000); val v = vt?.xVelocity ?: 0f
                val p = position
                go(when {
                    e.actionMasked == MotionEvent.ACTION_CANCEL -> page
                    v < -dp(350) -> kotlin.math.floor(p).toInt() + 1
                    v > dp(350) -> kotlin.math.ceil(p).toInt() - 1
                    else -> p.roundToInt()
                }.coerceIn(page - 1, page + 1))
            }
        }
        return true
    }
}
