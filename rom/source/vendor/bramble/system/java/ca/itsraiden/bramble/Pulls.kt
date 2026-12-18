package ca.itsraiden.bramble

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.*

/** A window of Bramble's over everything else. */
internal fun over(name: String, focus: Boolean = false) = WindowManager.LayoutParams(MATCH, MATCH, LAYER,
    (if (focus) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
    PixelFormat.TRANSLUCENT).apply { title = name; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; setFitInsetsTypes(0)
        @Suppress("DEPRECATION") if (focus) softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE }
internal const val LAYER = 2017 // TYPE_STATUS_BAR_SUB_PANEL

/** What comes down from the top of the screen: quick settings, and the menu of the app in front. */
class Pulls(private val ctx: Context, private val on: On) {
    interface On {
        fun name(pkg: String): String
        fun icon(pkg: String): Drawable?
        /** Something is about to come down. */
        fun opening() {}
        fun start(i: android.content.Intent)
    }
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var quick: QuickPanel? = null
    private var menu: AppMenu? = null
    /** The app its menu is for. */
    var front: Powers.Task? = null
    val up get() = quick != null || menu != null

    private fun put(v: View, what: String): Boolean {
        v.setOnApplyWindowInsetsListener { w, i -> val t = i.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top; if (w is QuickPanel) w.inset(t) else if (w is AppMenu) w.inset(t); i }
        return try { wm.addView(v, over("Bramble$what")); true } catch (e: RuntimeException) { Log.w("Pulls", what, e); false }
    }
    private fun take(v: View?) { v?.let { runCatching { wm.removeViewImmediate(it) } } }

    fun quick() { if (quick != null) return; on.opening(); val q = QuickPanel(ctx, true); q.onClosed = ::dropQuick; if (put(q, "Quick")) quick = q }
    fun quickDrag(dy: Float) { quick?.drag(dy) }
    fun quickEnd(v: Float) { quick?.release(v) }
    /** Without a finger: from a key, or an app asking Android for it. */
    fun openQuick() { menu?.close(); quick(); quick?.open() }
    fun toggleQuick() { if (quick != null) close() else openQuick() }

    fun menu() {
        val t = front ?: return; if (menu != null) return; on.opening()
        val m = AppMenu(ctx, t.pkg, on.name(t.pkg), on.icon(t.pkg), object : AppMenu.Acts {
            override fun own() = Powers.menuKey(ctx)
            override fun info() = on.start(Sys.appInfo(t.pkg))
            override fun alerts() = on.start(Sys.notifSettings(t.pkg))
            override fun end() { if (!Powers.end(t.id)) on.start(Sys.appInfo(t.pkg)) }
            override fun gone() = dropMenu()
        })
        if (put(m, "Menu")) menu = m
    }
    fun menuDrag(dy: Float) { menu?.drag(dy) }
    fun menuEnd(v: Float) { menu?.release(v) }

    fun close() { quick?.close(); menu?.close() }
    private fun dropQuick() { take(quick); quick = null }
    fun dropMenu() { take(menu); menu = null }
    /** At once, with nothing moving. */
    fun drop() { dropQuick(); dropMenu() }
}
