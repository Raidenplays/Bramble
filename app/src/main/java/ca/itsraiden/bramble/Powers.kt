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
    private var known: Boolean? = null
    /** Android only grants this to the switcher, so it stands for the whole set. */
    fun switcher(c: Context) = known ?: (c.checkSelfPermission("android.permission.MANAGE_ACTIVITY_TASKS") == PackageManager.PERMISSION_GRANTED).also { known = it }
    fun builtIn(c: Context) = c.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0

    private inline fun <T> attempt(what: String, f: () -> T): T? = try { f() } catch (e: Throwable) { Log.w(TAG, "$what failed", e.cause ?: e); null }

    /** Methods come from the interface: the object behind it is a private class that reflection can't call into. */
    private val taskApi by lazy { Class.forName("android.app.IActivityTaskManager") }
    private val tasks by lazy { Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)!! }

    class Task(val id: Int, val pkg: String)
    @Suppress("DEPRECATION")
    fun recent(c: Context, max: Int): List<Task> = attempt("recent tasks") {
        c.getSystemService(ActivityManager::class.java).getRecentTasks(max + 4, ActivityManager.RECENT_IGNORE_UNAVAILABLE).mapNotNull { t ->
            val p = (t.baseActivity ?: t.baseIntent.component)?.packageName ?: return@mapNotNull null
            if (p == c.packageName) null else Task(t.taskId, p)
        }.take(max)
    }.orEmpty()

    fun resume(id: Int): Boolean = attempt("open task") {
        taskApi.getMethod("startActivityFromRecents", Int::class.java, Bundle::class.java).invoke(tasks, id, null) as Int >= 0
    } ?: false

    fun end(id: Int): Boolean = attempt("close task") { taskApi.getMethod("removeTask", Int::class.java).invoke(tasks, id) as Boolean } ?: false

    /** The picture Android took when the app was last left. */
    fun snapshot(id: Int): Bitmap? = attempt("snapshot") {
        val k = Class.forName("android.window.TaskSnapshotManager")
        val s = k.getMethod("getTaskSnapshot", Int::class.java, Int::class.java).invoke(k.getMethod("getInstance").invoke(null), id, 1) ?: return null
        s.javaClass.getMethod("wrapToBitmap").invoke(s) as Bitmap?
    }

    private const val EXPAND = 0x10000 // DISABLE_EXPAND
    private const val PANELS = 0x1 or 0x4 // DISABLE2_QUICK_SETTINGS, DISABLE2_NOTIFICATION_SHADE
    /** Android undoes this by itself if Bramble's process ever dies, so the shade can't get lost. */
    @SuppressLint("WrongConstant")
    fun blockShade(c: Context, block: Boolean) = attempt("shade") {
        val s = c.getSystemService("statusbar")!!
        s.javaClass.getMethod("disable", Int::class.java).invoke(s, if (block) EXPAND else 0)
        s.javaClass.getMethod("disable2", Int::class.java).invoke(s, if (block) PANELS else 0)
    }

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
