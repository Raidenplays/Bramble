package ca.itsraiden.bramble.messenger

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import android.view.View
import android.view.KeyEvent
import android.view.View.MeasureSpec.*
import android.os.Looper
import org.json.JSONObject
import org.robolectric.Shadows.shadowOf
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
    private fun bar(name: String, at: String, can: Boolean = false): Bar { val b = Bar(c, {}, {}, {}, {}, {}); b.show(at, can); shot(name, FrameLayout(c).apply { clipChildren = false; addView(b, FrameLayout.LayoutParams(-1, 96).apply { topMargin = 32 }) }, 128); return b }

    @Test fun bars() {
        assertEquals(View.VISIBLE, bar("bar-chat", "chat", true).visibility)
        bar("bar-list", "list"); bar("bar-new", "new"); bar("bar-page", "page")
        assertEquals("no bar over Google's sign-in", View.GONE, bar("bar-google", "").visibility)
    }
    private val sample = JSONObject(File("src/test/said.json").readText())
    private fun settle() = shadowOf(Looper.getMainLooper()).idle()
    @Test fun list() {
        var opened = ""; val v = ChatsScreen(c, { opened = it.id }) {}; val l = Read.chats(sample.getJSONArray("chats")); v.show(l, ""); shot("chats", v, 624); settle(); shot("chats", v, 624)
        assertEquals(l.size, v.list.adapter.count); v.list.performItemClick(v.list.getChildAt(1), 1, 1); assertEquals(l[1].id, opened)
        for (k in "pri") v.key(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.keyCodeFromString(k.uppercase()), 0)); assertEquals(listOf("Priya"), (0 until v.list.adapter.count).map { (v.list.adapter.getItem(it) as Chat).name })
        assertTrue(v.clear()); assertFalse(v.clear()); assertEquals(l.size, v.list.adapter.count); assertEquals(l.map { it.copy(face = "") }, Read.chats(org.json.JSONArray(Read.keep(l))))
    }
    @Test fun chat() {
        var sent = 0; val acts = ArrayList<String>(); val v = ChatScreen(c, {}, { sent++ }, {}, { m, p, h -> acts += "${m.id}/${p?.kind}/$h" }, { acts += "again${it.n}" })
        val t = Read.talk(sample.getJSONObject("chat")); v.show(t, emptyList(), ""); shot("chat-end", v, 624); settle(); v.end(); shot("chat-end", v, 624)
        v.list.setSelection(0); shot("chat-top", v, 624)
        v.show(t.copy(typing = true), listOf(Going(1, "See you there", 0), Going(2, "And this one", 1, true)), "No connection"); v.files(2); v.box.setText("On my way"); v.end(); shot("chat-going", v, 624); settle(); shot("chat-going", v, 624)
        v.box.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); assertEquals(1, sent)
        v.box.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0, KeyEvent.META_SHIFT_ON)); assertEquals(1, sent)
        all(v, c.getString(R.string.failed)).last().performClick(); assertEquals("again2", acts.last())
        v.show(t.copy(closed = "You can't reply to this number"), emptyList(), ""); shot("chat-closed", v, 624)
    }
    @Test fun fresh() {
        val picks = ArrayList<Int>(); val typed = ArrayList<String>(); val v = NewScreen(c, { typed += it }, { picks += it }, {}, {}); val p = Read.people(sample.getJSONObject("people"))
        v.show(p); shot("new", v, 624); settle(); shot("new", v, 624); val l = list(v)!!; l.performItemClick(null, 0, 0); l.performItemClick(null, 1, 1); assertEquals(listOf(-1, 0), picks)
        v.box.setText("pr"); v.clear(); assertEquals("clearing it isn't a search", listOf("pr"), typed)
        v.show(p.copy(to = "", next = true, naming = true, picked = listOf("Sam", "Priya"))); shot("new-group", v, 624); settle(); shot("new-group", v, 624)
    }
    private fun list(v: View): android.widget.ListView? = v as? android.widget.ListView ?: (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { list(g.getChildAt(it)) } }
    /** Being passed through Google's pages on the way in isn't being signed out. */
    @Test fun stayingLinked() {
        val a = RuntimeEnvironment.getApplication(); val set = Link::class.java.getDeclaredMethod("heard", JSONObject::class.java).apply { isAccessible = true }
        Link::class.java.getDeclaredField("app").apply { isAccessible = true }.set(Link, a)
        fun at(s: String, why: String = "") = set.invoke(Link, JSONObject().put("screen", JSONObject().put("name", s).put("why", why)))
        fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        assertEquals(Link.Show.STEPS, Link.show(a)); Link.signing = true; at("signin"); assertEquals(Link.Show.PAGE, Link.show(a)); at("google"); at("pairing"); assertEquals(Link.Show.PAGE, Link.show(a))
        at("list"); assertEquals(Link.Show.OURS, Link.show(a)); assertTrue(Link.wasLinked(a)); assertFalse(Link.signing)
        for (s in listOf("wait", "signin", "google", "wait")) { at(s); pass(3000); assertEquals(s, Link.Show.OURS, Link.show(a)) }; at("list"); assertTrue(Link.wasLinked(a))
        at("google"); pass(7000); assertEquals("a password is wanted", Link.Show.PAGE, Link.show(a)); at("list")
        at("signin", "30"); pass(14000); assertTrue(Link.wasLinked(a)); pass(2000); assertFalse(Link.wasLinked(a)); assertEquals(Link.Show.STEPS, Link.show(a)); assertEquals("30", Link.lostWhy)
    }
    @Test fun steps() { var went = false; val s = Steps(c) { went = true }; shot("steps", s, 672); find(s, "Sign in")!!.performClick(); assertTrue(went) }
    @Test fun icon() { shot("icon", View(c).apply { background = android.graphics.drawable.LayerDrawable(arrayOf(c.getDrawable(R.drawable.icon_back), c.getDrawable(R.drawable.icon_front))) }, 720) }
    private fun all(v: View, t: String): List<View> = if (v is android.widget.TextView && v.text.toString() == t) listOf(v) else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it), t) } }.orEmpty()
    private fun find(v: View, t: String): View? = if (v is android.widget.TextView && v.text.toString() == t) v else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), t) } }
}
