package ca.itsraiden.bramble

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Point
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.animation.PathInterpolator

/** The app in front while a finger has it. This is the app itself, still running, held by Android's own gesture transition. */
interface Held {
    /** Puts its top left corner at [x], [y], at [scale], showing only the top [tall] pixels of it. */
    fun place(x: Float, y: Float, scale: Float, tall: Float, round: Float, alpha: Float)
    /** Lets go, with the home screen in front or the app back where it was. */
    fun finish(home: Boolean)
}
/** Asks Android for the app in front. The answer comes on the main thread, and is null if there's nothing to hold after all. */
fun interface Grab { fun grab(ready: Ready): Boolean; fun interface Ready { fun held(h: Held?) } }

/**
 * An app being put away: it shrinks under the finger, and from there lands on its Active Frame, steps aside for the Hub,
 * or goes back to where it was.
 */
class Lift(private val grab: Grab, private val size: () -> Point, private val density: Float, private val frame: () -> RectF, private val plain: () -> Unit) {
    private enum class To { FRAMES, HUB, BACK }
    private val ui = Handler(Looper.getMainLooper())
    private var held: Held? = null; private var to: To? = null; private var turn = 0
    private var x = 0f; private var y = 0f; private var k = 1f; private var tall = 0f; private var round = 0f; private var alpha = 1f
    private var dx = 0f; private var up = 0f
    /** 0 as Android hands the app over, 1 once it has caught up with the finger. */
    private var grip = 0f
    private var anim: ValueAnimator? = null
    var active = false; private set

    /** False if this can't be done, and the swipe has to manage without it. */
    fun begin(): Boolean {
        if (active) return false
        val mine = ++turn; held = null; to = null; tooLate = false; grip = 0f; dx = 0f; up = 0f
        active = true
        val ok = grab.grab { h -> if (mine == turn) got(h) else h?.finish(tooLate) }
        if (!ok) { active = false; return false }
        return true
    }
    /** The finger has gone. Android still has a moment to hand the app over, and then nothing waits on it any longer. */
    private fun soon() { val mine = turn; ui.postDelayed({ if (mine == turn && held == null && active) { tooLate = to == To.FRAMES; done(); if (tooLate) plain() } }, WAIT) }
    private var tooLate = false
    private fun got(h: Held?) {
        if (h == null) { val had = held != null; anim?.cancel(); held = null; if (active) { if (!had && to == To.FRAMES) plain(); done() }; return }
        if (!active) { h.finish(false); return }
        held = h; rest()
        when (to) {
            null -> run(0f, 1f, CATCH) { grip = it; follow() }
            To.FRAMES -> land(); else -> back(0)
        }
    }
    private fun done() { active = false; held = null; turn++ }

    private fun rest() { x = 0f; y = 0f; k = 1f; tall = size().y.toFloat(); round = 0f; alpha = 1f }
    private fun put() { held?.place(x, y, k, tall, round, alpha) }

    fun drag(dx: Float, dy: Float) { this.dx = dx; up = (-dy).coerceAtLeast(0f); if (held != null && to == null) follow() }
    private fun follow() {
        val s = size(); val p = (up / (s.y * REACH)).coerceIn(0f, 1f); val ease = 1 - (1 - p) * (1 - p)
        val want = 1 - (1 - SMALL) * ease
        k = 1 - (1 - want) * grip
        // Its foot stays with the finger, as if that were holding it there.
        val foot = s.y - up * .85f * grip
        x = (s.x - s.x * k) / 2 + dx * grip * ease.coerceAtLeast(.35f); y = (foot - s.y * k).coerceAtLeast(-s.y * k * .2f)
        tall = s.y.toFloat(); round = CORNER * density * ease * grip; alpha = 1f
        put()
    }

    fun toFrames() { if (!active || to != null) return; to = To.FRAMES; if (held != null) land() else soon() }
    /** The Hub is coming in over it, so it only has to be back in place by the time anyone can see it again. */
    fun toHub() { if (!active || to != null) return; to = To.HUB; if (held != null) back(HUB_IN) else soon() }
    fun drop() { if (!active || to != null) return; to = To.BACK; if (held != null) back(0) else soon() }

    private fun land() {
        val s = size(); val f = frame(); val k1 = f.width() / s.x
        move(f.left, f.top, k1, (f.height() / k1).coerceAtMost(s.y.toFloat()), LAND, 0) { p -> if (p > .8f) alpha = 1 - (p - .8f) / .2f }
    }
    private fun back(wait: Long) {
        // Behind the Hub nobody sees it go back, so there it does that in one step.
        if (wait > 0) { ui.postDelayed({ if (to == To.HUB && held != null) { rest(); put(); end() } }, wait); return }
        move(0f, 0f, 1f, size().y.toFloat(), BACK, 0) {}
    }
    private fun move(x1: Float, y1: Float, k1: Float, tall1: Float, ms: Long, wait: Long, also: (Float) -> Unit) {
        val x0 = x; val y0 = y; val k0 = k; val t0 = tall; val r0 = round
        run(0f, 1f, ms, wait, ::end) { p -> x = x0 + (x1 - x0) * p; y = y0 + (y1 - y0) * p; k = k0 + (k1 - k0) * p; tall = t0 + (tall1 - t0) * p; round = r0 * (1 - p); also(p); put() }
    }
    private fun end() { val h = held ?: return; val home = to == To.FRAMES; done(); h.finish(home) }

    private fun run(a: Float, b: Float, ms: Long, wait: Long = 0, then: (() -> Unit)? = null, step: (Float) -> Unit) {
        anim?.cancel(); val mine = turn
        anim = ValueAnimator.ofFloat(a, b).apply {
            duration = ms; startDelay = wait; interpolator = EASE
            addUpdateListener { if (mine == turn) step(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var stopped = false
                override fun onAnimationCancel(x: Animator) { stopped = true }
                override fun onAnimationEnd(x: Animator) { if (!stopped && mine == turn) then?.invoke() }
            })
            start()
        }
    }
    companion object {
        /** How much of the screen's height the finger travels for the app to get as small as it goes, and how small that is. */
        private const val REACH = .6f; private const val SMALL = .46f
        private const val CORNER = 6f
        private const val CATCH = 110L; private const val LAND = 260L; private const val BACK = 200L; private const val HUB_IN = 200L; private const val WAIT = 900L
        private val EASE = PathInterpolator(.2f, 0f, 0f, 1f)
    }
}
