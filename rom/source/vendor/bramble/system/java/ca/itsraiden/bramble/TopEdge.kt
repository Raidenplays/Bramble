package ca.itsraiden.bramble

import android.app.KeyguardManager
import android.content.*
import android.graphics.Point
import android.graphics.drawable.Drawable
import android.hardware.display.DisplayManager
import android.util.Log
import android.view.*
import ca.itsraiden.bramble.system.R

/** The context Bramble's own windows are drawn with. The Titan's small square screen is laid out roomier than Android has it. */
fun overContext(c: Context, type: Int = LAYER): Context = ContextThemeWrapper(
    c.createDisplayContext(c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)).createWindowContext(type, null), R.style.BrambleOver
).apply { baseContext.roomier()?.let(::applyOverrideConfiguration) }

/**
 * The top edge of the screen, run by SystemUI itself: quick settings and app menus, in place of Android's shade.
 * SystemUI starts this once and it stays for as long as the phone is on.
 */
class TopEdge(private val sys: Context) {
    private val ctx = overContext(sys)
    private val keys = sys.getSystemService(KeyguardManager::class.java)
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val pulls = Pulls(ctx, object : Pulls.On {
        override fun name(pkg: String) = runCatching { sys.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)
        override fun icon(pkg: String): Drawable? = runCatching { sys.packageManager.getApplicationIcon(pkg) }.getOrNull()
        override fun start(i: Intent) { runCatching { sys.startActivity(i) }.onFailure { Log.w(TAG, "start", it) } }
    })
    private val edge = EdgeTouch(ctx.resources.displayMetrics.density, ViewConfiguration.get(ctx).scaledTouchSlop, object : EdgeTouch.On {
        override fun size() = wm.maximumWindowMetrics.bounds.let { Point(it.width(), it.height()) }
        override fun busy() = pulls.up
        override fun top() = allowed()
        override fun bottom() = false
        override fun app(): Boolean { pulls.front = if (keys.isKeyguardLocked) null else Powers.front(sys); return pulls.front != null }
        override fun steal() { watch?.steal() }
        override fun quick() = pulls.quick()
        override fun quickDrag(dy: Float) = pulls.quickDrag(dy)
        override fun quickEnd(v: Float) = pulls.quickEnd(v)
        override fun menu() = pulls.menu()
        override fun menuDrag(dy: Float) = pulls.menuDrag(dy)
        override fun menuEnd(v: Float) = pulls.menuEnd(v)
        override fun menuDrop() = pulls.dropMenu()
        override fun peek() {}
        override fun peekDrag(x: Float) {}
        override fun peekEnd(open: Boolean) {}
        override fun frames() {}
    })
    private var watch: Powers.Watch? = null
    private val closer = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_SCREEN_OFF) pulls.drop() else pulls.close() } }

    /** Not during setup, where it would be a way out, and not over the tour, which teaches this very swipe. */
    private fun allowed() = Powers.setUp(sys) && !Powers.isFront(sys, "${Powers.ME}.TourActivity")

    fun start() {
        Ui.init(ctx)
        sys.registerReceiver(closer, IntentFilter().apply { addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS); addAction(Intent.ACTION_SCREEN_OFF) }, Context.RECEIVER_EXPORTED)
        watch = Powers.watch(edge::touch)
    }
    fun openQuick() { if (allowed()) pulls.openQuick() }
    fun toggleQuick() { if (allowed()) pulls.toggleQuick() }
    /** Notifications live in the Hub, so that's where asking Android for its shade leads. */
    fun openHub() {
        if (!allowed() || keys.isKeyguardLocked) return
        pulls.close(); runCatching { sys.startActivity(Intent("${Powers.ME}.HUB").setClassName(Powers.ME, "${Powers.ME}.LauncherActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }.onFailure { Log.w(TAG, "hub", it) }
    }
    fun close() = pulls.close()
    private companion object { const val TAG = "BrambleTop" }
}
