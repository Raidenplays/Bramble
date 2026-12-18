package ca.itsraiden.bramble

import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.*
import android.widget.*

/**
 * The wallpaper settings, in place of Android's "Wallpaper and style". BB10 had two buttons for this, "Select Home Screen
 * Wallpaper" and "Select Lock Screen Wallpaper", then the pictures, then a crop with Done. So does this.
 * Other apps get here too: a picture's "Set as" opens it at the crop.
 */
class WallpaperActivity : Activity() {
    lateinit var page: WallpaperPage; private set
    override fun attachBaseContext(c: Context) { super.attachBaseContext(c); c.roomier()?.let(::applyOverrideConfiguration) }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Ui.init(this); Ui.follow(this); window.setDecorFitsSystemWindows(false)
        page = WallpaperPage(this, { which -> picking = which; browse() }, { finish() }, ::bars); picking = b?.getInt("picking") ?: 0
        page.setOnApplyWindowInsetsListener { _, i -> i.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()).let { page.edges(it.top, it.bottom) }; i }
        setContentView(page)
        if (b == null) intent.picture()?.let { if (!page.crop(it, 0)) { sorry(); finish() } } else b.getString("crop")?.let { page.crop(Uri.parse(it), b.getInt("which")) }
    }
    private var picking = 0
    private fun Intent.picture(): Uri? = if (action == WallpaperManager.ACTION_CROP_AND_SET_WALLPAPER || action == Intent.ACTION_ATTACH_DATA) data else null
    private fun browse() { runCatching { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 1) }.onFailure { Toast.makeText(this, "No app can show your pictures", Toast.LENGTH_SHORT).show() } }
    @Deprecated("Deprecated in Java") override fun onActivityResult(r: Int, code: Int, d: Intent?) { val u = d?.data; if (code == RESULT_OK && u != null && !page.crop(u, picking)) sorry() }
    private fun sorry() = Toast.makeText(this, "That picture couldn't be opened", Toast.LENGTH_SHORT).show()
    /** Out of the way for the crop, so what's framed is what the whole screen will show. */
    private fun bars(show: Boolean) { window.insetsController?.run { systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; if (show) show(WindowInsets.Type.systemBars()) else hide(WindowInsets.Type.systemBars()) } }
    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putInt("picking", picking); page.from?.let { b.putString("crop", it.toString()); b.putInt("which", page.which) } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); recreate() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (!page.back()) finish() }
}

/** BrambleOS's own pictures, from the package that holds nothing else. */
class Papers(c: Context) {
    class Paper(val name: String, private val res: android.content.res.Resources, private val full: Int, private val small: Int) {
        fun thumb(): Drawable? = runCatching { res.getDrawable(small, null) }.getOrNull()
        fun open(): Bitmap? = runCatching { BitmapFactory.decodeResource(res, full) }.getOrNull()
    }
    val all: List<Paper> = runCatching {
        val r = c.packageManager.getResourcesForApplication(PKG)
        IDS.mapNotNull { id -> val f = r.getIdentifier(id, "drawable", PKG); val s = r.getIdentifier(id + "_small", "drawable", PKG); val n = r.getIdentifier(id, "string", PKG); if (f == 0) null else Paper(if (n == 0) id else r.getString(n), r, f, if (s == 0) f else s) }
    }.getOrElse { emptyList() }
    companion object {
        const val PKG = "ca.itsraiden.bramble.wallpapers"
        val IDS = listOf("bramble", "close_up", "under_leaf", "first_light", "night_hedge", "after_rain", "lighthouse", "blue_ribbon", "ember", "facets", "first_snow", "slate")
    }
}

class WallpaperPage(ctx: Context, private val browse: (Int) -> Unit, private val leave: () -> Unit, private val bars: (Boolean) -> Unit = {}, private val papers: Papers = Papers(ctx)) : FrameLayout(ctx) {
    private val wm = ctx.getSystemService(WallpaperManager::class.java)
    private val title = ctx.label("Wallpaper", 17f, Ui.INK, Ui.medium, 1)
    private val head = row(ctx).apply {
        background = Ui.titleBar(ctx); setPadding(0, 0, dp(8), dp(2))
        addView(ctx.icon(R.drawable.i_back, "Back", Ui.INK, 12) { if (!back()) leave() }, lp(dp(44), MATCH)); addView(title, lp(0, WRAP, 1f))
    }
    private val room = FrameLayout(ctx)
    private val main = col(ctx).apply { setBackgroundColor(Ui.PAPER); addView(head, lp(MATCH, dp(if (ctx.square) 40 else 50))); addView(room, lp(MATCH, 0, 1f)) }
    private val top = View(ctx).apply { setBackgroundColor(Ui.BG) }
    private var crop: Crop? = null
    private val ask = SideMenu(ctx)
    /** Whose wallpaper is being chosen: [HOME], [LOCK] or both. 0 asks at the end. */
    var which = 0; private set
    /** The picture being cropped, when it came from outside. */
    var from: Uri? = null; private set
    private var choosing = false
    private var under = 0
    @Volatile var busy = false; private set

    init { setBackgroundColor(Ui.PAPER); addView(main, fl(MATCH, MATCH)); addView(top, fl(MATCH, 0)); addView(ask, fl(MATCH, MATCH)); front() }

    fun edges(t: Int, b: Int) { under = b; (main.layoutParams as LayoutParams).topMargin = t; top.layoutParams.height = t; room.setPadding(0, 0, 0, b); crop?.lift(b); requestLayout() }

    private fun front() {
        choosing = false; title.text = "Wallpaper"; room.removeAllViews(); val same = runCatching { wm.getWallpaperId(LOCK) }.getOrDefault(-1) < 0
        room.addView(ScrollView(context).apply { addView(col(context).apply {
            addView(row(context).apply { setPadding(dp(12), dp(12), dp(12), dp(12)); addView(now(HOME, "Home screen"), lp(0, WRAP, 1f).apply { marginEnd = dp(12) }); addView(now(LOCK, "Lock screen"), lp(0, WRAP, 1f)) })
            addView(line(context, Ui.PLINE), lp(MATCH, 1))
            entry("Select Home screen wallpaper") { choose(HOME) }; entry("Select Lock screen wallpaper") { choose(LOCK) }
            if (!same) entry("Use the Home screen's on both") { save("Both screens match") { wm.clear(LOCK) } }
        }, fl(MATCH, WRAP)) }, fl(MATCH, MATCH))
    }
    private fun LinearLayout.entry(t: String, run: () -> Unit) {
        addView(context.label(t, 15.5f, Ui.INK, lines = 2).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), 0, dp(14), 0); background = Ui.pressable(); setOnClickListener { if (!busy) run() } }, lp(MATCH, dp(46)))
        addView(line(context, Ui.PLINE), lp(MATCH, 1))
    }
    private fun now(w: Int, t: String) = col(context).apply {
        contentDescription = "$t. Change it"; isClickable = true; setOnClickListener { if (!busy) choose(w) }
        addView(object : ImageView(context) { override fun onMeasure(a: Int, b: Int) { val m = resources.displayMetrics; val x = MeasureSpec.getSize(a); setMeasuredDimension(x, minOf(x * m.heightPixels / m.widthPixels, dp(200))) } }.apply {
            scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(Ui.KEY); foreground = Ui.pressable(); setImageDrawable(current(w)) }, lp(MATCH, WRAP))
        addView(context.label(t, 13.5f, Ui.INK2, lines = 1).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) }, lp(MATCH, WRAP))
    }
    /** The lock screen shows the home screen's until it's given its own, and both start out as the picture BrambleOS came with. */
    private fun current(w: Int): Drawable? = runCatching {
        ((if (w == LOCK) wm.getWallpaperFile(LOCK) else null) ?: wm.getWallpaperFile(HOME))?.use { f -> BitmapFactory.decodeFileDescriptor(f.fileDescriptor, null, BitmapFactory.Options().apply { inSampleSize = 2 })?.let { BitmapDrawable(resources, it) } } ?: wm.getBuiltInDrawable(HOME)
    }.getOrElse { Log.w("Wallpaper", "current", it); null }

    private fun choose(w: Int) {
        which = w; choosing = true; title.text = if (w == LOCK) "Lock screen wallpaper" else "Home screen wallpaper"; room.removeAllViews()
        val grid = GridLayout(context).apply { columnCount = 3; setPadding(dp(6), dp(6), dp(6), dp(6)) }
        fun cell(name: String, v: View, run: () -> Unit) = grid.addView(col(context).apply {
            contentDescription = name; isClickable = true; foreground = Ui.pressable(); setPadding(dp(4), dp(4), dp(4), dp(4)); setOnClickListener { run() }
            addView(v, lp(MATCH, dp(84))); addView(context.label(name, 11.5f, Ui.INK2, lines = 1).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(2)) }, lp(MATCH, WRAP))
        }, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply { width = 0 })
        cell("Your pictures", context.icon(R.drawable.i_folder, "", Ui.BLUE, 24).apply { setBackgroundColor(Ui.KEY) }) { browse(w) }
        for (p in papers.all) cell(p.name, ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(Ui.KEY); setImageDrawable(p.thumb()) }) { p.open()?.let { show(it, null) } }
        room.addView(ScrollView(context).apply { addView(grid, fl(MATCH, WRAP)) }, fl(MATCH, MATCH))
    }

    /** A picture from somewhere else. False if it can't be read. */
    fun crop(u: Uri, w: Int): Boolean {
        val b = runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, u)) { d, i, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = maxOf(i.size.width, i.size.height) / 2400f; if (k > 1) d.setTargetSize((i.size.width / k).toInt().coerceAtLeast(1), (i.size.height / k).toInt().coerceAtLeast(1)) } }.getOrElse { Log.w("Wallpaper", "open", it); return false }
        which = w; show(b, u); return true
    }
    private fun show(b: Bitmap, u: Uri?) {
        from = u; crop?.let { removeView(it) }; bars(false)
        crop = Crop(context, b, { shut() }) { done(it) }.also { it.lift(under); addView(it, indexOfChild(ask), fl(MATCH, MATCH)) }
    }
    private fun shut() { crop?.let { removeView(it) }; crop = null; from = null; bars(true); if (which == 0) leave() }
    private fun done(b: Bitmap) {
        if (busy) return
        fun put(w: Int) { val only = w == LOCK; save(if (w == HOME or LOCK) "Wallpaper changed" else if (only) "Lock screen changed" else "Home screen changed") { wm.setBitmap(b, null, true, w); Unit } }
        if (which != 0) put(which) else ask.show("Use this picture for", listOf(MenuItem(R.drawable.i_home, "Home screen") { put(HOME) }, MenuItem(R.drawable.i_lock, "Lock screen") { put(LOCK) }, MenuItem(R.drawable.i_frames, "Both") { put(HOME or LOCK) }))
    }
    private fun save(said: String, run: () -> Unit) {
        busy = true; val outside = which == 0 && from != null
        Thread {
            val ok = runCatching(run).onFailure { Log.w("Wallpaper", "save", it) }.isSuccess
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                busy = false; Toast.makeText(context, if (ok) said else "That didn't work. Try another picture.", Toast.LENGTH_SHORT).show()
                if (ok) { shut(); if (!outside) front() }
            }
        }.start()
    }
    /** One step back, or false from the first page. */
    fun back(): Boolean = when { busy -> true; ask.isOpen -> { ask.close(); true }; crop != null -> { shut(); true }; choosing -> { front(); true }; else -> false }

    companion object { const val HOME = WallpaperManager.FLAG_SYSTEM; const val LOCK = WallpaperManager.FLAG_LOCK }
}

/** A picture behind the whole screen, to be moved and pinched until it sits right. It always covers the screen. */
class Crop(ctx: Context, private var pic: Bitmap, cancel: () -> Unit, private val done: (Bitmap) -> Unit) : FrameLayout(ctx) {
    private var k = 1f; private var x = 0f; private var y = 0f; private var fit = 1f
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pinch = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(d: ScaleGestureDetector): Boolean { zoom(d.scaleFactor, d.focusX, d.focusY); return true } })
    private val drag = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onScroll(a: MotionEvent?, b: MotionEvent, dx: Float, dy: Float): Boolean { x -= dx; y -= dy; settle(); return true }
        override fun onDoubleTap(e: MotionEvent): Boolean { if (k > fit * 1.05f) zoom(fit / k, e.x, e.y) else zoom(2f, e.x, e.y); return true }
    })
    private val bar = ActionBar(ctx, ctx.icon(R.drawable.i_back, "Cancel", Ui.INK, 14) { cancel() }, null, R.drawable.i_check, "Done", ctx.action(R.drawable.i_rotate, "Rotate") { turn() }, null) { if (width > 0) done(result()) }
    init { setWillNotDraw(false); setBackgroundColor(Ui.BG); isClickable = true; contentDescription = "Drag to move the picture, pinch to zoom"; addView(bar, fl(MATCH, dp(ActionBar.HEIGHT + ActionBar.RISE), Gravity.BOTTOM)) }
    fun lift(b: Int) { (bar.layoutParams as LayoutParams).bottomMargin = b; bar.requestLayout() }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = cover()
    private fun cover() { if (width == 0 || height == 0) return; fit = maxOf(width / pic.width.toFloat(), height / pic.height.toFloat()); k = fit; x = (width - pic.width * k) / 2; y = (height - pic.height * k) / 2; invalidate() }
    private fun zoom(by: Float, cx: Float, cy: Float) { val n = (k * by).coerceIn(fit, fit * 6); x = cx - (cx - x) * n / k; y = cy - (cy - y) * n / k; k = n; settle() }
    private fun settle() { x = x.coerceIn(minOf(0f, width - pic.width * k), 0f); y = y.coerceIn(minOf(0f, height - pic.height * k), 0f); invalidate() }
    private fun turn() { pic = Bitmap.createBitmap(pic, 0, 0, pic.width, pic.height, Matrix().apply { postRotate(90f) }, true); cover() }
    private fun paint(c: Canvas) { c.save(); c.translate(x, y); c.scale(k, k); c.drawBitmap(pic, 0f, 0f, p); c.restore() }
    override fun onDraw(c: Canvas) = paint(c)
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); if (!pinch.isInProgress) drag.onTouchEvent(e); return true }
    fun result(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { paint(Canvas(it)) }
}
