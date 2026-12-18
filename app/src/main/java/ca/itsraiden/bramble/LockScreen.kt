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
        if (want && view == null) { val v = LockView(ctx); try { add(v); view = v } catch (e: RuntimeException) { Log.w("Lock", "show", e) } }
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

/** What may be shown about a notification before the phone is unlocked. Follows Android's own privacy settings. */
class LockRules(c: Context) {
    private fun on(k: String, d: Int) = Settings.Secure.getInt(cr, k, d) != 0
    private val cr = c.contentResolver
    private val show = on("lock_screen_show_notifications", 1)
    private val private = on("lock_screen_allow_private_notifications", 1) || !c.getSystemService(KeyguardManager::class.java).isDeviceSecure
    fun shown(i: HubItem) = show && i.visibility != Notification.VISIBILITY_SECRET
    fun readable(i: HubItem) = i.visibility == Notification.VISIBILITY_PUBLIC || private && !i.sensitive
}

/** Clock in front, new messages down the left, camera in the corner, and up to unlock. */
class LockView(ctx: Context) : FrameLayout(ctx) {
    private val look = Look(ctx); private val sq = ctx.square
    private val body = FrameLayout(ctx).apply { clipToPadding = false }
    private val strip = StatusStrip(ctx).apply { clock = false }
    private val time = ctx.label("", if (sq) 78f else 92f, face = Ui.light, lines = 1).apply { setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), 0x99000000.toInt()) }
    private val half = ctx.label("", if (sq) 24f else 28f, lines = 1).apply { setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), 0x99000000.toInt()) }
    private val charge = ctx.label("", 13.5f, lines = 1)
    private val date = ctx.label("", if (sq) 17f else 19f, lines = 1).apply { setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), 0x99000000.toInt()) }
    private val clock = col(ctx).apply { addView(LinearLayout(ctx).apply { isBaselineAligned = true; addView(time, lp(WRAP, WRAP)); addView(half, lp(WRAP, WRAP).apply { marginStart = dp(7) }) }, lp(MATCH, WRAP)); addView(date, lp(MATCH, WRAP).apply { marginStart = dp(3); topMargin = dp(if (sq) -14 else 0) }) }
    private val side = col(ctx)
    private val list = col(ctx)
    private val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; addView(list, fl(MATCH, WRAP)); visibility = GONE }
    private val music = row(ctx).apply { visibility = GONE }
    private val hint = col(ctx).apply {
        gravity = Gravity.CENTER_HORIZONTAL; alpha = 0f
        addView(ctx.icon(R.drawable.i_up, "", 0xCCFFFFFF.toInt(), 0), lp(dp(20), dp(20))); addView(ctx.label("Swipe up to unlock", 12.5f, 0xE6FFFFFF.toInt()), lp(WRAP, WRAP))
    }
    private val camera = ctx.icon(R.drawable.i_camera, "Camera", -1, 8) { openCamera() }
    private val carrier = ctx.label("", 13f, lines = 1)
    private val bedside = Bedside(ctx) { woken = SystemClock.elapsedRealtime() + 10 * 60_000 }
    private val shade = Paint()
    private var paper: Bitmap? = kept
    /** The app whose messages are open beside the column. */
    private var open: String? = null
    private val keys = ctx.getSystemService(KeyguardManager::class.java)
    private val change = { post { fill() }; Unit }
    private val tick = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { clock(); nod() } }
    /** Left alone at night, the bedside clock takes over. Not again for a while once it's been put away. */
    private val sleep = Runnable { nodding = false; if (isAttachedToWindow && !pulling && !lowering && Night.due(context) && context.getSystemService(android.os.PowerManager::class.java).isInteractive) bedside.open() }
    private var woken = 0L; private var nodding = false
    private fun nod(restart: Boolean = false) {
        if (bedside.isOpen || SystemClock.elapsedRealtime() < woken || !Night.due(context)) { removeCallbacks(sleep); nodding = false; return }
        if (restart) removeCallbacks(sleep) else if (nodding) return
        nodding = true; postDelayed(sleep, 6000)
    }
    fun bedtime() { woken = 0; bedside.open() }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP) nod(true) else if (e.actionMasked == MotionEvent.ACTION_DOWN) { removeCallbacks(sleep); nodding = false }; return super.dispatchTouchEvent(e) }

    init {
        setBackgroundColor(0xFF10181E.toInt()); setWillNotDraw(false); isClickable = true
        val top = dp(ctx.stripDp); addView(body, fl(MATCH, MATCH))
        val left = if (sq) top + dp(8) else dp(190)
        body.addView(strip, fl(MATCH, top))
        body.addView(clock, fl(MATCH, WRAP).apply { topMargin = if (sq) dp(29) else dp(64); leftMargin = dp(if (sq) 74 else 90) })
        body.addView(carrier, fl(WRAP, WRAP, Gravity.END).apply { topMargin = top; rightMargin = dp(12) })
        body.addView(side, fl(dp(SIDE), WRAP).apply { topMargin = left })
        body.addView(scroll, fl(MATCH, MATCH).apply { topMargin = left; leftMargin = dp(SIDE + 12); rightMargin = dp(10); bottomMargin = dp(FOOT + 4) })
        body.addView(music, fl(MATCH, dp(56), Gravity.BOTTOM).apply { bottomMargin = dp(FOOT); leftMargin = dp(10); rightMargin = dp(10) })
        body.addView(hint, fl(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(10) })
        body.addView(camera, fl(dp(46), dp(44), Gravity.BOTTOM or Gravity.END).apply { rightMargin = dp(12); bottomMargin = dp(6) })
        body.addView(charge, fl(WRAP, WRAP).apply { topMargin = top; leftMargin = dp(if (sq) 5 else 12) }); strip.onLevel = { charge.text = "$it%" }
        addView(bedside, fl(MATCH, MATCH))
        clock(); fill()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); NotifStore.listen(change)
        context.registerReceiver(tick, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_POWER_CONNECTED) }); showing = this; nod()
        Thread { loadPaper()?.let { b -> post { kept = b; paper = b; invalidate() } } }.start()
    }
    override fun onDetachedFromWindow() { if (showing === this) showing = null; removeCallbacks(sleep); nodding = false; NotifStore.unlisten(change); runCatching { context.unregisterReceiver(tick) }; quiet(); super.onDetachedFromWindow() }

    private fun clock() {
        val now = System.currentTimeMillis()
        time.text = DateFormat.format(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", now)
        half.text = if (DateFormat.is24HourFormat(context)) "" else DateFormat.format("a", now).toString().uppercase()
        date.text = DateFormat.format(DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEMMMd"), now); strip.invalidate()
        carrier.text = runCatching { context.getSystemService(android.telephony.TelephonyManager::class.java).networkOperatorName }.getOrNull().orEmpty()
    }

    /** The lock screen picture if there is one, or the home screen's. */
    private fun loadPaper(): Bitmap? = runCatching {
        val w = context.getSystemService(WallpaperManager::class.java); val m = resources.displayMetrics
        val f = w.getWallpaperFile(WallpaperManager.FLAG_LOCK) ?: w.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)
            ?: return builtIn(w, m.widthPixels, m.heightPixels)
        f.use {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, o)
            android.system.Os.lseek(it.fileDescriptor, 0, android.system.OsConstants.SEEK_SET)
            var s = 1; while (o.outWidth / (s * 2) >= m.widthPixels && o.outHeight / (s * 2) >= m.heightPixels) s *= 2
            BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, BitmapFactory.Options().apply { inSampleSize = s })
        }
    }.getOrElse { Log.w("Lock", "wallpaper", it); null }
    /** Until somebody picks a wallpaper there's no file for one, only the picture the system came with. */
    private fun builtIn(w: WallpaperManager, x: Int, y: Int): Bitmap? = w.getBuiltInDrawable(WallpaperManager.FLAG_SYSTEM)?.let { d -> filling(d, x, y) }
    fun paper(b: Bitmap) { paper = b; invalidate() }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        shade.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0x8C000000.toInt(), 0x33000000, 0x33000000, 0xA6000000.toInt()), floatArrayOf(0f, .4f, .65f, 1f), Shader.TileMode.CLAMP)
    }
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    override fun onDraw(c: Canvas) {
        paper?.let { b ->
            val s = maxOf(width / b.width.toFloat(), height / b.height.toFloat()); val dx = (width - b.width * s) / 2; val dy = (height - b.height * s) / 2
            c.drawBitmap(b, null, RectF(dx, dy, dx + b.width * s, dy + b.height * s), smooth)
        }
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shade)
    }

    private fun fill() {
        val rules = LockRules(context)
        val all = NotifStore.visible().filter { NotifStore.unread(it) && NotifStore.lately(it) && rules.shown(it) }
        val song = NotifStore.visible().firstOrNull { it.media != null }
        play(song)
        val by = Kinds.groups(context, all)
        if (by.none { it.key == open }) open = null
        val o0 = open; side.removeAllViews(); val fit = if (!sq) 6 else if (song != null) 3 else 4; val high = dp(if (by.size > 3 || song != null) 60 else 72)
        (side.layoutParams as LayoutParams).let { it.topMargin = if (!sq) dp(190) else if (by.size > 3 || o0 != null || song != null) dp(42) else dp(117); side.layoutParams = it }
        by.take(fit).forEach { g ->
            side.addView(col(context).apply {
                gravity = Gravity.CENTER; background = Ui.pressable(if (g.key == open) 0x80000000.toInt() else 0); contentDescription = "${Kinds.name(g, look::name)}, ${g.items.size} new"
                addView(ImageView(context).apply { Kinds.draw(this, g.items.first(), flat = 0xFFF0F0F0.toInt()) }, lp(dp(31), dp(31)))
                addView(context.label("${g.items.size}", 16f, -1, Ui.medium).apply { setPadding(0, dp(3), 0, 0); setShadowLayer(dp(3).toFloat(), 0f, 0f, 0xB3000000.toInt()) }, lp(WRAP, WRAP))
                setOnClickListener { open = if (open == g.key) null else g.key; fill(); scroll.scrollTo(0, 0) }
            }, lp(MATCH, high))
        }
        val o = open; scroll.visibility = if (o == null) GONE else VISIBLE
        clock.visibility = if (o != null && sq) INVISIBLE else VISIBLE
        (scroll.layoutParams as LayoutParams).let { it.bottomMargin = dp(FOOT + if (song != null) 60 else 4); scroll.layoutParams = it }
        list.removeAllViews(); if (o == null) return
        by.first { it.key == o }.items.forEach { i ->
            val read = rules.readable(i)
            list.addView(col(context).apply {
                background = Ui.pressable(0xB3000000.toInt()); setPadding(dp(12), dp(8), dp(12), dp(9))
                addView(row(context).apply {
                    addView(context.label(if (read) i.title.ifEmpty { look.name(i.pkg) } else look.name(i.pkg), 15f, face = Ui.medium, lines = 1), lp(0, WRAP, 1f))
                    addView(context.label(DateFormat.getTimeFormat(context).format(i.time), 12f, 0xFFC8C8C8.toInt()).apply { setPadding(dp(8), 0, 0, 0) })
                })
                addView(context.label(if (read) i.text else "Unlock to read", 13.5f, 0xFFDADADA.toInt(), lines = 2).apply { setPadding(0, dp(2), 0, 0) })
                setOnClickListener { Unlock.run(context) { if (!NotifStore.open(context, i)) context.packageManager.getLaunchIntentForPackage(i.pkg)?.let { n -> context.startActivity(n.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
            }, lp(MATCH, WRAP).apply { bottomMargin = dp(4) })
        }
    }

    private var player: MediaController? = null
    private var playing = HubKey(null, null)
    private data class HubKey(val token: Any?, val stamp: String?)
    private val heard = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(s: PlaybackState?) = song(); override fun onMetadataChanged(m: MediaMetadata?) = song()
        override fun onSessionDestroyed() { quiet(); music.visibility = GONE }
    }
    private fun quiet() { player?.unregisterCallback(heard); player = null; playing = HubKey(null, null) }
    private fun play(i: HubItem?) {
        val k = HubKey(i?.media, i?.stamp); if (k == playing) return
        quiet(); playing = k; player = i?.media?.let { t -> runCatching { MediaController(context, t).also { it.registerCallback(heard) } }.getOrNull() }
        fallback = i?.title to i?.text; song()
    }
    private var fallback: Pair<String?, String?> = null to null
    private fun song() {
        music.removeAllViews(); val c = player; if (c == null) { music.visibility = GONE; return }
        val m = c.metadata; val on = c.playbackState?.state == PlaybackState.STATE_PLAYING; val t = c.transportControls
        music.visibility = VISIBLE; music.setBackgroundColor(0xB3000000.toInt())
        (m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART))?.let { b -> music.addView(ImageView(context).apply { setImageBitmap(b); scaleType = ImageView.ScaleType.CENTER_CROP }, lp(dp(56), MATCH)) }
        music.addView(col(context).apply {
            setPadding(dp(12), 0, dp(4), 0)
            addView(context.label(m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: fallback.first.orEmpty(), 14.5f, face = Ui.medium, lines = 1))
            addView(context.label(m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: fallback.second.orEmpty(), 12.5f, 0xFFC8C8C8.toInt(), lines = 1).apply { setPadding(0, dp(2), 0, 0) })
        }, lp(0, WRAP, 1f))
        music.addView(context.icon(R.drawable.i_prev, "Previous", -1, 12) { t.skipToPrevious() }, lp(dp(44), MATCH))
        music.addView(context.icon(if (on) R.drawable.i_pause else R.drawable.i_play, if (on) "Pause" else "Play", -1, 10) { if (on) t.pause() else t.play() }, lp(dp(44), MATCH))
        music.addView(context.icon(R.drawable.i_next, "Next", -1, 12) { t.skipToNext() }, lp(dp(44), MATCH))
    }

    /** While locked, Android gives the camera its own mode that can't see your other photos. */
    private fun openCamera() {
        val go = { a: String -> context.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        if (keys.isKeyguardSecure) runCatching { go(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE) }.onFailure { Unlock.run(context) { runCatching { go(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) } } }
        else Unlock.run(context) { runCatching { go(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) } }
    }

    /** Back to how it looks when the screen first comes on. */
    fun reset() { bedside.shut(true); woken = 0; nod(); open = null; fill(); clock(); body.animate().cancel(); lift(0f) }
    /** Drops back into place if an unlock was called off. */
    fun settle() { if (!pulling && body.translationY != 0f) back() }
    private fun lift(y: Float) { body.translationY = y; body.alpha = (1 + y / (height.coerceAtLeast(1) * .6f)).coerceIn(0f, 1f) }
    private fun back() { body.animate().translationY(0f).alpha(1f).setDuration(180).withEndAction(null).start() }
    private fun hop() { hint.animate().alpha(1f).setDuration(120).withEndAction { hint.animate().alpha(0f).setStartDelay(1600).setDuration(300).withEndAction { hint.animate().startDelay = 0 }.start() }.start(); body.animate().translationY(-dp(22).toFloat()).setDuration(130).withEndAction { body.animate().translationY(0f).setDuration(190).start() }.start() }

    private var sx = 0f; private var sy = 0f; private var pulling = false; private var lowering = false; private var inList = false; private var vt: VelocityTracker? = null
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (bedside.isOpen) return false
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            sx = e.x; sy = e.y; pulling = false; lowering = false; vt?.recycle(); vt = VelocityTracker.obtain(); body.animate().cancel()
            inList = scroll.visibility == VISIBLE && e.x > scroll.left && e.y > scroll.top && e.y < scroll.bottom && (scroll.canScrollVertically(1) || scroll.canScrollVertically(-1))
        }
        vt?.addMovement(e)
        if (e.actionMasked == MotionEvent.ACTION_MOVE && !inList && sy - e.y > slop && sy - e.y > abs(e.x - sx)) { pulling = true; sy = e.y }
        if (e.actionMasked == MotionEvent.ACTION_MOVE && !inList && !bedside.isOpen && sy > dp(context.stripDp) && e.y - sy > slop && e.y - sy > abs(e.x - sx)) lowering = true
        return pulling || lowering
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        vt?.addMovement(e)
        if (!pulling && !lowering && e.actionMasked == MotionEvent.ACTION_MOVE && sy > dp(context.stripDp) && e.y - sy > slop && e.y - sy > abs(e.x - sx)) lowering = true
        // Down from anywhere below the top edge brings the bedside clock. From the edge itself it's quick settings.
        if (lowering) {
            if (e.actionMasked == MotionEvent.ACTION_MOVE) bedside.drag(e.y - sy)
            else if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) { vt?.computeCurrentVelocity(1000); lowering = false; bedside.release(e.actionMasked == MotionEvent.ACTION_UP && (e.y - sy > height * .3f || (vt?.yVelocity ?: 0f) > dp(700))) }
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (pulling) lift((e.y - sy).coerceAtMost(0f)) else if (sy - e.y > slop && sy - e.y > abs(e.x - sx)) { pulling = true; sy = e.y }
            MotionEvent.ACTION_UP -> {
                vt?.computeCurrentVelocity(1000); val v = vt?.yVelocity ?: 0f
                if (pulling) { pulling = false; if (sy - e.y > height * .16f || v < -dp(500)) unlock() else back() }
                else if (abs(e.x - sx) < slop && abs(e.y - sy) < slop) { if (open != null) { open = null; fill() } else hop() }
            }
            MotionEvent.ACTION_CANCEL -> { pulling = false; back() }
        }
        return true
    }
    private fun unlock() {
        body.animate().translationY(-height * .6f).alpha(0f).setDuration(140).withEndAction(null).start(); Unlock.run(context)
    }
    companion object {
        /** The one on the screen now, if it's locked. */
        var showing: LockView? = null; private set
        private const val SIDE = 64; private const val FOOT = 56
        /** Last picture used, so the screen never comes on blank. It's still checked for a new one each time. */
        private var kept: Bitmap? = null
    }
}

/** A picture scaled to fill x by y, cut evenly from its sides where the shape differs. */
internal fun filling(d: android.graphics.drawable.Drawable, x: Int, y: Int): Bitmap? {
    if (d.intrinsicWidth <= 0 || d.intrinsicHeight <= 0 || x <= 0 || y <= 0) return null
    val k = maxOf(x / d.intrinsicWidth.toFloat(), y / d.intrinsicHeight.toFloat()); val w = Math.ceil((d.intrinsicWidth * k).toDouble()).toInt(); val h = Math.ceil((d.intrinsicHeight * k).toDouble()).toInt()
    return Bitmap.createBitmap(x, y, Bitmap.Config.ARGB_8888).also { d.setBounds((x - w) / 2, (y - h) / 2, (x - w) / 2 + w, (y - h) / 2 + h); d.draw(android.graphics.Canvas(it)) }
}
