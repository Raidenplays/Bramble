package ca.itsraiden.bramble

import ca.itsraiden.bramble.system.R
import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.*

/** Shared look: flat black surfaces split by hairlines, square corners, one blue, red only for "new". */
object Ui {
    const val ACCENT = 0xFF0092CC.toInt()
    /** Whatever is selected or pressed. */
    const val DEEP = 0xFF087099.toInt()
    const val BG = 0xFF000000.toInt()
    const val SURFACE = 0xFF1E1E1E.toInt()
    const val RAISED = 0xFF2A2A2A.toInt()
    const val LINE = 0xFF333333.toInt()
    const val TEXT = 0xFFFAFAFA.toInt()
    const val DIM = 0xFF9C9C9C.toInt()
    const val SPARK = 0xFFD9261C.toInt()
    const val BAR = 56
    /** Taller on a square phone, where it stands alone under three rows of icons. */
    fun bar(c: Context) = if (c.square) 65 else BAR
    // The Hub and other reading screens are black on white, or the other way round in dark mode.
    var dark = false; private set
    /** Goes by the system's dark mode from here on. A screen calls this before it's built. */
    fun follow(c: Context) { dark = c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES }
    private fun of(light: Long, night: Long) = (if (dark) night else light).toInt()
    val PAPER get() = of(0xFFFFFFFF, 0xFF000000)
    /** Title and action bars. */
    val BAND get() = of(0xFFEFEFEF, 0xFF262626)
    val INK get() = of(0xFF262626, 0xFFFAFAFA)
    val INK2 get() = of(0xFF6A6A6A, 0xFFA8A8A8)
    /** The second line of a message, and when it came. */
    val INK3 get() = of(0xFF7A7A7A, 0xFF949494)
    val PLINE get() = of(0xFFDADADA, 0xFF2A2A2A)
    /** Between a title bar's buttons. */
    val EDGE get() = of(0xFFD2D2D2, 0xFF464646)
    /** The name of a day, and the line under it. */
    val HEAD get() = of(0xFF606060, 0xFFB4B4B4)
    val RULE get() = of(0xFFC4C4C4, 0xFF3C3C3C)
    /** A plain button, and one held down. */
    val KEY get() = of(0xFFE6E6E6, 0xFF303030)
    val KEY_DOWN get() = of(0xFFD0D0D0, 0xFF464646)
    /** A conversation: what's behind it, and what's on each side. */
    val SKY get() = of(0xFFCCE0E5, 0xFF12252B)
    val THEIRS get() = of(0xFFFFFFFF, 0xFF262626)
    val MINE get() = of(0xFFE3F3F9, 0xFF0B3B52)
    /** The lime of the tour, as writing. */
    val LEAF get() = of(0xFF5F7A00, 0xFFB2CC4A)
    const val BLUE = 0xFF0092CC.toInt()
    /** BlackBerry 10.3's title bar: light, flat, with a thin blue rule underneath. */
    fun titleBar(c: Context): Drawable = object : Drawable() {
        private val p = Paint(); private val rule = 2 * c.resources.displayMetrics.density
        override fun draw(c: Canvas) {
            val b = bounds; p.shader = null; p.color = BAND; c.drawRect(b, p)
            p.shader = LinearGradient(b.left.toFloat(), 0f, b.right.toFloat(), 0f, DEEP, ACCENT, Shader.TileMode.CLAMP)
            c.drawRect(b.left.toFloat(), b.bottom - rule, b.right.toFloat(), b.bottom.toFloat(), p)
        }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: ColorFilter?) {}
        @Deprecated("") override fun getOpacity() = PixelFormat.OPAQUE
    }

    var regular: Typeface = Typeface.DEFAULT; private set
    var light: Typeface = Typeface.DEFAULT; private set
    var medium: Typeface = Typeface.DEFAULT_BOLD; private set
    fun init(c: Context) {
        regular = c.resources.getFont(R.font.open_sans_regular); light = c.resources.getFont(R.font.open_sans_light); medium = c.resources.getFont(R.font.open_sans_semibold)
    }

    fun pressable(color: Int = 0, radius: Float = 0f): Drawable {
        val base = GradientDrawable().apply { setColor(color); cornerRadius = radius }
        val down = GradientDrawable().apply { setColor(DEEP); alpha = 190; cornerRadius = radius }
        // A solid blue press, not a ripple.
        return LayerDrawable(arrayOf(base, StateListDrawable().apply { setExitFadeDuration(160); addState(intArrayOf(android.R.attr.state_pressed), down); addState(intArrayOf(), ColorDrawable(0)) }))
    }

    private val ray = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SPARK }

    /** The "something new" mark: a white spark on a red disc, or a bare red spark when tiny. */
    fun spark(c: Canvas, cx: Float, cy: Float, r: Float, badge: Boolean = true) {
        if (badge) c.drawCircle(cx, cy, r, disc)
        val s = if (badge) r * .56f else r
        ray.color = if (badge) -1 else SPARK; ray.strokeWidth = s * .38f
        for (i in 0 until 4) {
            val a = Math.PI * i / 4 + Math.PI / 8
            val x = (Math.cos(a) * s).toFloat(); val y = (Math.sin(a) * s).toFloat()
            c.drawLine(cx - x, cy - y, cx + x, cy + y, ray)
        }
    }
}

fun View.dp(v: Number) = (v.toFloat() * resources.displayMetrics.density + .5f).toInt()
fun View.buzz() = performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
/** Square keyboard phones, as opposed to tall ones. */
/** The status bar, in dp. A Classic's is thinner than a tall phone's needs to be. */
val Context.stripDp get() = if (square) 20 else 26
val Context.square get() = resources.configuration.run { screenHeightDp < screenWidthDp * 1.25f }
/**
 * The Titan Pocket counts its small square screen as 524 dp across, which leaves everything tiny and spread out.
 * Bramble lays itself out as if it were 360, close to the real size of a BlackBerry's. Null where nothing needs changing.
 */
fun Context.roomier(): android.content.res.Configuration? {
    val m = resources.displayMetrics; val c = resources.configuration
    val w = c.screenWidthDp * m.density; val h = c.screenHeightDp * m.density
    if (c.screenWidthDp <= 400 || h >= w * 1.25f || w >= h * 1.25f || w > 1100) return null
    val d = w / 360f
    return android.content.res.Configuration().apply { densityDpi = (d * 160).toInt(); screenWidthDp = 360; screenHeightDp = (h / d).toInt(); smallestScreenWidthDp = minOf(360, screenHeightDp) }
}

fun Context.label(text: CharSequence = "", size: Float = 15f, color: Int = Ui.TEXT, face: Typeface = Ui.regular, lines: Int = 0) =
    TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); typeface = face; includeFontPadding = false
        if (lines > 0) { maxLines = lines; ellipsize = android.text.TextUtils.TruncateAt.END }
    }

fun Context.icon(res: Int, desc: String, tint: Int = Ui.TEXT, pad: Int = 16, click: ((View) -> Unit)? = null) =
    ImageView(this).apply {
        setImageResource(res); setColorFilter(tint); contentDescription = desc
        setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
        if (click != null) { background = Ui.pressable(); setOnClickListener(click) }
    }

fun row(ctx: Context, gravity: Int = Gravity.CENTER_VERTICAL) = LinearLayout(ctx).apply { this.gravity = gravity }
fun col(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
fun line(ctx: Context, color: Int = Ui.LINE) = View(ctx).apply { setBackgroundColor(color) }
const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
fun fl(w: Int, h: Int, g: Int = Gravity.NO_GRAVITY) = FrameLayout.LayoutParams(w, h, g)

/** An entry in the slide-in side menu. */
class MenuItem(val icon: Int, val title: String, val on: Boolean = false, val run: () -> Unit)

/** What the Hub needs from whatever is showing it. The launcher implements this now; a system window can later. */
interface HubHost {
    fun leaveHub()
    fun menu(title: String, items: List<MenuItem>)
    fun launch(pkg: String)
    fun appName(pkg: String): String
    fun appIcon(pkg: String): Drawable?
    /** Whether notification access is on, or null where there's no such switch because the Hub is built in. */
    fun access(): Boolean? = null
    fun openNotificationAccess() {}
    fun search()
    /** A notification was just opened in its app. */
    fun opened() {}
    fun start(i: android.content.Intent)
}

/** Panel that slides in from the right. Deleting always sits alone at the bottom, away from everything else. */
class SideMenu(ctx: Context) : FrameLayout(ctx) {
    private val scrim = View(ctx).apply { setBackgroundColor(0x8C000000.toInt()); setOnClickListener { close() } }
    private val items = col(ctx)
    private val foot = col(ctx)
    private val title = ctx.label("", 15f, Ui.DIM, lines = 2)
    private val panel = col(ctx).apply {
        setBackgroundColor(Ui.SURFACE); isClickable = true
        addView(title.apply { setPadding(dp(18), dp(18), dp(14), dp(14)) }); addView(line(ctx), lp(MATCH, 1))
        addView(ScrollView(ctx).apply { addView(items, fl(MATCH, WRAP)) }, lp(MATCH, 0, 1f)); addView(foot, lp(MATCH, WRAP))
    }
    val isOpen get() = visibility == VISIBLE
    private val w = dp(232)

    init { visibility = GONE; addView(scrim, fl(MATCH, MATCH)); addView(panel, fl(w, MATCH, Gravity.END)) }

    fun show(name: String, list: List<MenuItem>) {
        items.removeAllViews(); foot.removeAllViews(); title.text = name
        for (m in list) {
            val last = m.icon == R.drawable.i_trash
            val r = row(context).apply {
                background = Ui.pressable()
                addView(context.icon(m.icon, "", if (m.on) Ui.ACCENT else Ui.TEXT, 15), lp(dp(54), dp(54)))
                addView(context.label(m.title, 16f, if (m.on) Ui.ACCENT else Ui.TEXT, lines = 2), lp(0, WRAP, 1f))
                setOnClickListener { close(); m.run() }
            }
            if (last) { foot.addView(line(context), lp(MATCH, 1)); foot.addView(r, lp(MATCH, dp(54))) } else { items.addView(r, lp(MATCH, dp(50))); items.addView(line(context), lp(MATCH, 1)) }
        }
        visibility = VISIBLE; panel.translationX = w.toFloat(); scrim.alpha = 0f
        panel.animate().translationX(0f).setDuration(170).setListener(null).start(); scrim.animate().alpha(1f).setDuration(170).start()
    }

    fun close() {
        if (!isOpen) return
        scrim.animate().alpha(0f).setDuration(130).start()
        panel.animate().translationX(w.toFloat()).setDuration(130).withEndAction { visibility = GONE }.start()
    }
}

/** An action bar button: icon with its name underneath. */
fun Context.action(res: Int, name: String, click: () -> Unit) = col(this).apply {
    gravity = Gravity.CENTER; contentDescription = name; background = Ui.pressable()
    addView(icon(res, "", Ui.INK, 0), lp(dp(24), dp(24))); addView(label(name, 10.5f, Ui.INK, lines = 1).apply { setPadding(0, dp(4), 0, 0) }, lp(WRAP, WRAP))
    setOnClickListener { click() }
}

/**
 * The bar along the bottom of BlackBerry 10.3's apps. The thing you do most sits in the middle in a blue circle that
 * stands above the bar, with one action either side of it. Lay it over the bottom of the page, [HEIGHT] + [RISE] tall.
 */
class ActionBar(ctx: Context, start: View, left: View?, mainIcon: Int, mainName: String, right: View?, end: View?, main: () -> Unit) : FrameLayout(ctx) {
    private val circle = ctx.icon(mainIcon, mainName, -1, 13)
    private val name = ctx.label(mainName, 10.5f, Ui.INK, lines = 1)
    init {
        addView(View(ctx).apply { setBackgroundColor(Ui.BAND and 0xFFFFFF or 0xFA000000.toInt()); isClickable = true }, fl(MATCH, dp(HEIGHT), Gravity.BOTTOM))
        addView(start, fl(dp(54), dp(HEIGHT), Gravity.BOTTOM or Gravity.START))
        left?.let { addView(it, fl(dp(SIDE), dp(HEIGHT), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { rightMargin = dp(69) }) }
        right?.let { addView(it, fl(dp(SIDE), dp(HEIGHT), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { leftMargin = dp(69) }) }
        end?.let { addView(it, fl(dp(48), dp(HEIGHT), Gravity.BOTTOM or Gravity.END)) }
        fun disc(c: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c) }
        circle.background = StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_pressed), disc(Ui.DEEP)); addState(intArrayOf(), disc(Ui.ACCENT)) }
        addView(circle, fl(dp(48), dp(48), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        addView(name, fl(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(3) })
        circle.setOnClickListener { main() }
    }
    fun set(icon: Int, text: String) { circle.setImageResource(icon); circle.contentDescription = text; name.text = text }
    companion object { const val HEIGHT = 48; const val RISE = 16; const val SIDE = 66 }
}

/** Slanted blue rule that sets the back button apart. */
class Slant(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.ACCENT; strokeWidth = dp(2).toFloat() }
    override fun onDraw(c: Canvas) = c.drawLine(width - dp(2).toFloat(), 0f, dp(2).toFloat(), height.toFloat(), p)
}
