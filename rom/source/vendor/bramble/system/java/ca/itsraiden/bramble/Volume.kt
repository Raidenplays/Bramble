package ca.itsraiden.bramble

import ca.itsraiden.bramble.system.R
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.IVolumeController
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageView

/** How loud something is. [name] is set for a speaker or TV that the phone is only the remote for. */
class Loud(val now: Int, val low: Int, val max: Int, val ringer: Int, val name: String? = null)

/** What to show for a player that doesn't say what its song is called is in [title] and [text]. */
class Playing(val player: MediaController, val title: String, val text: String)

/** Where the popup gets its facts. SystemUI keeps its own account of them; a launcher has to ask Android. */
interface Sounds {
    fun of(stream: Int): Loud
    fun set(stream: Int, v: Int)
    /** Whatever is playing, or was last. */
    fun playing(): Playing?
    /** Someone touched the popup, so the screen shouldn't go dim. */
    fun touched() {}
}

class AppSounds(private val c: Context) : Sounds {
    private val audio = c.getSystemService(AudioManager::class.java)
    private fun ask(d: Int, f: () -> Int) = runCatching(f).getOrDefault(d)
    override fun of(stream: Int) = Loud(ask(0) { audio.getStreamVolume(stream) }, ask(0) { audio.getStreamMinVolume(stream) }, ask(15) { audio.getStreamMaxVolume(stream) }, audio.ringerMode)
    override fun set(stream: Int, v: Int) { audio.setStreamVolume(stream, v, 0) }
    override fun playing() = NotifStore.visible().firstOrNull { it.media != null }?.let { i -> runCatching { Playing(MediaController(c, i.media!!), i.title, i.text) }.getOrNull() }
}

/**
 * The launcher's way of being the volume control, for a system whose SystemUI doesn't have Bramble's built in.
 * Android hands it every volume change that should be seen, in place of its own popup.
 */
class Volume(private val ctx: Context, private val add: (VolumeView) -> Unit, private val remove: (VolumeView) -> Unit) {
    var view: VolumeView? = null; private set
    private val ui = Handler(Looper.getMainLooper())
    /** Android's own. It keeps the hearing safety warnings, and takes over again if Bramble stops. */
    private var android: IVolumeController? = null
    private val control = object : IVolumeController.Stub() {
        override fun volumeChanged(stream: Int, flags: Int) { if (flags and AudioManager.FLAG_SHOW_UI != 0) ui.post { show(stream) } }
        override fun dismiss() { ui.post { view?.close() } }
        override fun displaySafeVolumeWarning(flags: Int) { runCatching { android?.displaySafeVolumeWarning(flags) } }
        override fun displayCsdWarning(warning: Int, ms: Int) { runCatching { android?.displayCsdWarning(warning, ms) } }
        override fun masterMuteChanged(flags: Int) {}
        override fun setLayoutDirection(direction: Int) {}
        override fun setA11yMode(mode: Int) {}
    }
    /** Safe to call again, which puts Bramble back in charge if SystemUI has restarted. */
    fun start() { val now = Powers.volumeControl(ctx); if (now?.asBinder() === control) return; if (now != null) android = now; Powers.takeVolume(ctx, control) }
    fun stop() { ui.removeCallbacksAndMessages(null); drop(); if (Powers.volumeControl(ctx)?.asBinder() === control) Powers.takeVolume(ctx, android) }

    fun show(stream: Int) {
        val v = view ?: VolumeView(ctx, AppSounds(ctx), ::drop).also { try { add(it); view = it; Powers.volumeShown(ctx, control, true) } catch (e: RuntimeException) { Log.w("Volume", "show", e); return } }
        v.show(stream)
    }
    private fun drop() { val v = view ?: return; view = null; runCatching { remove(v) }; Powers.volumeShown(ctx, control, false) }
}

/** Laid out from a Q10: what's changing and how loud, with whatever is playing underneath. */
class VolumeView(ctx: Context, private val sounds: Sounds, private val gone: () -> Unit) : FrameLayout(ctx) {
    private var stream = AudioManager.STREAM_MUSIC
    private val speaker = ImageView(ctx).apply { setColorFilter(-1) }
    private val title = ctx.label("", 15.5f, GREY, lines = 1).apply { gravity = Gravity.CENTER }
    private val bar = VolumeBar(ctx) { v -> sounds.set(stream, v); sounds.touched(); held = true; stay() }
    private val art = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val song = ctx.label("", 16f, GREY, lines = 1).apply { gravity = Gravity.CENTER; ellipsize = TextUtils.TruncateAt.MARQUEE; marqueeRepeatLimit = -1; isSelected = true; isHorizontalFadingEdgeEnabled = true }
    private val artist = ctx.label("", 15f, -1, lines = 1).apply { gravity = Gravity.CENTER }
    private val play = ctx.icon(R.drawable.i_pause, "Pause", -1, 8) { player?.run { if (playbackState?.state == PlaybackState.STATE_PLAYING) transportControls.pause() else transportControls.play() }; stay() }
    private val rule = line(ctx, 0xFF6E6E6E.toInt())
    private val music = row(ctx).apply {
        addView(art, lp(dp(120), dp(120)))
        addView(col(ctx).apply {
            addView(song, lp(MATCH, WRAP)); addView(artist, lp(MATCH, WRAP).apply { topMargin = dp(7) })
            addView(row(ctx, Gravity.CENTER).apply {
                addView(ctx.icon(R.drawable.i_prev, "Previous", -1, 9) { player?.transportControls?.skipToPrevious(); stay() }, lp(0, dp(46), 1f))
                addView(play, lp(0, dp(46), 1f)); addView(ctx.icon(R.drawable.i_next, "Next", -1, 9) { player?.transportControls?.skipToNext(); stay() }, lp(0, dp(46), 1f))
            }, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        }, lp(0, WRAP, 1f).apply { marginStart = dp(12) })
    }
    private val card = col(ctx).apply {
        background = GradientDrawable().apply { setColor(0xD9000000.toInt()); setStroke(dp(2), 0xFFD6D6D6.toInt()); cornerRadius = dp(6).toFloat() }
        setPadding(dp(11), dp(10), dp(11), dp(11))
        addView(row(ctx).apply {
            addView(FrameLayout(ctx).apply { addView(speaker, fl(dp(42), dp(42), Gravity.CENTER)) }, lp(dp(120), dp(44)))
            addView(col(ctx).apply { addView(title, lp(MATCH, WRAP)); addView(bar, lp(MATCH, dp(24))) }, lp(0, WRAP, 1f).apply { marginStart = dp(12) })
        }, lp(MATCH, WRAP))
        addView(rule, lp(MATCH, 1).apply { topMargin = dp(9); bottomMargin = dp(11) }); addView(music, lp(MATCH, WRAP))
    }
    private val hide = Runnable { close() }
    private var closing = false
    init { addView(card, fl(MATCH, WRAP)) }

    fun show(s: Int) {
        stream = when (s) { AudioManager.STREAM_SYSTEM, AudioManager.STREAM_DTMF -> AudioManager.STREAM_RING; BT_CALL -> AudioManager.STREAM_VOICE_CALL; else -> s }
        closing = false; card.animate().cancel(); card.alpha = 1f
        listenTo(if (stream == AudioManager.STREAM_MUSIC) sounds.playing() else null); held = false; paint(); stay()
    }
    private fun stay() { removeCallbacks(hide); postDelayed(hide, 3000) }
    fun close() { if (closing) return; closing = true; removeCallbacks(hide); card.animate().alpha(0f).setDuration(180).withEndAction { if (closing) gone() }.start() }

    /** Set by hand: the bar already shows where the finger put it, and shouldn't jump back while Android catches up. */
    private var held = false
    /** Something about the volume changed while this is up. */
    fun update() { if (closing) return; paint() }
    private fun paint() {
        val l = sounds.of(stream); val v = l.now; val low = l.low
        if (held && bar.touching) return
        bar.set(v, low, l.max)
        title.text = l.name ?: when (stream) {
            AudioManager.STREAM_RING -> "Ringtone Volume"; AudioManager.STREAM_NOTIFICATION -> "Notification Volume"; AudioManager.STREAM_ALARM -> "Alarm Volume"
            AudioManager.STREAM_VOICE_CALL -> "Call Volume"; AudioManager.STREAM_ACCESSIBILITY -> "Accessibility Volume"; else -> "Media Volume"
        }
        val rings = stream == AudioManager.STREAM_RING || stream == AudioManager.STREAM_NOTIFICATION
        speaker.setImageResource(if (v > low || v > 0 && !rings) R.drawable.i_volume else if (rings && l.ringer == AudioManager.RINGER_MODE_VIBRATE) R.drawable.i_vibrate else R.drawable.i_silent)
        contentDescription = "${title.text}, $v"
    }

    private var player: MediaController? = null; 
    private val heard = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(s: PlaybackState?) = track(); override fun onMetadataChanged(m: MediaMetadata?) = track()
        override fun onSessionDestroyed() = listenTo(null)
    }
    private var note: Playing? = null
    private fun listenTo(n: Playing?) {
        note = n; val p = n?.player
        if (player?.sessionToken != p?.sessionToken) { player?.unregisterCallback(heard); player = p; p?.registerCallback(heard, handler ?: Handler(Looper.getMainLooper())) }
        track()
    }
    private fun track() {
        val c = player; music.visibility = if (c == null) GONE else VISIBLE; rule.visibility = music.visibility; if (c == null) return
        val m = c.metadata; val on = c.playbackState?.state == PlaybackState.STATE_PLAYING
        val b = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        if (b != null) { art.setImageBitmap(b); art.clearColorFilter(); art.setPadding(0, 0, 0, 0) } else { art.setImageResource(R.drawable.i_volume); art.setColorFilter(0xFF5A5A5A.toInt()); art.setPadding(dp(34), dp(34), dp(34), dp(34)) }
        art.setBackgroundColor(0xFF1C1C1C.toInt())
        song.text = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: note?.title.orEmpty(); artist.text = m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: note?.text.orEmpty()
        play.setImageResource(if (on) R.drawable.i_pause else R.drawable.i_play); play.contentDescription = if (on) "Pause" else "Play"
    }
    override fun onDetachedFromWindow() { listenTo(null); removeCallbacks(hide); super.onDetachedFromWindow() }
    /** A tap anywhere else puts it away. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) close(); return true }
    private companion object { const val GREY = 0xFFA6A6A6.toInt(); const val BT_CALL = 6 }
}

/** A rounded bar that fills one block per step. Drag it to set the volume. */
class VolumeBar(ctx: Context, private val set: (Int) -> Unit) : View(ctx) {
    var touching = false; private set
    private var now = 0; private var low = 0; private var max = 15
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(1).toFloat(); color = 0xFF7A7A7A.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
    private val shape = Path()
    fun set(v: Int, lo: Int, hi: Int) { now = v; low = lo; max = hi.coerceAtLeast(1); invalidate() }
    override fun onDraw(c: Canvas) {
        val h = dp(9).toFloat(); val t = (height - h) / 2; val r = RectF(dp(1).toFloat(), t, width - dp(1).toFloat(), t + h); val k = h / 2
        c.drawRoundRect(r, k, k, edge); shape.reset(); shape.addRoundRect(RectF(r).apply { inset(dp(1).toFloat(), dp(1).toFloat()) }, k, k, Path.Direction.CW)
        c.save(); c.clipPath(shape); val step = r.width() / max; val gap = dp(1).toFloat()
        for (i in 0 until now) c.drawRect(r.left + i * step, r.top, r.left + (i + 1) * step - gap, r.bottom, fill)
        c.restore()
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        touching = e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE
        if (touching) { val v = Math.round(e.x / width * max).coerceIn(low, max); if (v != now) { now = v; invalidate(); set(v) } }
        return true
    }
}

/**
 * BlackBerry's Music Shortcuts: hold volume up for the next song, or down for the last one.
 * With nothing playing, holding a key still runs the volume up or down as usual.
 */
object MusicKeys {
    /** A system setting, since the Hub that has the switch runs in SystemUI and the launcher is who may listen to the keys. */
    const val KEY = "bramble_music_keys"
    fun on(c: Context) = when (runCatching { Settings.Secure.getInt(c.contentResolver, KEY, -1) }.getOrDefault(-1)) { 1 -> true; 0 -> false; else -> c.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean("music_keys", false) }
    fun set(c: Context, on: Boolean) { c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putBoolean("music_keys", on).apply(); runCatching { Settings.Secure.putInt(c.contentResolver, KEY, if (on) 1 else 0) }; if (c.packageName == Powers.ME) apply(c) }
    fun apply(c: Context) { Powers.volumeHeld(c, if (on(c)) held(c) else null) }
    private var skipped = false
    fun held(c: Context, playing: () -> Boolean = { c.getSystemService(AudioManager::class.java).isMusicActive }): (KeyEvent) -> Unit {
        val audio = c.getSystemService(AudioManager::class.java); var last = 0L
        return { e ->
            val up = e.keyCode == KeyEvent.KEYCODE_VOLUME_UP
            if (e.downTime != last) { last = e.downTime; skipped = false }
            when {
                e.action == KeyEvent.ACTION_UP -> {}
                skipped -> {}
                playing() -> { skipped = true; val k = if (up) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)); audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k)) }
                else -> audio.adjustSuggestedStreamVolume(if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI)
            }
        }
    }
}
