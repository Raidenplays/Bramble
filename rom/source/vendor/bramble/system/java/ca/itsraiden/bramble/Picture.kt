package ca.itsraiden.bramble

import ca.itsraiden.bramble.system.R
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import android.util.AttributeSet
import android.util.Log
import android.view.*
import android.widget.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Picture Password, after BlackBerry 10's: a grid of numbers lies over a picture, and dragging it puts a number of yours on a
 * spot of yours. Here it's done twice, with two numbers and two spots. To Android the result is a PIN of 6 numbers, so it's
 * Android that checks it, counts wrong ones and protects your files with it, from the moment the phone starts.
 *
 * A finger is never in quite the same place twice, and a PIN has to be exact. So the picture is cut into squares with the spot
 * you chose in the middle of one: anywhere in that square gives the same code. Where the squares start is kept in the open
 * ([KEY]). That says how far a spot is from the edge of some square, but not which of them it's in.
 */
object Picture {
    /** In Settings.Secure, where the squares start for the two spots, as "x,y,x,y". Empty when there's no picture password. */
    const val KEY = "bramble_picture"
    /** Width over height of every picture, so a spot is the same on any screen. */
    const val SHAPE = 1.2f
    private const val CELL = 1f / 9
    /** Where squares of [CELL] have to start for [at] to be in the middle of one. */
    fun start(at: Float): Float { val m = (at - CELL / 2) % CELL; return if (m < 0) m + CELL else m }
    private fun square(at: Float, start: Float) = (floor((at - start) / CELL).toInt() + 1).coerceIn(0, 9)
    /** Three numbers of the code. [x] and [y] are in widths of the picture. */
    fun part(number: Int, x: Float, y: Float, sx: Float, sy: Float) = "$number${square(y, sy)}${square(x, sx)}"
    @JvmStatic fun starts(s: String?): FloatArray? = s?.split(',')?.mapNotNull(String::toFloatOrNull)?.takeIf { it.size == 4 && it.all { v -> v in 0f..CELL } }?.toFloatArray()
    fun text(f: FloatArray) = f.joinToString(",")

    // ---- The picture itself. SystemUI keeps it, as that's who needs it before the phone has been unlocked once.
    private fun file(c: Context) = File(c.createDeviceProtectedStorageContext().filesDir, "picture_password.jpg")
    private fun mine(c: Context) = c.packageName == "com.android.systemui"
    /** Kept ready where the lock screen is, so it's there as soon as the PIN screen is. */
    @Volatile private var ready: Bitmap? = null
    @JvmStatic fun load(c: Context): Bitmap? = if (mine(c)) ready ?: read(c)?.also { ready = it } else read(c)
    private fun read(c: Context): Bitmap? = runCatching { (if (mine(c)) file(c).takeIf { it.exists() }?.readBytes() else HubLink.ask(c, HubLink.HUB, "picture")?.getByteArray("jpg"))?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.onFailure { Log.w("Picture", "load", it) }.getOrNull()
    /** True once SystemUI has it. Null takes the old one away. */
    @JvmStatic fun keep(c: Context, jpg: ByteArray?): Boolean = HubLink.ask(c, HubLink.HUB, "keep picture", with = Bundle().apply { putByteArray("jpg", jpg) })?.getBoolean("ok") == true
    internal fun answer(c: Context, what: String, with: Bundle?): Bundle? {
        if (what == "picture") return Bundle().apply { file(c).takeIf { it.exists() }?.let { putByteArray("jpg", it.readBytes()) } }
        // Only Settings sets it, and that runs as the system itself.
        if (Binder.getCallingUid().let { it != Process.SYSTEM_UID && it != Process.myUid() }) throw SecurityException("Not yours to change")
        val jpg = with?.getByteArray("jpg"); val f = file(c)
        ready = null
        val ok = runCatching { if (jpg == null) { f.delete(); !f.exists() } else { f.parentFile?.mkdirs(); val t = File(f.path + ".new"); t.writeBytes(jpg); t.renameTo(f) } }.getOrDefault(false)
        return Bundle().apply { putBoolean("ok", ok) }
    }
    /** What to say in place of one of Android's lines about a PIN, going by that line's name. 0 to leave it. */
    @JvmStatic fun word(name: String): Int = when (name) {
        "keyguard_enter_pin", "kg_bio_try_again_or_pin", "kg_unlock_with_pin_or_fp" -> R.string.bramble_picture_unlock
        "kg_wrong_pin_try_again", "kg_wrong_pin" -> R.string.bramble_picture_wrong
        "kg_primary_auth_locked_out_pin", "kg_bio_too_many_attempts_pin" -> R.string.bramble_picture_many
        else -> 0
    }

    /** Cut to shape and small enough to hand to SystemUI in one go. */
    fun fit(b: Bitmap): Bitmap {
        val w = minOf(b.width.toFloat(), b.height * SHAPE); val h = w / SHAPE; val x = (b.width - w) / 2; val y = (b.height - h) / 2
        val o = Bitmap.createBitmap(720, 600, Bitmap.Config.ARGB_8888); Canvas(o).apply { drawColor(Color.BLACK); drawBitmap(b, Rect(x.toInt(), y.toInt(), (x + w).toInt(), (y + h).toInt()), RectF(0f, 0f, 720f, 600f), Paint(Paint.FILTER_BITMAP_FLAG)) }; return o
    }
    fun jpg(b: Bitmap): ByteArray { var q = 88; while (true) { val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, q, o); if (o.size() < 350_000 || q <= 30) return o.toByteArray(); q -= 15 } }
    /** A photo of theirs, no bigger than it has to be. */
    @JvmStatic fun open(c: Context, u: Uri): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, i, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; var s = 1; while (minOf(i.size.width, i.size.height) / (s * 2) >= 720) s *= 2; d.setTargetSampleSize(s) }
    }.onFailure { Log.w("Picture", "open", it) }.getOrNull()
}

/** The picture with its numbers. Put a finger on one, drag it where it belongs and let go, twice. */
class PicturePad @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    interface On {
        /** Both are done. */
        fun code(code: String)
        /** How many are done: 1, or 0 when it starts over. */
        fun step(done: Int)
    }
    var on: On? = null
    var picture: Bitmap? = null; set(v) { field = v; invalidate() }
    /** Where the squares start, or null while the spots are being chosen. [chosen] has them afterwards. */
    var starts: FloatArray? = null
    var chosen = FloatArray(4); private set
    var done = 0; private set
    private var first = ""; private val dice = SecureRandom()
    private class Number(val value: Int, val x: Float, val y: Float)
    private var grid = emptyList<Number>(); private var held: Number? = null
    private var dx = 0f; private var dy = 0f; private var sx = 0f; private var sy = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Ui.medium }

    init { contentDescription = context.getString(R.string.bramble_picture_title); shuffle() }

    /** From the beginning, with the numbers somewhere else. */
    fun again() { done = 0; first = ""; held = null; shuffle(); on?.step(0) }
    private fun shuffle() {
        val across = 8; val step = 1f / across; val down = step * .92f; val all = ArrayList<Number>(); dx = 0f; dy = 0f
        // Every number is there about as often, so no spot on the screen gives one away, and none is ever missing.
        val bag = ArrayList<Int>(); fun next(): Int { if (bag.isEmpty()) { bag += 0..9; bag.shuffle(dice) }; return bag.removeAt(bag.size - 1) }
        for (r in -4..11) for (c in -4..across + 3) all += Number(next(), (c + .5f) * step, (r + .55f) * down)
        grid = all; invalidate()
    }

    override fun onMeasure(w: Int, h: Int) { val a = MeasureSpec.getSize(w); val b = if (MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE else MeasureSpec.getSize(h); val k = minOf(a, (b * Picture.SHAPE).toInt().let { if (b == Int.MAX_VALUE) a else it }); setMeasuredDimension(k, (k / Picture.SHAPE + .5f).toInt()) }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); c.clipRect(0, 0, width, height); c.drawColor(0xFF101010.toInt())
        picture?.let { p.alpha = 255; c.drawBitmap(it, null, RectF(0f, 0f, w, height.toFloat()), p) }
        p.textSize = w * .056f; p.setShadowLayer(w * .01f, 0f, w * .003f, 0xE6000000.toInt())
        for (n in grid) {
            val x = (n.x + dx) * w; val y = (n.y + dy) * w; if (x < -w * .05f || x > w * 1.05f || y < -w * .05f || y > height + w * .05f) continue
            // Shown only while choosing. Anyone looking on would be told which it is otherwise.
            if (n === held && starts == null) { p.clearShadowLayer(); p.color = Ui.ACCENT; c.drawCircle(x, y, w * .042f, p); p.setShadowLayer(w * .01f, 0f, w * .003f, 0xE6000000.toInt()) }
            p.color = -1; c.drawText("${n.value}", x, y + p.textSize * .36f, p)
        }
        p.clearShadowLayer()
        for (i in 0..1) { p.color = if (i < done) Ui.ACCENT else 0x99FFFFFF.toInt(); c.drawCircle(w / 2 + (i - .5f) * w * .035f, w * .025f, w * .009f, p) }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!isEnabled || width == 0) return true; val w = width.toFloat()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true); sx = e.x; sy = e.y; val x = e.x / w; val y = e.y / w
                held = grid.filter { it.x in 0f..1f && it.y in 0f..1 / Picture.SHAPE }.minByOrNull { hypot(it.x - x, it.y - y) }; invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (held != null) { dx = (e.x - sx) / w; dy = (e.y - sy) / w; invalidate() }
            MotionEvent.ACTION_UP -> { val n = held; held = null
                val x = (n?.x ?: 0f) + dx; val y = (n?.y ?: 0f) + dy
                // A tap isn't a try, and neither is a number that was dragged off the picture.
                if (n == null || hypot(dx, dy) < .03f || x !in 0f..1f || y !in 0f..1 / Picture.SHAPE) { dx = 0f; dy = 0f; invalidate() } else put(n.value, x, y) }
            MotionEvent.ACTION_CANCEL -> { held = null; dx = 0f; dy = 0f; invalidate() }
        }
        return true
    }
    private var last = Triple(-1, 0f, 0f)
    /** While choosing: the second one was the first over again, which is no use to anyone. */
    var same: () -> Unit = {}
    private fun put(number: Int, x: Float, y: Float) {
        val i = done * 2; val s = starts
        if (s == null && done == 1 && number == last.first && hypot(x - last.second, y - last.third) < .12f) { shuffle(); same(); return }
        val ax = s?.get(i) ?: Picture.start(x); val ay = s?.get(i + 1) ?: Picture.start(y); if (s == null) { chosen[i] = ax; chosen[i + 1] = ay; last = Triple(number, x, y) }
        val part = Picture.part(number, x, y, ax, ay); performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (done == 0) { first = part; done = 1; shuffle(); on?.step(1) } else { val code = first + part; done = 0; first = ""; shuffle(); on?.code(code) }
    }
}

/** The whole screen of it in Settings: choosing one, or showing the one you have. */
class PicturePage(ctx: Context, private val asking: Boolean) : FrameLayout(ctx) {
    interface On {
        fun cancel()
        /** The code, and for a new one where the squares start and the picture. */
        fun done(code: String, starts: String, jpg: ByteArray)
        /** They'd rather type it, or while choosing: a photo of their own. */
        fun other()
    }
    var on: On? = null
    private val pad = PicturePad(ctx)
    private val title = ctx.label("", 18f, -1, Ui.light, 2).apply { gravity = Gravity.CENTER; setPadding(dp(12), 0, dp(12), 0) }
    private val picks = row(ctx).apply { setPadding(dp(8), 0, dp(8), 0) }
    private val no = foot { on?.cancel() }; private val more = foot { if (asking) on?.other() else restart() }
    private val body = col(ctx)
    /** Whether it can offer photos. Setup can't, as there aren't any yet. */
    var photos = true; set(v) { field = v; fillPicks() }
    private var code: String? = null
    private fun say(s: Int) { title.text = context.getString(s) }
    private fun foot(f: () -> Unit) = context.label("", 14f, -1).apply { gravity = Gravity.CENTER_VERTICAL; background = Ui.pressable(); setPadding(dp(16), 0, dp(16), 0); setOnClickListener { f() } }

    init {
        setBackgroundColor(0xFF000000.toInt()); isClickable = true; addView(body, fl(MATCH, MATCH))
        body.addView(title, lp(MATCH, dp(46))); body.addView(FrameLayout(ctx).apply { addView(pad, fl(WRAP, WRAP, Gravity.CENTER)); addView(picks, fl(MATCH, dp(54), Gravity.BOTTOM)) }, lp(MATCH, 0, 1f))
        body.addView(row(ctx).apply { addView(no, lp(WRAP, MATCH)); addView(View(ctx), lp(0, 1, 1f)); addView(more, lp(WRAP, MATCH)) }, lp(MATCH, dp(44)))
        no.text = ctx.getString(android.R.string.cancel); more.text = ctx.getString(if (asking) R.string.bramble_picture_type else R.string.bramble_picture_restart)
        pad.same = { say(R.string.bramble_picture_same) }
        pad.on = object : PicturePad.On {
            override fun step(done: Int) { if (done == 1) { picks.visibility = GONE; say(if (asking) R.string.bramble_picture_next else if (pad.starts == null) R.string.bramble_picture_second else R.string.bramble_picture_next) } }
            override fun code(code: String) = got(code)
        }
        if (asking) { picks.visibility = GONE; say(R.string.bramble_picture_confirm) } else { fillPicks(); show(BitmapFactory.decodeResource(resources, BUILT_IN[0])); restart() }
    }
    private fun fillPicks() {
        picks.removeAllViews(); if (asking) return
        for (r in BUILT_IN) picks.addView(ImageView(context).apply { setImageResource(r); scaleType = ImageView.ScaleType.CENTER_CROP; contentDescription = context.getString(R.string.bramble_picture_pick); setPadding(dp(1), dp(1), dp(1), dp(1)); setBackgroundColor(-1); setOnClickListener { show(BitmapFactory.decodeResource(resources, r)) } }, lp(dp(52), dp(44)).apply { marginEnd = dp(6) })
        if (photos) picks.addView(context.label(context.getString(R.string.bramble_picture_photo), 13f, -1).apply { gravity = Gravity.CENTER; background = Ui.pressable(0xCC000000.toInt()); setPadding(dp(12), 0, dp(12), 0); setOnClickListener { on?.other() } }, lp(WRAP, dp(44)))
    }
    /** A new picture. Spots on the old one mean nothing on it, so it starts over. */
    fun show(b: Bitmap) { pad.picture = Picture.fit(b); if (!asking) restart() }
    /** The one they have. */
    fun ask(b: Bitmap, starts: FloatArray) { pad.picture = b; pad.starts = starts; pad.again() }
    fun wrong() { say(R.string.bramble_picture_wrong); pad.again(); Codes.shake(pad) }
    /** Android turned the code down, as a company's rules can. */
    fun refused() { restart(); say(R.string.bramble_picture_refused) }
    private fun restart() { code = null; pad.starts = null; pad.again(); picks.visibility = VISIBLE; say(R.string.bramble_picture_first) }
    private fun got(c: String) {
        if (asking) { on?.done(c, "", ByteArray(0)); return }
        val before = code
        if (before == null) { code = c; pad.starts = pad.chosen.copyOf(); say(R.string.bramble_picture_again) }
        else if (before != c) { say(R.string.bramble_picture_differs); Codes.shake(pad) }
        else backup(c)
    }
    private fun backup(c: String) {
        val starts = Picture.text(pad.starts!!); val jpg = Picture.jpg(pad.picture!!); pad.isEnabled = false; body.removeAllViews()
        body.addView(col(context).apply { gravity = Gravity.CENTER; setPadding(dp(28), dp(10), dp(28), 0)
            addView(context.label(context.getString(R.string.bramble_picture_backup), 23f, -1, Ui.light).apply { gravity = Gravity.CENTER })
            addView(context.label("${c.take(3)} ${c.drop(3)}", 46f, -1, Ui.light).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(14)); contentDescription = c.toList().joinToString(" ") })
            addView(context.label(context.getString(R.string.bramble_picture_backup_why), 14f, 0xFFD0D0D0.toInt()).apply { gravity = Gravity.CENTER; setLineSpacing(dp(3).toFloat(), 1f) })
        }, lp(MATCH, 0, 1f))
        val ok = foot { on?.done(c, starts, jpg) }.apply { text = context.getString(R.string.bramble_picture_written) }
        body.addView(row(context).apply { addView(View(context), lp(0, 1, 1f)); addView(ok, lp(WRAP, MATCH)) }, lp(MATCH, dp(44)))
    }
    private companion object { val BUILT_IN = intArrayOf(R.drawable.pic_lighthouse, R.drawable.pic_under_leaf, R.drawable.pic_close_up, R.drawable.pic_first_light) }
}
