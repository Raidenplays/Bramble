package ca.itsraiden.bramble

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.os.Bundle
import android.os.SystemClock
import android.view.*
import kotlin.math.*

/** Three quick taps on "BrambleOS version" in About phone. */
class EggActivity : Activity() {
    lateinit var egg: Egg
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Ui.init(this); egg = Egg(this); setContentView(egg)
        window.insetsController?.hide(WindowInsets.Type.systemBars()); egg.requestFocus()
    }
}

/**
 * A bramble grows. Pick its berries, and once they're all on the ground they get up again as a wall to knock down.
 * Everything moves in [step], so a test can play it without a clock.
 */
class Egg(ctx: Context, private val running: Boolean = true) : View(ctx) {
    enum class Act { GROW, PICK, GATHER, READY, PLAY, OVER }
    var act = Act.GROW; private set
    private var t = 0f
    private var last = 0L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val prefs = ctx.getSharedPreferences("egg", Context.MODE_PRIVATE)
    private var u = 1f

    /** One berry: part of the bramble, then loose, then a brick. */
    class Berry(var hx: Float, var hy: Float, var r: Float, var kind: Int) {
        var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var loose = false; var squash = 0f; var hits = 1; var fx = 0f; var fy = 0f; var wait = 0f
    }
    class Dew(var x: Float, var y: Float, var vx: Float, var vy: Float)
    private class Bit(var x: Float, var y: Float, var vx: Float, var vy: Float, val color: Int, var life: Float)

    // Where each berry sits in the bunch, back ones first, in berry widths.
    private val bunch = listOf(Triple(-1f, 0f, 1), Triple(1f, 0f, 0), Triple(0f, -.1f, 1), Triple(-1.5f, .86f, 0), Triple(1.5f, .86f, 2), Triple(-.5f, .84f, 3), Triple(.5f, .84f, 1),
        Triple(-1f, 1.7f, 2), Triple(1f, 1.7f, 2), Triple(0f, 1.72f, 0), Triple(-.5f, 2.54f, 2), Triple(.5f, 2.54f, 2), Triple(0f, 3.28f, 0))
        .map { Berry(it.first, it.second, .6f, it.third) }
    val picked get() = bunch.count { it.loose }

    val wall = ArrayList<Berry>()
    val dew = ArrayList<Dew>()
    private val bits = ArrayList<Bit>()
    /** What About phone says. On a system that isn't BrambleOS that's something else, so it's ignored. */
    private val version = runCatching { Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "ro.lineage.display.version") as String }.getOrNull()?.takeIf { Regex("\\d+(\\.\\d+)+").matches(it) } ?: "1.0"
    var score = 0; private set
    var best = prefs.getInt("best", 0); private set
    var lives = 3; private set
    var level = 0; private set
    private var paddle = 0f
    private var push = 0
    private var wide = 0f

    init { isFocusable = true; isFocusableInTouchMode = true; contentDescription = "A bramble. Tap its berries to pick them." }

    private val cell get() = min(width / 9.8f, height / 12.5f)
    private val floor get() = height * .95f
    private val dewR get() = cell * .19f
    private val half get() = cell * if (wide > 0) 1.75f else 1.15f
    val paddleY get() = height * .9f
    val paddleX get() = paddle

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        u = min(w, h) / 100f; paddle = w / 2f
        bunch.forEach { if (!it.loose) home(it) }
        if (act >= Act.GATHER) { place(); if (act == Act.READY) hold() else if (act == Act.PLAY) { act = Act.READY; hold() } }
    }
    private fun home(b: Berry) { b.x = width / 2f + b.hx * 11f * u; b.y = height * .36f + b.hy * 11f * u }
    private fun size(b: Berry) = if (wall.isEmpty()) b.r * 11f * u else cell * .44f

    // ---- what happens ----

    fun step(dt: Float) {
        t += dt
        bits.removeAll { it.life -= dt; it.x += it.vx * dt; it.y += it.vy * dt; it.vy += 160 * u * dt; it.life <= 0 }
        when (act) {
            Act.GROW -> if (t > 3.2f) { act = Act.PICK; t = 0f }
            Act.PICK -> { fall(dt); if (picked == bunch.size && bunch.all { it.y > floor - it.r * 11f * u - u && abs(it.vy) < 6 * u } || picked == bunch.size && t > 4f) gather(0) }
            Act.GATHER -> {
                wall.forEach { b -> val k = ((t - b.wait) / .6f).coerceIn(0f, 1f); val e = 1 - (1 - k).pow(3); b.x = b.fx + (b.hx - b.fx) * e; b.y = b.fy + (b.hy - b.fy) * e - sin(k * PI).toFloat() * 8 * u }
                if (t > 1.5f) { wall.forEach { it.x = it.hx; it.y = it.hy }; act = Act.READY; hold() }
            }
            Act.READY, Act.PLAY -> {
                wide = max(0f, wide - dt); wall.forEach { it.squash = max(0f, it.squash - dt * 5) }
                paddle = (paddle + push * width * .95f * dt).coerceIn(half, width - half)
                if (act == Act.READY) hold() else { val n = ceil(dt * 240).toInt().coerceIn(1, 24); repeat(n) { if (act == Act.PLAY) roll(dt / n) } }
            }
            Act.OVER -> Unit
        }
    }

    private fun fall(dt: Float) = bunch.filter { it.loose }.forEach { b ->
        val r = b.r * 11f * u
        b.vy += 260 * u * dt; b.x += b.vx * dt; b.y += b.vy * dt
        if (b.y > floor - r) { b.y = floor - r; b.vy = if (b.vy > 14 * u) -b.vy * .45f else 0f; b.vx *= .7f; b.squash = min(1f, abs(b.vy) / (60 * u)) }
        if (b.x < r) { b.x = r; b.vx = abs(b.vx) }; if (b.x > width - r) { b.x = width - r; b.vx = -abs(b.vx) }
        b.squash = max(0f, b.squash - dt * 4)
    }

    private fun gather(n: Int) {
        val from = if (wall.isEmpty() && n == 0) bunch.map { it.x to it.y } else emptyList()
        level = n; wall.clear()
        levels[n % levels.size].forEachIndexed { r, line -> line.forEachIndexed { c, k ->
            val kind = "pvrdgt".indexOf(k); if (kind >= 0) wall += Berry(c.toFloat(), r.toFloat(), 0f, kind).apply { if (kind == THORNY) hits = 2 }
        } }
        wall.forEachIndexed { i, b -> val (x, y) = from.getOrNull(i % max(1, from.size)) ?: (width * (i % 7) / 6f to height * 1.05f); b.fx = x; b.fy = y; b.x = x; b.y = y; b.wait = i * .9f / wall.size; b.vx = b.hx; b.vy = b.hy }
        place(); dew.clear(); act = Act.GATHER; t = 0f
    }
    /** vx and vy keep a brick's column and row, as it has no speed of its own. */
    private fun place() = wall.forEach { it.hx = width / 2f + (it.vx - 4) * cell * 1.04f; it.hy = height * .17f + it.vy * cell * .92f; if (act >= Act.READY) { it.x = it.hx; it.y = it.hy } }

    private fun hold() { if (dew.size != 1) { dew.clear(); dew += Dew(0f, 0f, 0f, 0f) }; dew[0].apply { x = paddle; y = paddleY - cell * .4f - dewR } }
    private val pace get() = cell * (7.2f + min(level, 8) * .55f)
    fun launch() {
        when (act) {
            Act.READY -> { act = Act.PLAY; dew[0].apply { vx = pace * .35f * if (paddle < width / 2) 1 else -1; vy = -pace * .93f } }
            Act.OVER -> { score = 0; lives = 3; gather(0) }
            else -> Unit
        }
    }

    private fun roll(dt: Float) {
        val lost = ArrayList<Dew>(); val fresh = ArrayList<Dew>()
        for (d in dew) {
            d.x += d.vx * dt; d.y += d.vy * dt
            if (d.x < dewR) { d.x = dewR; d.vx = abs(d.vx) }; if (d.x > width - dewR) { d.x = width - dewR; d.vx = -abs(d.vx) }
            if (d.y < height * .09f + dewR) { d.y = height * .09f + dewR; d.vy = abs(d.vy) }
            if (d.vy > 0 && d.y > paddleY - cell * .4f - dewR && d.y < paddleY + cell * .25f && abs(d.x - paddle) < half + dewR) {
                // Off the end of the leaf goes out flat, off the middle goes up.
                val a = ((d.x - paddle) / half).coerceIn(-1f, 1f) * 1.05f
                d.vx = sin(a) * pace; d.vy = -cos(a) * pace; buzz(HapticFeedbackConstants.CLOCK_TICK)
            }
            val b = wall.firstOrNull { hypot(d.x - it.x, d.y - it.y) < dewR + cell * .44f }
            if (b != null) {
                val l = hypot(d.x - b.x, d.y - b.y).coerceAtLeast(.01f); val nx = (d.x - b.x) / l; val ny = (d.y - b.y) / l; val into = d.vx * nx + d.vy * ny
                if (into < 0) {
                    d.vx -= 2 * into * nx; d.vy -= 2 * into * ny
                    // Never so flat that it just goes side to side.
                    if (abs(d.vy) < pace * .25f) d.vy = pace * .25f * if (d.vy < 0) -1 else 1
                    val s = pace / hypot(d.vx, d.vy); d.vx *= s; d.vy *= s
                    b.squash = 1f
                    if (--b.hits <= 0) { wall -= b; burst(b); score += 10 * (level + 1); buzz(HapticFeedbackConstants.KEYBOARD_TAP)
                        if (b.kind == GOLD) { fresh += Dew(b.x, b.y, -pace * .5f, pace * .86f); wide = 12f } }
                }
            }
            if (d.y > height + dewR) lost += d
        }
        dew.removeAll(lost.toSet()); dew += fresh
        if (wall.isEmpty()) { gather(level + 1); return }
        if (dew.isEmpty()) { lives--; wide = 0f; buzz(HapticFeedbackConstants.LONG_PRESS)
            if (lives > 0) { act = Act.READY; hold() } else { act = Act.OVER; t = 0f; if (score > best) { best = score; prefs.edit().putInt("best", best).apply() } } }
    }
    private fun burst(b: Berry) = repeat(9) { i -> val a = i * 2 * PI / 9 + b.x; bits += Bit(b.x, b.y, (cos(a) * 34 * u).toFloat(), (sin(a) * 34 * u).toFloat() - 18 * u, if (i % 3 == 0) light[b.kind] else base[b.kind], .55f) }
    private fun buzz(k: Int) { performHapticFeedback(k) }

    private fun pick(b: Berry) { b.loose = true; b.vx = b.hx * 16 * u; b.vy = -55 * u; b.squash = 1f; t = 0f; buzz(HapticFeedbackConstants.KEYBOARD_TAP) }

    // ---- hands ----

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = e.getX(e.actionIndex); val y = e.getY(e.actionIndex)
                if (act == Act.PICK) bunch.filter { !it.loose }.lastOrNull { hypot(it.x - x, it.y - y) < it.r * 12f * u }?.let(::pick)
                if (act == Act.PLAY || act == Act.READY) paddle = x.coerceIn(half, width - half)
            }
            MotionEvent.ACTION_MOVE -> if (act == Act.PLAY || act == Act.READY) paddle = e.x.coerceIn(half, width - half)
            MotionEvent.ACTION_UP -> { performClick(); if (act == Act.READY || act == Act.OVER && t > .6f) launch() }
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
    /** Sliding a thumb over the keys, on a phone whose keyboard is a touchpad. */
    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_SCROLL) return super.onGenericMotionEvent(e)
        paddle = (paddle - e.getAxisValue(MotionEvent.AXIS_HSCROLL) * cell).coerceIn(half, width - half); return true
    }
    /** The left half of the keyboard goes left and the right half goes right. */
    private fun side(k: Int) = when (k) {
        in LEFT -> -1; in RIGHT -> 1; else -> 0
    }
    override fun onKeyDown(k: Int, e: KeyEvent): Boolean {
        if (k == KeyEvent.KEYCODE_SPACE || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_DPAD_CENTER) {
            if (e.repeatCount == 0) if (act == Act.PICK) bunch.lastOrNull { !it.loose }?.let(::pick) else launch()
            return true
        }
        val s = side(k); if (s == 0) return super.onKeyDown(k, e)
        push = s; return true
    }
    override fun onKeyUp(k: Int, e: KeyEvent): Boolean { val s = side(k); if (s == 0) return super.onKeyUp(k, e); if (push == s) push = 0; return true }

    // ---- how it looks ----

    override fun onDraw(c: Canvas) {
        if (running) { val now = SystemClock.uptimeMillis(); if (last != 0L) step(((now - last) / 1000f).coerceAtMost(.05f)); last = now; postInvalidateOnAnimation() }
        sky(c)
        if (act <= Act.PICK) bramble(c) else game(c)
        bits.forEach { p.color = it.color; p.alpha = (it.life / .55f * 255).toInt().coerceIn(0, 255); c.drawCircle(it.x, it.y, u * 1.3f, p) }; p.alpha = 255
    }

    private fun sky(c: Canvas) {
        p.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), intArrayOf(0xFF120C2E.toInt(), 0xFF2C2260.toInt(), 0xFF6B3F7A.toInt()), floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p); p.shader = null
        stars.forEachIndexed { i, (x, y) -> p.color = 0xFFF6E7B8.toInt(); p.alpha = (70 + 60 * sin(SystemClock.uptimeMillis() / 900.0 + i)).toInt(); c.drawCircle(x * width, y * height, u * if (i % 3 == 0) .55f else .35f, p) }
        p.color = 0xFF173A2B.toInt(); p.alpha = 255
        path.reset(); path.moveTo(0f, height.toFloat()); path.lineTo(0f, height * .965f); path.quadTo(width * .3f, height * .93f, width * .55f, height * .955f); path.quadTo(width * .8f, height * .975f, width.toFloat(), height * .94f); path.lineTo(width.toFloat(), height.toFloat()); path.close(); c.drawPath(path, p)
    }

    private val path = Path(); private val part = Path()
    private fun ease(from: Float, len: Float) = if (act != Act.GROW) 1f else { val k = ((t - from) / len).coerceIn(0f, 1f); 1 - (1 - k).pow(3) }
    /** Overshoots a little, the way something springy pops out. */
    private fun pop(from: Float) = if (act != Act.GROW) 1f else { val k = ((t - from) / .4f).coerceIn(0f, 1f); if (k == 0f) 0f else 1 + 2.7f * (k - 1).pow(3) + 1.7f * (k - 1).pow(2) }

    private fun bramble(c: Canvas) {
        val cx = width / 2f; val top = height * .36f
        path.reset(); path.moveTo(width * .04f, height * .965f); path.cubicTo(width * .02f, height * .5f, cx - 34 * u, height * .04f, cx, top - 12 * u)
        val m = PathMeasure(path, false); part.reset(); m.getSegment(0f, m.length * ease(0f, 1.3f), part, true)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 2.4f * u; p.color = 0xFF2F7A53.toInt(); c.drawPath(part, p)
        p.style = Paint.Style.FILL
        val at = FloatArray(2)
        listOf(.28f to -150f, .45f to -20f, .62f to -140f).forEachIndexed { i, (k, a) -> m.getPosTan(m.length * k, at, null); leaf(c, at[0], at[1], 17 * u * pop(.5f + i * .25f), a) }
        leaf(c, cx, top - 9 * u, 21 * u * pop(1.35f), -158f); leaf(c, cx, top - 9 * u, 21 * u * pop(1.45f), -22f)
        bunch.forEachIndexed { i, b -> berry(c, b.x, b.y, size(b) * if (b.loose) 1f else pop(1.6f + i * .09f), b.kind, b.squash) }
        val a = (ease(2.5f, .7f) * 255).toInt()
        if (picked == 0) {
            words.typeface = Ui.light; words.textSize = 8.6f * u; words.color = -1; words.alpha = a; c.drawText("BrambleOS", cx, height * .88f, words)
            words.typeface = Ui.regular; words.textSize = 4.2f * u; words.alpha = a * 3 / 4; c.drawText(version, cx, height * .93f, words); words.alpha = 255
        }
    }

    private fun game(c: Canvas) {
        wall.forEach { berry(c, it.x, it.y, cell * .44f, it.kind, it.squash); if (it.kind == THORNY && it.hits > 1) thorns(c, it) }
        if (act == Act.GATHER && level > 0 || act == Act.READY && score == 0 && lives == 3) words.alpha = 255
        // the leaf you steer
        if (act != Act.GATHER) {
            leaf(c, paddle - half, paddleY, half * 2, 0f)
            dew.forEach { d -> p.color = 0xFFD9F3FF.toInt(); c.drawCircle(d.x, d.y, dewR, p); p.color = -1; c.drawCircle(d.x - dewR * .3f, d.y - dewR * .35f, dewR * .32f, p) }
        }
        val top = height * .065f
        words.typeface = Ui.medium; words.textSize = 4.6f * u; words.color = -1; words.textAlign = Paint.Align.LEFT; c.drawText("$score", 4 * u, top, words)
        words.textAlign = Paint.Align.CENTER; words.typeface = Ui.regular; words.textSize = 3.7f * u; words.color = 0xCCFFFFFF.toInt(); c.drawText("Best ${max(best, score)}", width / 2f, top, words)
        repeat(lives) { leaf(c, width - (5f + (it + 1) * 8f) * u, top - 1.2f * u, 7 * u, -20f) }
        val (big, small) = when (act) {
            Act.READY -> if (score == 0 && lives == 3) "Bramble Breaker" to "Slide to move. Let go, or press Space, to start" else "Ready" to "Let go, or press Space"
            Act.OVER -> (if (score > 0 && score == best) "Best yet: $score" else "Squashed!") to "Tap, or press Space, to play again"
            Act.GATHER -> if (level > 0) "Bramble ${level + 1}" to "" else "" to ""
            else -> "" to ""
        }
        words.typeface = Ui.light; words.textSize = 8 * u; words.color = -1; c.drawText(big, width / 2f, height * .72f, words)
        words.typeface = Ui.regular; words.textSize = 3.7f * u; words.color = 0xCCFFFFFF.toInt(); c.drawText(small, width / 2f, height * .775f, words)
    }

    private fun berry(c: Canvas, x: Float, y: Float, r: Float, kind: Int, squash: Float) {
        if (r <= 0) return
        c.save(); c.translate(x, y); c.scale(1 + squash * .16f, 1 - squash * .16f)
        p.color = dark[kind]; c.drawCircle(0f, 0f, r, p)
        p.color = base[kind]; c.save(); path.reset(); path.addCircle(0f, 0f, r, Path.Direction.CW); c.clipPath(path); c.drawCircle(-r * .12f, -r * .2f, r * .94f, p); c.restore()
        p.color = light[kind]; c.rotate(-18f, -r * .36f, -r * .4f); c.drawOval(-r * .62f, -r * .58f, -r * .1f, -r * .22f, p)
        c.restore()
    }
    private fun thorns(c: Canvas, b: Berry) {
        p.color = 0xFFBFD98A.toInt(); val r = cell * .44f
        for (i in 0 until 8) { c.save(); c.translate(b.x, b.y); c.rotate(i * 45f + 22); path.reset(); path.moveTo(-r * .16f, -r * .86f); path.lineTo(0f, -r * 1.24f); path.lineTo(r * .16f, -r * .86f); path.close(); c.drawPath(path, p); c.restore() }
    }
    private fun leaf(c: Canvas, x: Float, y: Float, len: Float, angle: Float) {
        if (len <= 0) return
        c.save(); c.translate(x, y); c.rotate(angle); val w = min(len * .3f, cell * .5f + 4 * u)
        p.color = 0xFF8ADBA9.toInt(); path.reset(); path.moveTo(0f, 0f); path.cubicTo(len * .25f, -w, len * .75f, -w, len, 0f); path.close(); c.drawPath(path, p)
        p.color = 0xFF3F9467.toInt(); path.reset(); path.moveTo(0f, 0f); path.cubicTo(len * .25f, w, len * .75f, w, len, 0f); path.close(); c.drawPath(path, p)
        c.restore()
    }

    companion object {
        private const val GOLD = 4; private const val THORNY = 5
        // purple, violet, red, deep purple, gold, thorny
        private val base = intArrayOf(0xFF6A4BC0.toInt(), 0xFF7C5ED0.toInt(), 0xFFBC4A82.toInt(), 0xFF8F73DE.toInt(), 0xFFF0A93C.toInt(), 0xFF3C4A86.toInt())
        private val dark = intArrayOf(0xFF4C3296.toInt(), 0xFF5B3FAE.toInt(), 0xFF8F2F60.toInt(), 0xFF6A4BC0.toInt(), 0xFFB97517.toInt(), 0xFF25305E.toInt())
        private val light = intArrayOf(0xFFB9A7EC.toInt(), 0xFFCFC2F5.toInt(), 0xFFEBA9C9.toInt(), 0xFFDDD3F9.toInt(), 0xFFFCE3B0.toInt(), 0xFF93A3DD.toInt())
        private val stars = listOf(.08f to .1f, .2f to .22f, .31f to .07f, .47f to .13f, .62f to .05f, .74f to .17f, .9f to .09f, .95f to .3f, .05f to .42f, .86f to .46f, .14f to .6f, .93f to .64f, .7f to .3f, .27f to .38f)
        private val LEFT = setOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_V)
        private val RIGHT = setOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_Y, KeyEvent.KEYCODE_U, KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_O, KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_H, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_L, KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_M)
        // p purple, v violet, r red, d light purple, g gold (a second dewdrop and a longer leaf), t thorny (takes two)
        private val levels = listOf(
            listOf(".ppppppp.", "vvvvgvvvv", "rrrr.rrrr", ".pp...pp."),
            listOf(".rr...rr.", "rddr.rddr", "rdddgdddr", ".rdddddr.", "..rdddr..", "...rrr..."),
            listOf("....g....", "..vvpvv..", ".vtvpvtv.", ".vvvpvvv.", "..tvpvt..", "....t...."),
            listOf("p.r.p.r.p", ".t.v.v.t.", "r.p.g.p.r", ".v.t.t.v.", "p.r.p.r.p"),
            listOf("tttt.tttt", "t..rrr..t", "t.rgdgr.t", "t..rrr..t", "ttt...ttt"))
    }
}
