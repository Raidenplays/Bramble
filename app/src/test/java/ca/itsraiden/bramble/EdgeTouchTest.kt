package ca.itsraiden.bramble

import android.graphics.Point
import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Classic's edge gestures, on a screen the size of the Titan Pocket's. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class EdgeTouchTest {
    private val log = ArrayList<String>()
    private var app = true; private var top = true; private var bottom = true; private var busy = false
    private val on = object : EdgeTouch.On {
        override fun size() = Point(716, 720)
        override fun busy() = busy; override fun top() = top; override fun bottom() = bottom; override fun app() = app
        override fun steal() { log += "steal" }
        override fun quick() { log += "quick" }; override fun quickDrag(dy: Float) {}; override fun quickEnd(v: Float) { log += "quickEnd" }
        override fun menu() { log += "menu" }; override fun menuDrag(dy: Float) {}; override fun menuEnd(v: Float) { log += "menuEnd" }; override fun menuDrop() { log += "menuDrop" }
        override fun peek() { log += "peek" }; override fun peekDrag(x: Float) {}; override fun peekEnd(open: Boolean) { log += if (open) "hub" else "away" }
        override fun frames() { log += "frames" }; override fun lift(dx: Float, dy: Float) { far = dy }; override fun drop() { log += "drop" }
    }
    private val edge = EdgeTouch(2f, 16, on)
    private var t = 0L; private var far = 0f
    private fun ev(act: Int, vararg p: Pair<Float, Float>) {
        val pr = Array(p.size) { i -> MotionEvent.PointerProperties().apply { id = i } }; val c = Array(p.size) { i -> MotionEvent.PointerCoords().apply { x = p[i].first; y = p[i].second } }
        MotionEvent.obtain(0, t, act, p.size, pr, c, 0, 0, 1f, 1f, 0, 0, 0, 0).also { edge.touch(it); it.recycle() }; t += 12
    }
    private val second = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
    private fun one(x0: Float, y0: Float, vararg to: Pair<Float, Float>, end: Int = MotionEvent.ACTION_UP): List<String> {
        log.clear(); ev(MotionEvent.ACTION_DOWN, x0 to y0); var x = x0; var y = y0
        for ((a, b) in to) { for (i in 1..8) ev(MotionEvent.ACTION_MOVE, x + (a - x) * i / 8 to y + (b - y) * i / 8); x = a; y = b }
        ev(end, x to y); return log.toList()
    }

    @Test fun oneFingerDownIsTheAppsMenu() = assertEquals(listOf("steal", "menu", "menuEnd"), one(300f, 10f, 300f to 300f))
    @Test fun oneFingerOnHomeOrLockedIsQuickSettings() { app = false; assertEquals(listOf("steal", "quick", "quickEnd"), one(300f, 10f, 300f to 300f)) }
    @Test fun twoFingersDownIsQuickSettings() {
        ev(MotionEvent.ACTION_DOWN, 200f to 10f); ev(second, 200f to 12f, 420f to 20f)
        for (i in 1..8) ev(MotionEvent.ACTION_MOVE, 200f to 12f + i * 30, 420f to 20f + i * 30)
        ev(MotionEvent.ACTION_UP, 200f to 252f); assertEquals(listOf("steal", "quick", "quickEnd"), log)
    }
    @Test fun aLateSecondFingerStillCounts() {
        ev(MotionEvent.ACTION_DOWN, 200f to 10f); for (i in 1..4) ev(MotionEvent.ACTION_MOVE, 200f to 10f + i * 12)
        ev(second, 200f to 60f, 420f to 70f); for (i in 1..6) ev(MotionEvent.ACTION_MOVE, 200f to 60f + i * 30, 420f to 70f + i * 30)
        ev(MotionEvent.ACTION_UP, 200f to 240f); assertEquals(listOf("steal", "menu", "menuDrop", "quick", "quickEnd"), log)
    }
    @Test fun aSecondFingerLowerDownIsTheAppsOwnBusiness() {
        ev(MotionEvent.ACTION_DOWN, 200f to 10f); ev(second, 200f to 12f, 420f to 500f); for (i in 1..8) ev(MotionEvent.ACTION_MOVE, 200f to 12f + i * 30, 420f to 500f)
        ev(MotionEvent.ACTION_UP, 200f to 252f); assertEquals(emptyList<String>(), log)
    }
    @Test fun upIsActiveFrames() = assertEquals(listOf("steal", "peek", "away", "frames"), one(350f, 715f, 350f to 350f))
    @Test fun upAndAcrossIsTheHub() = assertEquals(listOf("steal", "peek", "hub"), one(350f, 715f, 350f to 500f, 640f to 490f))
    @Test fun upAndAcrossAndBackIsNothing() = assertEquals(listOf("steal", "peek", "away", "drop"), one(350f, 715f, 350f to 640f, 600f to 640f, 440f to 650f))
    @Test fun backDownAgainChangesItsMind() { assertEquals(listOf("steal", "peek", "away", "drop"), one(350f, 715f, 350f to 250f, 350f to 420f, 350f to 560f)); assertEquals(-155f, far, .5f) }
    @Test fun aPullOnTheHomeScreenIsTakenOver() {
        app = false; ev(MotionEvent.ACTION_DOWN, 350f to 300f); ev(MotionEvent.ACTION_MOVE, 350f to 340f); org.junit.Assert.assertTrue(edge.adopt()); org.junit.Assert.assertFalse(edge.adopt())
        ev(MotionEvent.ACTION_MOVE, 350f to 500f); ev(MotionEvent.ACTION_UP, 350f to 500f); assertEquals(listOf("steal", "quick", "quickEnd"), log); org.junit.Assert.assertFalse(edge.adopt())
    }
    @Test fun aFlickIsEnough() = assertEquals(listOf("steal", "peek", "away", "frames"), one(350f, 715f, 350f to 605f))
    @Test fun cancelledDoesNothing() = assertEquals(listOf("steal", "peek", "away", "drop"), one(350f, 715f, 350f to 350f, end = MotionEvent.ACTION_CANCEL))
    @Test fun elsewhereIsLeftAlone() {
        assertEquals(emptyList<String>(), one(350f, 400f, 350f to 100f)); assertEquals(emptyList<String>(), one(350f, 200f, 350f to 600f))
        assertEquals(emptyList<String>(), one(350f, 10f, 350f to 14f)); assertEquals(emptyList<String>(), one(100f, 10f, 600f to 30f)); assertEquals(emptyList<String>(), one(100f, 715f, 600f to 700f))
        busy = true; assertEquals(emptyList<String>(), one(300f, 10f, 300f to 300f)); busy = false; top = false; assertEquals(emptyList<String>(), one(300f, 10f, 300f to 300f)); bottom = false; assertEquals(emptyList<String>(), one(350f, 715f, 350f to 350f))
    }
}
