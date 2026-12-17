package ca.itsraiden.bramble

import android.app.Activity
import android.graphics.*
import android.os.Looper
import android.view.*
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.time.Duration

/** Takes the tour on a screen the size of the Titan Pocket's, the right way and the wrong ways. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi")
class TourTest {
    private lateinit var a: Activity; private lateinit var t: Tour; private var ended = 0; private var at = 0L
    @Before fun up() {
        a = Robolectric.buildActivity(Activity::class.java).also { it.get().setTheme(R.style.Egg) }.setup().get(); Ui.init(a); NotifStore.init(a)
        t = Tour(a, true) { ended++ }; a.setContentView(t); idle(50)
    }
    private fun idle(ms: Long) = Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun shot(n: String) { val b = Bitmap.createBitmap(716, 720, Bitmap.Config.ARGB_8888); t.draw(Canvas(b)); java.io.File("build/shots").apply { mkdirs() }.resolve("$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun ev(act: Int, vararg p: Pair<Float, Float>) {
        val pr = Array(p.size) { i -> MotionEvent.PointerProperties().apply { id = i } }; val c = Array(p.size) { i -> MotionEvent.PointerCoords().apply { x = p[i].first; y = p[i].second } }
        MotionEvent.obtain(0, at, act, p.size, pr, c, 0, 0, 1f, 1f, 0, 0, 0, 0).also { t.dispatchTouchEvent(it); it.recycle() }; at += 14
    }
    private val second = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
    private fun swipe(vararg to: Pair<Float, Float>, two: Boolean = false, mid: String? = null) {
        at += 1000; var (x, y) = to[0]; ev(MotionEvent.ACTION_DOWN, x to y); if (two) ev(second, x to y, x + 110 to y + 4)
        for ((p, q) in to.drop(1)) { val x0 = x; val y0 = y; for (i in 1..10) { x = x0 + (p - x0) * i / 10; y = y0 + (q - y0) * i / 10; if (two) ev(MotionEvent.ACTION_MOVE, x to y, x + 110 to y + 4) else ev(MotionEvent.ACTION_MOVE, x to y) } }
        mid?.let(::shot); ev(MotionEvent.ACTION_UP, x to y); idle(400)
    }
    private fun words(s: String) = ArrayList<View>().also { t.findViewsWithText(it, s, View.FIND_VIEWS_WITH_TEXT) }.firstOrNull { it.isShown }
    private fun press(s: String) { ArrayList<View>().also { t.findViewsWithText(it, s, View.FIND_VIEWS_WITH_TEXT) }.first { it.isShown && it.hasOnClickListeners() }.performClick(); idle(300) }
    private val up = arrayOf(500f to 718f, 500f to 300f); private val across = arrayOf(300f to 718f, 300f to 480f, 650f to 480f); private val down = arrayOf(400f to 4f, 400f to 330f)

    private fun tryIt() { press("Tap here to try it"); idle(700) }
    @Test fun theWholeTour() {
        shot("w0_start"); press("Start"); assertEquals(1, t.page); shot("w1_up"); tryIt(); shot("w1a_try")
        swipe(*up, mid = "w1b_half"); assertTrue(t.resting); shot("w1c_frame"); idle(1600); assertEquals(2, t.page); shot("w2_peek"); tryIt()
        swipe(*across, mid = "w2b_half"); assertTrue(t.resting); shot("w2c_hub"); idle(1600); assertEquals(3, t.page); shot("w3_menu"); tryIt()
        swipe(*down); assertTrue(t.resting); shot("w3b_menu"); idle(1600); assertEquals(4, t.page); shot("w4_quick"); tryIt(); shot("w4a_try")
        swipe(*down, two = true); assertTrue(t.resting); shot("w4b_quick"); idle(1600); assertEquals(5, t.page); shot("w5_home")
        press("Next"); shot("w6_keys"); press("Next"); shot("w8_done"); press("Finish"); assertEquals(1, ended)
    }
    @Test fun wrongSwipesSaySo() {
        t.show(1); tryIt(); swipe(*across); assertFalse(t.resting); assertNotNull(words("straight up")); shot("w7_nudge"); swipe(500f to 718f, 500f to 650f); assertNotNull(words("further up")); swipe(*down); assertFalse(t.resting); assertEquals(1, t.page)
        t.show(2); tryIt(); swipe(*up); assertFalse(t.resting); assertNotNull(words("Turn right")); t.show(3); tryIt(); swipe(*down, two = true); assertFalse(t.resting); assertNotNull(words("Just one")); idle(500); swipe(*down); assertTrue(t.resting)
        t.show(4); tryIt(); swipe(*down); assertFalse(t.resting); assertNotNull(words("Use two")); idle(500); swipe(*down, two = true); assertTrue(t.resting)
    }
    /** Trying it straight on the page counts, as people will. */
    @Test fun onThePageToo() { t.show(1); swipe(*up); assertTrue(t.resting); t.show(3); swipe(*down); assertTrue(t.resting) }
    @Test fun nobodyGetsStuck() {
        press("Start"); for (n in 2..5) { press("Skip"); assertEquals(n, t.page) }; press("Previous"); assertEquals(4, t.page); tryIt(); assertTrue(t.back()); assertEquals(4, t.page); assertNotNull(words("Tap here")); assertTrue(t.back()); assertEquals(3, t.page)
        t.show(0); assertFalse(t.back()); press("Skip tour"); assertEquals(1, ended)
    }
    @Test fun withoutTheTitansKeys() { val o = Tour(a, false) {}; assertEquals(6, o.pages.size); assertEquals("That's it!", o.pages.last().bar) }
    @Test fun swipesWaitForSetup() {
        val s = android.provider.Settings.Secure::class.java; android.provider.Settings.Secure.putInt(a.contentResolver, "user_setup_complete", 0); val f = Powers::class.java.getDeclaredField("ready").apply { isAccessible = true }; f.set(null, false)
        assertFalse(Powers.setUp(a)); android.provider.Settings.Secure.putInt(a.contentResolver, "user_setup_complete", 1); assertTrue(Powers.setUp(a))
    }
}
