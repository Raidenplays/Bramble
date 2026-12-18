package ca.itsraiden.bramble

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.view.*
import android.widget.FrameLayout

/** Where the parts outside the launcher get an app's name and picture. */
interface Looks { fun name(pkg: String): String; fun icon(pkg: String): Drawable? }

/** What can be asked of the home screen from outside it. */
object Home {
    const val FRAMES = "${Powers.ME}.FRAMES"; const val SEARCH = "${Powers.ME}.SEARCH"; const val HUB = "${Powers.ME}.HUB"
    private fun send(c: Context, a: String) { runCatching { c.startActivity(Intent(a).setClassName(Powers.ME, "${Powers.ME}.LauncherActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) } }
    fun frames(c: Context) = send(c, FRAMES)
    fun search(c: Context) = send(c, SEARCH)
    fun hub(c: Context) = send(c, HUB)
}

/** The Hub, sliding in over whatever app is open. */
class Peek(ctx: Context, private val looks: Looks, private val gone: (Peek) -> Unit, private val focus: (Peek) -> Unit) : FrameLayout(ctx), HubHost {
    private val side = SideMenu(ctx)
    private val hub = HubView(ctx, this)
    private val scrim = View(ctx).apply { setBackgroundColor(0x8C000000.toInt()); alpha = 0f }
    private var closing = false
    private val full get() = (if (width > 0) width else resources.displayMetrics.widthPixels).toFloat()

    init {
        addView(scrim, fl(MATCH, MATCH)); addView(hub, fl(MATCH, MATCH)); addView(side, fl(MATCH, MATCH)); hub.translationX = -full
        setOnApplyWindowInsetsListener { _, i ->
            val b = i.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()); val k = i.getInsets(WindowInsets.Type.ime())
            (hub.layoutParams as LayoutParams).apply { topMargin = b.top; bottomMargin = maxOf(b.bottom, k.bottom) }; hub.requestLayout(); i
        }
    }
    /** Straight to one message, ready for a reply. */
    fun open(i: HubItem) { open(); post { hub.openItem(i) } }
    fun drag(x: Float) { hub.translationX = (x.coerceAtLeast(0f) * 1.25f - full).coerceAtMost(0f); scrim.alpha = 1 + hub.translationX / full }
    fun open() {
        focus(this); NotifStore.markSeen()
        hub.animate().translationX(0f).setDuration(180).start(); scrim.animate().alpha(1f).setDuration(180).start()
    }
    fun close() {
        if (closing) return; closing = true
        scrim.animate().alpha(0f).setDuration(150).start(); hub.animate().translationX(-full).setDuration(150).withEndAction { gone(this) }.start()
    }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e) || e.action == KeyEvent.ACTION_DOWN && !side.isOpen && hub.key(e)
        if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) { if (side.isOpen) side.close() else if (!hub.back()) close() }
        return true
    }
    // Swiping left on the list puts it away again.
    private var sx = 0f; private var sy = 0f; private var dragging = false
    private val slop = ViewConfiguration.get(ctx).scaledPagingTouchSlop
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { sx = e.x; sy = e.y; dragging = false }
        if (e.actionMasked == MotionEvent.ACTION_MOVE && !side.isOpen && !hub.detailOpen && sx - e.x > slop && sx - e.x > Math.abs(e.y - sy) * 1.2f) dragging = true
        return dragging
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (dragging) when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> { hub.translationX = (e.x - sx).coerceAtMost(0f); scrim.alpha = 1 + hub.translationX / full }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (sx - e.x > full * .25f) close() else open()
        }
        return true
    }

    override fun leaveHub() { close(); Home.frames(context) }
    override fun menu(title: String, items: List<MenuItem>) = side.show(title, items)
    override fun launch(pkg: String) { context.packageManager.getLaunchIntentForPackage(pkg)?.let(::start) }
    override fun start(i: Intent) { close(); runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    override fun opened() = close()
    override fun search() { close(); Home.search(context) }
    override fun appName(pkg: String) = looks.name(pkg)
    override fun appIcon(pkg: String) = looks.icon(pkg)
    /** Icons that weren't ready are now. */
    fun refresh() = hub.rebuild()
}
