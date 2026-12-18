package ca.itsraiden.bramble

import android.app.KeyguardManager
import android.content.*
import android.graphics.Point
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.os.UserManager
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.*
import ca.itsraiden.bramble.system.R

/** The context Bramble's own windows are drawn with. The Titan's small square screen is laid out roomier than Android has it. */
fun overContext(c: Context, type: Int = LAYER): Context = ContextThemeWrapper(
    c.createDisplayContext(c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)).createWindowContext(type, null), R.style.BrambleOver
).apply { baseContext.roomier()?.let(::applyOverrideConfiguration) }

/**
 * Everything Bramble does over other apps, run by SystemUI itself in place of Android's shade: quick settings and app menus
 * from the top edge, the Hub from the bottom one, and banners. SystemUI starts this once, and hands it notifications as they come.
 */
class SystemEdge(private val sys: Context, grab: Grab? = null) {
    private val ctx = overContext(sys)
    private val keys = sys.getSystemService(KeyguardManager::class.java)
    private val users = sys.getSystemService(UserManager::class.java)
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val looks = HomeLooks(ctx) { peek?.refresh(); banner?.let { b -> b.item?.let(b::show) } }
    private fun go(i: Intent) { runCatching { sys.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Log.w(TAG, "start", it) } }
    private val pulls = Pulls(ctx, object : Pulls.On {
        override fun name(pkg: String) = looks.name(pkg)
        override fun icon(pkg: String): Drawable? = looks.icon(pkg)
        override fun opening() { banner?.close() }
        override fun start(i: Intent) = go(i)
    })
    private var peek: Peek? = null
    private var banner: Banner? = null
    private val lift = grab?.let { Lift(it, { screen() }, ctx.resources.displayMetrics.density, ::landing) { Home.frames(sys) } }
    private fun screen() = wm.maximumWindowMetrics.bounds.let { Point(it.width(), it.height()) }
    /** Where the first Active Frame is. The home screen says once it has drawn one, and until then it's about here. */
    private fun landing() = HubLink.frame ?: screen().let { val d = ctx.resources.displayMetrics.density; val w = it.x * .44f; val t = wm.maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top + 5 * d; RectF(it.x * .05f, t, it.x * .05f + w, t + w * .62f) }

    private val edge = EdgeTouch(ctx.resources.displayMetrics.density, ViewConfiguration.get(ctx).scaledTouchSlop, object : EdgeTouch.On {
        override fun size() = screen()
        override fun busy() = pulls.up || peek != null || lift?.active == true
        override fun top() = allowed()
        // The home screen has gestures of its own down there.
        override fun bottom() = allowed() && !keys.isKeyguardLocked && users.isUserUnlocked && !Powers.homeInFront(sys)
        override fun app(): Boolean { pulls.front = if (keys.isKeyguardLocked || !users.isUserUnlocked) null else Powers.front(sys); return pulls.front != null }
        override fun steal() { watch?.steal() }
        override fun quick() = pulls.quick()
        override fun quickDrag(dy: Float) = pulls.quickDrag(dy)
        override fun quickEnd(v: Float) = pulls.quickEnd(v)
        override fun menu() = pulls.menu()
        override fun menuDrag(dy: Float) = pulls.menuDrag(dy)
        override fun menuEnd(v: Float) = pulls.menuEnd(v)
        override fun menuDrop() = pulls.dropMenu()
        override fun peek() { openPeek(); lift?.begin() }
        override fun peekDrag(x: Float) { peek?.drag(x) }
        override fun peekEnd(open: Boolean) { if (open) { peek?.open(); lift?.toHub() } else peek?.close() }
        override fun lift(dx: Float, dy: Float) { lift?.drag(dx, dy) }
        override fun drop() { lift?.drop() }
        override fun frames() { if (lift?.active == true) lift.toFrames() else Home.frames(sys) }
    })
    private var watch: Powers.Watch? = null
    private val closer = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_SCREEN_OFF) { pulls.drop(); dropPeek(); dropBanner(); lift?.drop() } else { pulls.close(); peek?.close() }
    } }
    /** Dismissed, or answered somewhere else: its banner goes too. */
    private val store = { banner?.let { b -> b.item?.let { if (NotifStore.find(it.key) == null) b.close() } }; Unit }

    /** Not during setup, where it would be a way out, and not over the tour, which teaches these very swipes. */
    private fun allowed() = Powers.setUp(sys) && !Powers.isFront(sys, "${Powers.ME}.TourActivity")

    fun start() {
        Ui.init(ctx); looks.start(); NotifStore.init(sys); HubPost.start(sys); NotifStore.listen(store); NotifStore.arrived = ::arrived
        NotifStore.told = { _, _ -> HubLink.changed(sys) }
        sys.registerReceiver(closer, IntentFilter().apply { addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS); addAction(Intent.ACTION_SCREEN_OFF) }, Context.RECEIVER_EXPORTED)
        watch = Powers.watch(edge::touch)
        HubLink.pull = { if (allowed() && !pulls.up && !edge.adopt()) openQuick() }
    }

    // ---- What SystemUI passes on. All on the main thread.
    fun connect(b: NotifStore.Backend, now: List<StatusBarNotification>, m: RankingMap?) { Incoming.reset(now, m); NotifStore.backend = b; hasHub = true }
    fun posted(n: StatusBarNotification, m: RankingMap?) { Incoming.post(n, m, fresh = hasHub); looks.fetch(n.packageName) }
    fun removed(n: StatusBarNotification) = NotifStore.drop(n.key)

    private fun arrived(i: HubItem) {
        if (keys.isKeyguardLocked || i.pkg in NotifStore.muted && !i.call || !sys.getSystemService(PowerManager::class.java).isInteractive || !Powers.setUp(sys) && !i.call) return
        if (!i.call && (HubLink.front && Powers.homeInFront(sys) || peek != null || banner?.item?.call == true)) return
        banner?.let { it.show(i); return }
        val v = Banner(ctx, { looks.icon(it.pkg) }, { looks.name(it.pkg) }, { openPeek(); peek?.open(it) }, ::dropBanner)
        val p = over("BrambleBanner").apply { height = WRAP; gravity = Gravity.TOP; flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL; y = wm.maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top }
        try { wm.addView(v, p); banner = v; v.show(i) } catch (e: RuntimeException) { Log.w(TAG, "banner", e) }
    }
    private fun dropBanner() { banner?.let { runCatching { wm.removeViewImmediate(it) } }; banner = null }

    private fun openPeek() {
        if (peek != null) return
        val p = Peek(ctx, looks, { dropPeek() }, { v -> runCatching { wm.updateViewLayout(v, over("BrambleHub", true)) } })
        try { wm.addView(p, over("BrambleHub")); peek = p } catch (e: RuntimeException) { Log.w(TAG, "peek", e) }
    }
    private fun dropPeek() { peek?.let { runCatching { wm.removeViewImmediate(it) } }; peek = null }

    fun openQuick() { if (allowed()) pulls.openQuick() }
    fun toggleQuick() { if (allowed()) pulls.toggleQuick() }
    /** Notifications live in the Hub, so that's where asking Android for its shade leads: over the app in front, or the home screen's own page of it. */
    fun openHub() {
        if (!allowed() || keys.isKeyguardLocked || !users.isUserUnlocked) return
        pulls.close(); if (Powers.homeInFront(sys)) Home.hub(sys) else { openPeek(); peek?.open() }
    }
    fun toggleHub() { if (peek != null) peek?.close() else openHub() }
    fun close() { pulls.close(); peek?.close() }

    companion object {
        private const val TAG = "BrambleEdge"
        /** Notifications are reaching the Hub, so Android needn't show banners of its own. */
        @JvmStatic @Volatile var hasHub = false; private set
    }
}
