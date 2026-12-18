package ca.itsraiden.bramble

import android.app.Activity
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.WallpaperManager
import android.content.*
import android.graphics.*
import android.graphics.drawable.*
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.*
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateFormat
import android.util.Log
import android.view.*
import android.widget.*
import kotlin.math.abs

/**
 * Invisible, and only for when the direct way isn't open: a normal app can only ask for an unlock from an activity.
 * Coming up in front of the lock screen makes Android put its PIN screen away, so it waits for that to be over first.
 */
class UnlockActivity : Activity() {
    private var sent = false
    override fun onResume() {
        super.onResume(); if (sent) return; sent = true
        val k = getSystemService(KeyguardManager::class.java)
        if (!k.isKeyguardLocked) { end(true); return }
        window.decorView.postDelayed({
            if (!isFinishing) k.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = end(true)
                override fun onDismissCancelled() = end(false)
                override fun onDismissError() = end(false)
            })
        }, 700)
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); sent = false }
    companion object {
        fun ask(c: Context) = runCatching { c.startActivity(Intent(c, UnlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }.isSuccess
    }
    private fun end(ok: Boolean) { finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0); Unlock.done(ok) }
}

/**
 * Decides when Bramble's lock screen shows. It sits in front of Android's, which stays in charge of security,
 * and follows SystemUI's own account of what's on screen. Calls, alarms and the PIN screen all come first.
 */
class Lock(private val ctx: Context, private val add: (LockView) -> Unit, private val remove: (LockView) -> Unit, private val fade: (LockView, Float) -> Unit = { _, _ -> }) {
    var view: LockView? = null; private set
    private val ui = Handler(Looper.getMainLooper())
    private var unlocking = false; private var gaveUp = false; private var flags = 0L
    private val late = Runnable { if (unlocking) { Log.w("Lock", "unlock went unanswered"); unlocking = false; gaveUp = true; settle() } }

    fun start() { Unlock.asked = { unlocking = true; ui.removeCallbacks(late); ui.postDelayed(late, WAIT) } }
    fun stop() { Unlock.asked = {}; ui.removeCallbacksAndMessages(null); flags = 0; unlocking = false; drop() }
    fun screenOff() { gaveUp = false; unlocking = false; ui.removeCallbacks(late); settle(); if (out == null) view?.reset() }
    fun state(f: Long) {
        flags = f
        if (f and BOUNCER != 0L || f and (SHOWING or COVERED) == 0L || f and LEAVING != 0L) { unlocking = false; ui.removeCallbacks(late) }
        if (f and (SHOWING or COVERED) == 0L) gaveUp = false
        settle()
    }
    private fun settle() {
        // Asking for an unlock covers Android's lock screen for a moment, which is no reason to blink.
        val want = !gaveUp && flags and (BOUNCER or LEAVING) == 0L && (flags and SHOWING != 0L || unlocking && flags and COVERED != 0L)
        if (want && view == null) { val v = LockView(ctx, Look(ctx)); try { add(v); view = v } catch (e: RuntimeException) { Log.w("Lock", "show", e) } }
        else if (want) { if (out != null) { stay(); view?.settle() } else if (!unlocking) view?.settle() }
        // Android's PIN screen takes about half a second to fade in, and its own lock screen is behind it. Ours stays in front until
        // that's done, and stays ready in case the PIN is called off. It stops taking touches at once, so typing can start.
        else if (flags and BOUNCER != 0L && !gaveUp) leave(true)
        else if (gaveUp || flags and COVERED != 0L && flags and LEAVING == 0L) drop()
        else leave(false)
    }
    /** On its way out, or already out of sight. True if it's kept for a PIN that may be called off. */
    private var out: Boolean? = null; private var shown = 1f
    private fun leave(keep: Boolean) {
        val v = view ?: return
        if (out != null) { out = keep; if (!keep && shown <= 0f) drop(); return }
        out = keep; set(v, TOUCH_THROUGH); ui.postDelayed(step, if (keep) PIN_IN else GOING)
    }
    private val step = object : Runnable { override fun run() {
        val v = view ?: return; val keep = out ?: return
        set(v, (shown - .12f).coerceAtLeast(0f)); if (shown > 0f) ui.postDelayed(this, 16) else if (!keep) drop()
    } }
    /** Back in front, taking touches. */
    private fun stay() { ui.removeCallbacks(step); out = null; view?.let { set(it, 1f) } }
    private fun set(v: LockView, a: Float) { shown = a; runCatching { fade(v, a) } }
    private fun drop() { val v = view ?: return; ui.removeCallbacks(step); view = null; out = null; shown = 1f; runCatching { remove(v) } }

    companion object {
        // SystemUI's state bits, checked against LineageOS 23.2 for the Titan Pocket.
        const val BOUNCER = 1L shl 3
        const val SHOWING = 1L shl 6
        const val COVERED = 1L shl 9
        const val LEAVING = 1L shl 31
        const val WAIT = 2500L
        /** How long Android's PIN screen takes to cover what's behind it. */
        const val PIN_IN = 420L
        const val GOING = 90L
        /** Looks solid, but anything short of 1 lets touches through. */
        const val TOUCH_THROUGH = .999f
    }
}
