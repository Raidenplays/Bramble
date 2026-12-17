package ca.itsraiden.bramble

import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build

/**
 * Bramble's tile for an app from somewhere else: the app's own one-colour symbol, which many ship for Android's themed
 * icons, lit and shaded like the icons drawn for BrambleOS, on a tile in the app's own colour. Nothing is redrawn.
 * If it has none but its picture is all one colour, that does the same job. Any other app keeps its whole icon, and one too old to fill a tile gets one to sit on.
 */
object Tiles {
    fun make(own: Drawable, px: Int): Bitmap {
        if (own !is AdaptiveIconDrawable) return plinth(own, px)
        val m = if (Build.VERSION.SDK_INT >= 33) own.monochrome else null
        return m?.let { symbol(it, own, px, false) } ?: own.foreground?.let { symbol(it, own, px, true) } ?: Apps.tile(own, px)
    }

    private fun blank(px: Int) = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    /** Rounded corners, a gradient down, and the faint light from above that every tile has. */
    private fun dress(px: Int, top: Int, low: Int, inside: (Canvas) -> Unit): Bitmap {
        val b = blank(px); val c = Canvas(b); val s = px.toFloat(); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, s, top, low, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p); inside(c)
        p.shader = LinearGradient(0f, 0f, 0f, s, intArrayOf(0x2EFFFFFF, 0, 0x24000000), null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p)
        // Cutting the corners last keeps their edge smooth.
        val out = blank(px); p.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); Canvas(out).drawRoundRect(0f, 0f, s, s, s * .07f, s * .07f, p); return out
    }
    private fun plinth(own: Drawable, px: Int) = dress(px, 0xFFF6F6F6.toInt(), 0xFFC9CDD2.toInt()) { c -> val e = (px * .13f).toInt(); own.setBounds(e, e, px - e, px - e); own.draw(c) }

    private fun symbol(m: Drawable, own: AdaptiveIconDrawable, px: Int, flat: Boolean): Bitmap? {
        // Drawn big first, to find out where the symbol really sits in the room it was given.
        val n = 216; val shape = blank(n); m.mutate().run { if (!flat) setTintList(null); setBounds(0, 0, n, n); draw(Canvas(shape)) }
        val a = IntArray(n * n); shape.getPixels(a, 0, n, 0, 0, n, n); var l = n; var t = n; var r = -1; var d = -1; var full = 0
        for (y in 0 until n) for (x in 0 until n) if (Color.alpha(a[y * n + x]) > 40) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > d) d = y; if (Color.alpha(a[y * n + x]) > 200) full++ }
        // Some apps send nothing, or a solid block. Their whole icon is better than either.
        if (r < 0) return null; val w = r - l + 1; val h = d - t + 1
        if (minOf(w, h) < n / 20 || w > n * .8f && h > n * .8f && full > w * h * .75f) return null
        if (flat && !oneColour(a)) return null
        val (top, low) = colours(Apps.tile(own, 48)); val k = px * .7f / maxOf(w, h); val ink = IntArray(4)
        // Then drawn again at the size it's shown, so its edges stay sharp.
        val mask = blank(px).also { val z = Math.round(n * k); Canvas(it).run { translate(px / 2f - (l + w / 2f) * k, px / 2f - (t + h / 2f) * k); m.setBounds(0, 0, z, z); m.draw(this) } }
        val lit = blank(px); Canvas(lit).run {
            drawBitmap(mask, 0f, 0f, null)
            val y0 = px / 2f - h * k / 2; val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN); shader = LinearGradient(0f, y0, 0f, y0 + h * k, Color.WHITE, blend(Color.WHITE, top, .2f), Shader.TileMode.CLAMP) }
            drawRect(0f, 0f, px.toFloat(), px.toFloat(), p)
        }
        return dress(px, top, low) { c ->
            c.drawBitmap(mask, 0f, px * .028f, Paint().apply { colorFilter = PorterDuffColorFilter(0x47000000, PorterDuff.Mode.SRC_IN) })
            c.drawBitmap(lit, 0f, 0f, null)
        }
    }
    /** Whether a picture is a single flat colour, give or take a stray edge. */
    private fun oneColour(a: IntArray): Boolean {
        val on = a.filter { Color.alpha(it) > 120 }; if (on.isEmpty()) return false
        fun mid(f: (Int) -> Int) = on.map(f).sorted()[on.size / 2]
        val r = mid(Color::red); val g = mid(Color::green); val b = mid(Color::blue)
        return on.count { maxOf(Math.abs(Color.red(it) - r), Math.abs(Color.green(it) - g), Math.abs(Color.blue(it) - b)) > 28 } < on.size * .02f
    }
    private fun blend(a: Int, b: Int, f: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt())

    /** The app's strongest colour, as deep as the tiles of Bramble's own icons. Black and white apps get slate. */
    fun colours(icon: Bitmap): Pair<Int, Int> {
        val n = icon.width; val a = IntArray(n * icon.height); icon.getPixels(a, 0, n, 0, 0, n, icon.height); val hsv = FloatArray(3)
        val weight = FloatArray(24); val sx = FloatArray(24); val sy = FloatArray(24); val sat = FloatArray(24); var seen = 0
        for (p in a) {
            if (Color.alpha(p) < 128) continue; seen++; Color.colorToHSV(p, hsv); if (hsv[1] < .25f || hsv[2] < .25f) continue
            val i = (hsv[0] / 15).toInt().coerceIn(0, 23); val w = hsv[1] * hsv[2]; val r = Math.toRadians(hsv[0].toDouble()); weight[i] += w; sx[i] += (Math.cos(r) * w).toFloat(); sy[i] += (Math.sin(r) * w).toFloat(); sat[i] += hsv[1] * w
        }
        // Neighbouring hues count together, so a gradient isn't outvoted by one flat patch.
        fun near(f: FloatArray, i: Int) = f[i] + f[(i + 1) % 24] + f[(i + 23) % 24]
        val best = (0 until 24).maxByOrNull { near(weight, it) }!!; val w = near(weight, best)
        if (seen == 0 || w < seen * .03f) return 0xFF56626D.toInt() to 0xFF1F272E.toInt()
        val hue = ((Math.toDegrees(Math.atan2(near(sy, best).toDouble(), near(sx, best).toDouble())) + 360) % 360).toFloat(); val s = (near(sat, best) / w).coerceIn(.5f, .82f)
        // Yellow and orange turn to mud when they're this dark, so they stay lighter.
        val warm = hue in 20f..70f; return Color.HSVToColor(floatArrayOf(hue, s, if (warm) .88f else .78f)) to Color.HSVToColor(floatArrayOf(if (warm) hue - 12 else hue, (s + .12f).coerceAtMost(.9f), if (warm) .56f else .43f))
    }
}
