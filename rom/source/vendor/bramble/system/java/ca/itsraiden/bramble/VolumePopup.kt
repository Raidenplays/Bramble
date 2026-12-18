package ca.itsraiden.bramble

import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.util.Log
import android.view.Gravity
import android.view.WindowManager

/** The volume popup's window, run by SystemUI itself in place of Android's. */
class VolumePopup(private val sys: Context, private val type: Int, private val sounds: Sounds, private val seen: (Boolean) -> Unit) {
    private var view: VolumeView? = null
    val showing get() = view != null

    fun show(stream: Int) {
        val v = view ?: run {
            // Made fresh each time, so it always has the right size, language and text size.
            val ctx = overContext(sys, type); Ui.init(ctx); val wm = ctx.getSystemService(WindowManager::class.java); val b = wm.maximumWindowMetrics.bounds
            val v = VolumeView(ctx, sounds, ::hide)
            val p = over("BrambleVolume").apply {
                type = this@VolumePopup.type; gravity = Gravity.CENTER; height = WRAP
                width = (minOf(b.width(), b.height()) * .875f).toInt().coerceAtMost((380 * ctx.resources.displayMetrics.density).toInt())
                flags = (flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH) and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv()
            }
            try { wm.addView(v, p) } catch (e: RuntimeException) { Log.w("BrambleVolume", "show", e); return }
            view = v; seen(true); v
        }
        v.show(stream)
    }
    fun update() { view?.update() }
    fun close() { view?.close() }
    /** At once, with nothing moving. */
    fun hide() { val v = view ?: return; view = null; runCatching { v.context.getSystemService(WindowManager::class.java).removeViewImmediate(v) }; seen(false) }

    companion object {
        /** Whatever is playing, or whatever could carry on if nothing is. */
        fun playing(c: Context): Playing? = runCatching {
            val all = c.getSystemService(MediaSessionManager::class.java).getActiveSessions(null)
            val p: MediaController? = all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
            p?.let { Playing(it, c.packageManager.run { getApplicationLabel(getApplicationInfo(it.packageName, 0)).toString() }, "") }
        }.getOrNull()
    }
}
