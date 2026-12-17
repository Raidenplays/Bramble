package ca.itsraiden.bramble.messenger

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import android.view.View
import android.view.View.MeasureSpec.*
import android.widget.FrameLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws our own parts at the Titan's size. The page in between needs the real engine, so that only runs on a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h360dp-xhdpi", application = Application::class)
class LookTest {
    private val c = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Messenger)
    private fun shot(name: String, v: View, h: Int): Bitmap {
        v.measure(makeMeasureSpec(720, EXACTLY), makeMeasureSpec(h, EXACTLY)); v.layout(0, 0, 720, h)
        val b = Bitmap.createBitmap(720, h, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File("build/shots").mkdirs(); File("build/shots/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; return b
    }
    private fun bar(name: String, s: Screen): Bar { val b = Bar(c); b.show(s); shot(name, FrameLayout(c).apply { clipChildren = false; addView(b, FrameLayout.LayoutParams(-1, 96).apply { topMargin = 32 }) }, 128); return b }

    @Test fun bars() {
        assertEquals(View.VISIBLE, bar("bar-chat", Screen("chat", "Sam", true)).visibility)
        bar("bar-chat-empty", Screen("chat", "Sam", false)); bar("bar-list", Screen("list")); bar("bar-new", Screen("new"))
        assertEquals("no bar over Google's sign-in", View.GONE, bar("bar-google", Screen("google")).visibility)
    }
    @Test fun steps() { var went = false; val s = Steps(c) { went = true }; shot("steps", s, 672); find(s, "Sign in")!!.performClick(); assertTrue(went) }
    @Test fun icon() { shot("icon", View(c).apply { background = android.graphics.drawable.LayerDrawable(arrayOf(c.getDrawable(R.drawable.icon_back), c.getDrawable(R.drawable.icon_front))) }, 720) }
    private fun find(v: View, t: String): View? = if (v is android.widget.TextView && v.text.toString() == t) v else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), t) } }
}
