package ca.itsraiden.bramble

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log

/**
 * What Bramble can do once it's built into the system and named as the app switcher.
 * As a normal app every one of these is off, and nothing here is called.
 */
@SuppressLint("PrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi")
object Powers {
    private const val TAG = "BramblePowers"
    const val ME = "ca.itsraiden.bramble"
    private var known: Boolean? = null
    /** Android only grants this to the switcher, so it stands for the whole set. */
    fun switcher(c: Context) = known ?: (c.checkSelfPermission("android.permission.MANAGE_ACTIVITY_TASKS") == PackageManager.PERMISSION_GRANTED).also { known = it }
    fun builtIn(c: Context) = c.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0

    /** Whether SystemUI has this part of Bramble built in. If so the launcher leaves it alone. */
    fun inSystemUi(c: Context, part: String) = runCatching { c.packageManager.getApplicationInfo("com.android.systemui", PackageManager.GET_META_DATA).metaData?.getString("ca.itsraiden.bramble.parts").orEmpty().split(' ').contains(part) }.getOrDefault(false)

    private inline fun <T> attempt(what: String, f: () -> T): T? = try { f() } catch (e: Throwable) { Log.w(TAG, "$what failed", e.cause ?: e); null }

    /** Methods come from the interface: the object behind it is a private class that reflection can't call into. */
    private val taskApi by lazy { Class.forName("android.app.IActivityTaskManager") }
    private val tasks by lazy { Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!! }

    private var ready = false
    /** Whether the phone has been through setup. Until then a swipe would be a way out of it. */
    fun setUp(c: Context): Boolean { if (!ready) ready = runCatching { android.provider.Settings.Secure.getInt(c.contentResolver, "user_setup_complete", 0) == 1 }.getOrDefault(true); return ready }

    class Task(val id: Int, val pkg: String)
    @Suppress("DEPRECATION")
    fun recent(c: Context, max: Int): List<Task> = attempt("recent tasks") {
        c.getSystemService(ActivityManager::class.java).getRecentTasks(max + 4, ActivityManager.RECENT_IGNORE_UNAVAILABLE).mapNotNull { t ->
            val p = (t.baseActivity ?: t.baseIntent.component)?.packageName ?: return@mapNotNull null
            if (p == c.packageName) null else Task(t.taskId, p)
        }.take(max)
    }.orEmpty()

    /** The app in front, if it's one a menu can be about. */
    @Suppress("DEPRECATION")
    fun front(c: Context): Task? = attempt("front app") {
        c.getSystemService(ActivityManager::class.java).getRunningTasks(1).firstOrNull()?.let { t -> t.topActivity?.packageName?.takeIf { it != c.packageName && it != "com.android.systemui" && it != ME }?.let { Task(t.taskId, it) } }
    }
    @Suppress("DEPRECATION")
    fun isFront(c: Context, activity: String) = runCatching { c.getSystemService(ActivityManager::class.java).getRunningTasks(1).firstOrNull()?.topActivity?.className == activity }.getOrDefault(false)
    @Suppress("DEPRECATION")
    fun homeInFront(c: Context) = runCatching { c.getSystemService(ActivityManager::class.java).getRunningTasks(1).firstOrNull()?.topActivity?.packageName == ME }.getOrDefault(false)
    /** Presses the menu key for the app in front. Only Android can do that, so it's asked to: see PocketKeyHooks in the ROM. */
    fun menuKey(c: Context) { attempt("menu key") { c.sendBroadcast(android.content.Intent("ca.itsraiden.bramble.MENU_KEY").setPackage("android").addFlags(android.content.Intent.FLAG_RECEIVER_REGISTERED_ONLY or android.content.Intent.FLAG_RECEIVER_FOREGROUND)) } }

    fun resume(id: Int, how: Bundle? = null): Boolean = attempt("open task") {
        taskApi.getMethod("startActivityFromRecents", Int::class.java, Bundle::class.java).invoke(tasks, id, how) as Int >= 0
    } ?: false

    fun end(id: Int): Boolean = attempt("close task") { taskApi.getMethod("removeTask", Int::class.java).invoke(tasks, id) as Boolean } ?: false

    /** The picture Android took when the app was last left. */
    fun snapshot(id: Int): Bitmap? = attempt("snapshot") {
        val k = Class.forName("android.window.TaskSnapshotManager")
        val s = k.getMethod("getTaskSnapshot", Int::class.java, Int::class.java).invoke(k.getMethod("getInstance").invoke(null), id, 1) ?: return null
        s.javaClass.getMethod("wrapToBitmap").invoke(s) as Bitmap?
    }

    /** Turns the screen off as quickly as Android's lock screen does, rather than after the usual wait. */
    /**
     * Asks for the PIN screen, or straight through if there's no PIN. Nothing of Bramble's goes in front of the lock screen for it.
     * The answer comes back as a message from SystemUI. False if it couldn't be asked.
     */
    fun dismissKeyguard(c: Context, then: (Boolean) -> Unit): Boolean {
        if (c.checkSelfPermission("android.permission.CONTROL_KEYGUARD") != PackageManager.PERMISSION_GRANTED) return false
        return attempt("unlock") {
            val face = Class.forName(UnlockAnswer.FACE); val answer = UnlockAnswer(then)
            val callback = java.lang.reflect.Proxy.newProxyInstance(face.classLoader, arrayOf(face)) { _, m, _ -> if (m.name == "asBinder") answer else null }
            val wm = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null)!!
            Class.forName("android.view.IWindowManager").getMethod("dismissKeyguard", face, CharSequence::class.java).invoke(wm, callback, null); true
        } ?: false
    }
    fun lockTimeout(p: android.view.WindowManager.LayoutParams) { attempt("lock timeout") { p.javaClass.getField("userActivityTimeout").setLong(p, 10_000) } }

    private const val EXPAND = 0x10000 // DISABLE_EXPAND
    private const val PANELS = 0x1 or 0x4 // DISABLE2_QUICK_SETTINGS, DISABLE2_NOTIFICATION_SHADE
    /** Android undoes this by itself if Bramble's process ever dies, so the shade can't get lost. */
    @SuppressLint("WrongConstant")
    fun blockShade(c: Context, block: Boolean) = attempt("shade") {
        val s = c.getSystemService("statusbar")!!
        s.javaClass.getMethod("disable", Int::class.java).invoke(s, if (block) EXPAND else 0)
        s.javaClass.getMethod("disable2", Int::class.java).invoke(s, if (block) PANELS else 0)
    }

    /** Receives notifications directly, as Android's shade does. Checked by Android against the switcher's status bar access. */
    fun listen(c: Context, l: android.service.notification.NotificationListenerService, me: android.content.ComponentName) = attempt("listen") {
        listenerApi.getMethod("registerAsSystemService", Context::class.java, android.content.ComponentName::class.java, Int::class.java).invoke(l, c, me, android.os.Process.myUid() / 100000); true
    } ?: false
    fun unlisten(l: android.service.notification.NotificationListenerService) { attempt("stop listening") { listenerApi.getMethod("unregisterAsSystemService").invoke(l) } }
    private val listenerApi = android.service.notification.NotificationListenerService::class.java

    // Quick settings. Each answers false if Android said no, so the tile can open the settings page instead.
    fun mobileData(t: android.telephony.TelephonyManager, on: Boolean) = attempt("mobile data") { android.telephony.TelephonyManager::class.java.getMethod("setDataEnabledForReason", Int::class.java, Boolean::class.java).invoke(t, 0, on); true } ?: false
    fun location(l: android.location.LocationManager, on: Boolean) = attempt("location") { android.location.LocationManager::class.java.getMethod("setLocationEnabledForUser", Boolean::class.java, android.os.UserHandle::class.java).invoke(l, on, android.os.Process.myUserHandle()); true } ?: false
    fun saver(p: android.os.PowerManager, on: Boolean) = attempt("battery saver") { android.os.PowerManager::class.java.getMethod("setPowerSaveModeEnabled", Boolean::class.java).invoke(p, on) as Boolean } ?: false
    fun airplane(c: Context, on: Boolean): Boolean {
        if (c.checkSelfPermission("android.permission.NETWORK_SETTINGS") != PackageManager.PERMISSION_GRANTED) return false
        return attempt("airplane mode") { android.net.ConnectivityManager::class.java.getMethod("setAirplaneMode", Boolean::class.java).invoke(c.getSystemService(android.net.ConnectivityManager::class.java), on); true } ?: false
    }
    /** Starts or stops sharing over Wi-Fi, with the name and password set in Settings. */
    fun flipHotspot(c: Context, on: Boolean): Boolean {
        if (c.checkSelfPermission("android.permission.TETHER_PRIVILEGED") != PackageManager.PERMISSION_GRANTED) return false
        return attempt("hotspot") {
            val t = c.getSystemService("tethering")!!; val k = Class.forName("android.net.TetheringManager")
            if (!on) k.getMethod("stopTethering", Int::class.java).invoke(t, 0)
            else {
                val f = Class.forName("android.net.TetheringManager\$StartTetheringCallback")
                val answer = java.lang.reflect.Proxy.newProxyInstance(f.classLoader, arrayOf(f)) { me, m, a -> when (m.name) { "equals" -> me === a[0]; "hashCode" -> System.identityHashCode(me); "toString" -> "BrambleHotspot"; else -> { if (m.name == "onTetheringFailed") Log.w(TAG, "hotspot said no: ${a?.firstOrNull()}"); null } } }
                k.getMethod("startTethering", Int::class.java, java.util.concurrent.Executor::class.java, f).invoke(t, 0, c.mainExecutor, answer)
            }
            true
        } ?: false
    }
    fun hotspot(w: android.net.wifi.WifiManager) = runCatching { android.net.wifi.WifiManager::class.java.getMethod("isWifiApEnabled").invoke(w) as Boolean }.getOrDefault(false)

    // Volume. Android lets whoever runs the status bar stand in for its popup.
    private val audioApi = android.media.AudioManager::class.java
    private fun audio(c: Context) = c.getSystemService(audioApi)
    fun volumeControl(c: Context): android.media.IVolumeController? = attempt("volume control") {
        val s = audioApi.getDeclaredMethod("getService").apply { isAccessible = true }.invoke(null)
        Class.forName("android.media.IAudioService").getMethod("getVolumeController").invoke(s) as android.media.IVolumeController?
    }
    fun takeVolume(c: Context, v: android.media.IVolumeController?) { attempt("take volume") { audioApi.getMethod("setVolumeController", android.media.IVolumeController::class.java).invoke(audio(c), v) } }
    fun volumeShown(c: Context, v: android.media.IVolumeController, on: Boolean) { attempt("volume shown") { audioApi.getMethod("notifyVolumeControllerVisible", android.media.IVolumeController::class.java, Boolean::class.java).invoke(audio(c), v, on) } }
    /** Called while a volume key is held, instead of the volume running up or down. Null puts that back. */
    fun volumeHeld(c: Context, f: ((android.view.KeyEvent) -> Unit)?) { attempt("volume keys") {
        val l = Class.forName("android.media.session.MediaSessionManager\$OnVolumeKeyLongPressListener")
        val p = f?.let { java.lang.reflect.Proxy.newProxyInstance(l.classLoader, arrayOf(l)) { me, m, a -> when (m.name) { "onVolumeKeyLongPress" -> { it(a[0] as android.view.KeyEvent); null }; "equals" -> me === a[0]; "hashCode" -> System.identityHashCode(me); else -> "BrambleVolumeKeys" } } }
        android.media.session.MediaSessionManager::class.java.getMethod("setOnVolumeKeyLongPressListener", l, android.os.Handler::class.java).invoke(c.getSystemService(android.media.session.MediaSessionManager::class.java), p, android.os.Handler(android.os.Looper.getMainLooper()))
    } }

    /** Sees every touch without taking it, until [steal] is called. */
    class Watch(private val monitor: Any, private val receiver: android.view.InputEventReceiver) {
        fun steal() { attempt("steal") { monitor.javaClass.getMethod("pilferPointers").invoke(monitor) } }
        fun stop() { attempt("stop watch") { receiver.dispose(); monitor.javaClass.getMethod("dispose").invoke(monitor) } }
    }
    fun watch(onTouch: (android.view.MotionEvent) -> Unit): Watch? = attempt("watch touches") {
        val g = Class.forName("android.hardware.input.InputManagerGlobal")
        val m = g.getMethod("monitorGestureInput", String::class.java, Int::class.java).invoke(g.getMethod("getInstance").invoke(null), "bramble", 0)!!
        val ch = m.javaClass.getMethod("getInputChannel").invoke(m) as android.view.InputChannel
        val r = object : android.view.InputEventReceiver(ch, android.os.Looper.getMainLooper()) {
            override fun onInputEvent(e: android.view.InputEvent) {
                try { if (e is android.view.MotionEvent) onTouch(e) } catch (t: Throwable) { Log.w(TAG, "touch", t) } finally { finishInputEvent(e, false) }
            }
        }
        Watch(m, r)
    }
}

/** SystemUI's answer to an unlock request. Its interface is hidden from apps, so the three messages are read by number. */
class UnlockAnswer(private val then: (Boolean) -> Unit) : android.os.Binder() {
    private val ui = android.os.Handler(android.os.Looper.getMainLooper()); private var told = false
    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        if (code !in ERROR..CANCELLED) return super.onTransact(code, data, reply, flags)
        data.enforceInterface(FACE); ui.post { if (!told) { told = true; then(code == SUCCEEDED) } }; return true
    }
    companion object {
        // Checked against LineageOS 23.2.
        const val FACE = "com.android.internal.policy.IKeyguardDismissCallback"
        const val ERROR = 1; const val SUCCEEDED = 2; const val CANCELLED = 3
    }
}
