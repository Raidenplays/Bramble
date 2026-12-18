package ca.itsraiden.bramble

import android.app.KeyguardManager
import android.app.Service
import android.content.*
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.util.Log
import android.view.*
import android.widget.FrameLayout

/**
 * SystemUI keeps this bound for as long as the phone is on, because Bramble is its app switcher.
 * It answers the app switch key, owns the pull-down, and lets the Hub be peeked at from any app.
 */
class SwitcherService : Service() {
    private val ui = Handler(Looper.getMainLooper())
    private var edges: Edges? = null
    /** What SystemUI last said is on screen. */
    private var screen = 0L

    /** SystemUI's side is an AIDL interface that apps can't see, so read the few messages that matter by number. */
    private val binder = object : Binder() {
        init { attachInterface(null, FACE) }
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) { reply?.writeString(FACE); return true }
            if (code !in FIRST_CALL_TRANSACTION..LAST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
            data.enforceInterface(FACE)
            when (code) {
                TOGGLE -> ui.post { if (!locked()) LauncherActivity.toggleFrames(this@SwitcherService) }
                SHOWN -> ui.post { if (!locked()) LauncherActivity.showFrames(this@SwitcherService) }
                STATE -> { val f = data.readLong(); if (data.readInt() == Display.DEFAULT_DISPLAY) ui.post { screen = f; edges?.state(f) } }
                UNBIND -> {
                    // It waits for an answer before it will connect again.
                    val done = data.readStrongBinder()
                    ui.post { stopEdges(); answer(done) }
                }
            }
            return true
        }
    }
    /** Or not set up yet: nothing may open over the setup screens. */
    private fun locked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked || !Powers.setUp(this)
    private fun answer(b: IBinder?) {
        b ?: return; val p = Parcel.obtain()
        try { p.writeInterfaceToken("android.os.IRemoteCallback"); p.writeInt(0); b.transact(1, p, null, IBinder.FLAG_ONEWAY) } catch (e: RemoteException) { Log.w("Switcher", "unbind", e) } finally { p.recycle() }
    }

    override fun onBind(i: Intent): IBinder { ui.post { startEdges() }; return binder }
    override fun onRebind(i: Intent) { ui.post { startEdges() } }
    override fun onUnbind(i: Intent): Boolean { stopEdges(); return true }
    override fun onDestroy() { stopEdges(); super.onDestroy() }

    private fun startEdges() { if (edges == null && Powers.switcher(this)) edges = Edges(this).also { it.start(); it.state(screen) } }
    private fun stopEdges() { edges?.stop(); edges = null }

    companion object {
        // Checked against LineageOS 23.2 (Android 16 QPR2) for the Titan Pocket.
        private const val FACE = "com.android.systemui.shared.recents.ILauncherProxy"
        private const val TOGGLE = 7
        private const val SHOWN = 8
        private const val STATE = 17
        private const val UNBIND = 36
    }
}

/** Stands in for Android's shade over every app: the edge gestures, quick settings, the Hub and banners. */
class Edges(private val svc: Service) {
    private val keys = svc.getSystemService(KeyguardManager::class.java)
    private val ctx = ContextThemeWrapper(svc.createDisplayContext(svc.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)).createWindowContext(LAYER, null), R.style.Launcher).apply { baseContext.roomier()?.let(::applyOverrideConfiguration) }
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val d = ctx.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var watch: Powers.Watch? = null
    /** SystemUI has its own of these from BrambleOS 1.2 on. Anywhere else, Bramble brings them. */
    private val topBuiltIn by lazy { Powers.inSystemUi(svc, "top") }
    private val hubBuiltIn by lazy { Powers.inSystemUi(svc, "hub") }
    private val lockBuiltIn by lazy { Powers.inSystemUi(svc, "lock") }
    private val volumeBuiltIn by lazy { Powers.inSystemUi(svc, "volume") }
    private val pulls by lazy { Pulls(ctx, object : Pulls.On {
        override fun name(pkg: String) = look.name(pkg)
        override fun icon(pkg: String) = look.icon(pkg)
        override fun opening() { banner?.close() }
        override fun start(i: Intent) { runCatching { svc.startActivity(i) }.onFailure { Log.w("Edges", "menu", it) } }
    }) }
    private var peek: Peek? = null

    private val unlockedOnce get() = svc.getSystemService(UserManager::class.java).isUserUnlocked
    private val store = { shade() }
    private val closer = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { pulls.close(); peek?.close(); if (i.action == Intent.ACTION_SCREEN_OFF) { if (!volumeBuiltIn) volume.view?.close(); if (!lockBuiltIn) lock.screenOff() } } }
    /** Follows the phone being locked. Sits below quick settings, which open on top of it. */
    val lock: Lock by lazy { Lock(ctx, { wm.addView(it, params(false).apply { title = "BrambleLock"; format = PixelFormat.OPAQUE; Powers.lockTimeout(this) }) }, { wm.removeViewImmediate(it) }, { v, a ->
        val p = v.layoutParams as WindowManager.LayoutParams; val through = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        p.alpha = a; p.flags = if (a < 1f) p.flags or through else p.flags and through.inv(); wm.updateViewLayout(v, p)
    }) }

    fun state(f: Long) { if (!lockBuiltIn) lock.state(f) }

    private val volume: Volume by lazy { Volume(ctx, { v ->
        wm.addView(v, params(false).apply {
            title = "BrambleVolume"; width = (minOf(wm.maximumWindowMetrics.bounds.width(), wm.maximumWindowMetrics.bounds.height()) * .875f).toInt().coerceAtMost((380 * d).toInt()); height = WRAP; gravity = Gravity.CENTER
            flags = (flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH) and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv()
        }) }, { wm.removeViewImmediate(it) }) }

    /** Android connects before the phone's first unlock, when Bramble's own files can't be read yet. */
    private val unlocked = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = ready() }
    private var isReady = false

    fun start() {
        Ui.init(ctx); Unlock.other = UnlockActivity::ask; shade()
        svc.registerReceiver(closer, IntentFilter().apply { addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS); addAction(Intent.ACTION_SCREEN_OFF) }, Context.RECEIVER_EXPORTED)
        if (!topBuiltIn || !hubBuiltIn) watch = Powers.watch { edge.touch(it) }; if (!lockBuiltIn) lock.start(); if (!volumeBuiltIn) volume.start()
        if (svc.getSystemService(UserManager::class.java).isUserUnlocked) ready() else svc.registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_UNLOCKED), Context.RECEIVER_EXPORTED)
    }
    private fun ready() {
        if (isReady) return
        MusicKeys.apply(svc); svc.contentResolver.registerContentObserver(Settings.Secure.getUriFor(MusicKeys.KEY), false, music); NotifStore.init(svc); if (hubBuiltIn) HubMirror.start(svc); SystemFeed.start(svc); NotifStore.arrived = ::arrived; NotifStore.listen(store)
        // Long enough to connect. If it hasn't by then, Android's shade comes back instead of notifications going missing.
        ui.postDelayed({ isReady = true; shade(); if (!volumeBuiltIn) volume.start() }, 4000)
    }
    fun stop() {
        if (!volumeBuiltIn) volume.stop(); Powers.volumeHeld(svc, null); if (!lockBuiltIn) lock.stop(); watch?.stop(); watch = null; NotifStore.unlisten(store); NotifStore.arrived = {}; ui.removeCallbacksAndMessages(null); SystemFeed.stop()
        runCatching { svc.unregisterReceiver(closer) }; runCatching { svc.unregisterReceiver(unlocked) }; runCatching { svc.contentResolver.unregisterContentObserver(music) }; if (!hubBuiltIn) Powers.blockShade(svc, false); blocked = false
        pulls.drop(); dropBanner(); peek?.let { runCatching { wm.removeViewImmediate(it) } }; peek = null
    }
    private val ui = Handler(Looper.getMainLooper())
    private val music = object : android.database.ContentObserver(ui) { override fun onChange(self: Boolean) = MusicKeys.apply(svc) }

    private var blocked: Boolean? = null
    private fun shade() {
        // SystemUI knows for itself when it has the Hub.
        if (hubBuiltIn) return
        val b = !isReady || NotifStore.backend != null; if (b != blocked) { blocked = b; Powers.blockShade(svc, b) }
        // Gone from the Hub, or answered: the banner goes too.
        banner?.let { v -> v.item?.let { if (NotifStore.find(it.key) == null) v.close() } }
    }

    private var banner: Banner? = null
    private fun arrived(i: HubItem) {
        if (hubBuiltIn || blocked != true || keys.isKeyguardLocked || i.pkg in NotifStore.muted && !i.call || !svc.getSystemService(PowerManager::class.java).isInteractive) return
        if (!i.call && (LauncherActivity.hubInFront || peek != null || banner?.item?.call == true)) return
        banner?.let { it.show(i); return }
        val v = Banner(ctx, { look.icon(it.pkg) }, { look.name(it.pkg) }, { openPeek(); peek?.open(it) }, ::dropBanner)
        val p = params(false).apply { height = WRAP; gravity = Gravity.TOP; flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL; y = wm.maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top }
        try { wm.addView(v, p); banner = v; v.show(i) } catch (e: RuntimeException) { Log.w("Edges", "banner", e) }
    }
    private fun dropBanner() { banner?.let { runCatching { wm.removeViewImmediate(it) } }; banner = null }
    private val look = Look(ctx)

    private val edge by lazy { EdgeTouch(d, slop, object : EdgeTouch.On {
        override fun size() = wm.maximumWindowMetrics.bounds.let { android.graphics.Point(it.width(), it.height()) }
        override fun busy() = !Powers.setUp(svc) || TourActivity.inFront || pulls.up || peek != null
        override fun top() = !topBuiltIn && blocked == true
        override fun bottom() = !hubBuiltIn && !keys.isKeyguardLocked && unlockedOnce && !LauncherActivity.inFront
        override fun app(): Boolean { pulls.front = if (keys.isKeyguardLocked || !unlockedOnce || LauncherActivity.inFront) null else Powers.front(svc); return pulls.front != null }
        override fun steal() { watch?.steal() }
        override fun quick() = pulls.quick()
        override fun quickDrag(dy: Float) = pulls.quickDrag(dy)
        override fun quickEnd(v: Float) = pulls.quickEnd(v)
        override fun menu() = pulls.menu()
        override fun menuDrag(dy: Float) = pulls.menuDrag(dy)
        override fun menuEnd(v: Float) = pulls.menuEnd(v)
        override fun menuDrop() = pulls.dropMenu()
        override fun peek() = openPeek()
        override fun peekDrag(x: Float) { peek?.drag(x) }
        override fun peekEnd(open: Boolean) { if (open) peek?.open() else peek?.close() }
        override fun frames() = LauncherActivity.showFrames(svc)
    }) }
    private fun params(focus: Boolean) = WindowManager.LayoutParams(MATCH, MATCH, LAYER,
        (if (focus) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT).apply {
            title = "Bramble"; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; setFitInsetsTypes(0)
            @Suppress("DEPRECATION") softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

    private fun openPeek() {
        if (peek != null) return
        val p = Peek(ctx, look, { v -> runCatching { wm.removeViewImmediate(v) }; peek = null }, { v -> runCatching { wm.updateViewLayout(v, params(true)) } })
        try { wm.addView(p, params(false)); peek = p } catch (e: RuntimeException) { Log.w("Edges", "peek", e) }
    }
    companion object { const val LAYER = 2017 } // TYPE_STATUS_BAR_SUB_PANEL
}

/** App names and icons, for the parts that show outside the launcher. */
class Look(private val c: Context) : Looks {
    private val names = HashMap<String, String>(); private val icons = HashMap<String, Drawable?>()
    @Synchronized override fun name(pkg: String) = names.getOrPut(pkg) { runCatching { c.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg) }
    private val px = (48 * c.resources.displayMetrics.density).toInt(); private var seen = IconPack.version
    @Synchronized override fun icon(pkg: String): Drawable? = icons.apply { if (seen != IconPack.version) { seen = IconPack.version; clear() } }.getOrPut(pkg) { runCatching { BitmapDrawable(c.resources, Apps.tile(IconPack.icon(c, pkg, px) ?: c.packageManager.getApplicationIcon(pkg), px)) }.getOrNull() }?.constantState?.newDrawable(c.resources)
}
