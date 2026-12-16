package ca.itsraiden.bramble

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class EggTest {
    private fun egg(w: Int = 720, h: Int = 720): Egg { val c = RuntimeEnvironment.getApplication(); Ui.init(c)
        return Egg(c, false).apply { measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); layout(0, 0, w, h) } }
    private fun Egg.go(s: Float) = repeat((s * 60).toInt()) { step(1 / 60f) }
    private fun Egg.snap(n: String) { val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); draw(Canvas(b)); File("build/shots").mkdirs(); File("build/shots/$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun Egg.key(k: Int) { onKeyDown(k, KeyEvent(0, k)); onKeyUp(k, KeyEvent(1, k)) }
    private fun Egg.touch(act: Int, x: Float, y: Float) = onTouchEvent(MotionEvent.obtain(0, 0, act, x, y, 0))
    private fun Egg.start() { go(3.5f); repeat(13) { key(KeyEvent.KEYCODE_SPACE); go(.1f) }; go(6f) }

    @Test fun growsAndIsPicked() {
        val e = egg(); e.go(1.2f); e.snap("egg1"); e.go(2.5f); assertEquals(Egg.Act.PICK, e.act); e.snap("egg2")
        // a tap on the berry in the middle picks exactly that one
        val y = 720 * .36f + 1.72f * 11 * 7.2f
        e.touch(0, 360f, y); e.touch(1, 360f, y); assertEquals(1, e.picked)
        repeat(6) { e.key(KeyEvent.KEYCODE_SPACE) }; e.go(.35f); assertEquals(7, e.picked); e.snap("egg3")
        repeat(6) { e.key(KeyEvent.KEYCODE_SPACE) }; e.go(6f); assertEquals(Egg.Act.READY, e.act); assertEquals(28, e.wall.size); e.snap("egg4")
    }
    @Test fun canBeWonAndLost() {
        val e = egg(); e.start(); e.key(KeyEvent.KEYCODE_SPACE); assertEquals(Egg.Act.PLAY, e.act)
        // a player who always gets there: the leaf follows the lowest dewdrop
        var shot = false; var f = 0
        while (e.level < 5 && f++ < 60 * 1200) {
            if (e.act == Egg.Act.READY) e.launch()
            e.dew.filter { it.vy > 0 }.maxByOrNull { it.y }?.let { d -> e.touch(2, d.x + (f / 37 % 7 - 3) * 12f, 600f) }
            e.step(1 / 60f); e.dew.forEach { assertTrue(it.x.isFinite() && it.y.isFinite()) }
            if (!shot && e.level == 1 && e.wall.size < 26 && e.act == Egg.Act.PLAY) { e.snap("egg5"); shot = true }
        }
        println("EGG five brambles cleared in ${f / 60}s, lives ${e.lives}, score ${e.score}")
        assertTrue("stuck at bramble ${e.level} with ${e.wall.size} left", e.level >= 5)
        val had = e.score; e.go(3f)
        // then one who walks away
        var g = 0; while (e.act != Egg.Act.OVER && g++ < 60 * 600) { if (e.act == Egg.Act.READY) e.launch(); e.touch(2, 0f, 600f); e.step(1 / 60f) }
        assertEquals(Egg.Act.OVER, e.act); assertTrue(e.best >= had); e.snap("egg6")
        e.key(KeyEvent.KEYCODE_ENTER); e.go(2f); assertEquals(0, e.score); assertEquals(3, e.lives); assertEquals(0, e.level)
    }
    @Test fun heardByTheKeyboard() {
        val e = egg(); e.start(); val m = e.paddleX
        e.onKeyDown(KeyEvent.KEYCODE_A, KeyEvent(0, KeyEvent.KEYCODE_A)); e.go(.2f); e.onKeyUp(KeyEvent.KEYCODE_A, KeyEvent(1, KeyEvent.KEYCODE_A)); assertTrue(e.paddleX < m)
        val l = e.paddleX; e.go(.2f); assertEquals(l, e.paddleX, .01f)
        e.onKeyDown(KeyEvent.KEYCODE_L, KeyEvent(0, KeyEvent.KEYCODE_L)); e.go(5f); assertTrue(e.paddleX > m && e.paddleX < 720)
    }
    @Test fun fitsATallPhoneToo() { val e = egg(1080, 2340); e.go(3.5f); e.snap("egg7"); e.start(); e.snap("egg8"); e.wall.forEach { assertTrue(it.x in 0f..1080f && it.y < e.paddleY) } }
    @Test fun opens() { val c = Robolectric.buildActivity(EggActivity::class.java).setup().get(); assertTrue(c.egg.isFocusable && c.egg.isAttachedToWindow) }

    @Test fun foundBySearching() {
        val l = Robolectric.buildActivity(TestLauncher::class.java).setup().get(); val f = LauncherActivity::class.java.getDeclaredField("search").apply { isAccessible = true }
        val v = f.get(l) as SearchView; v.open("Bramble breaker"); SearchView::class.java.getDeclaredField("first").apply { isAccessible = true }.let { (it.get(v) as () -> Unit)() }
        assertEquals(EggActivity::class.java.name, Shadows.shadowOf(l).nextStartedActivity.component!!.className)
    }
}
