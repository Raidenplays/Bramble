package ca.itsraiden.bramble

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
    const val ACCENT = 0xFF1BA1E2.toInt()
    const val BG = 0xFF0A0A0A.toInt()
    const val SURFACE = 0xFF1A1A1A.toInt()
    const val RAISED = 0xFF2A2A2A.toInt()
    const val LINE = 0xFF333333.toInt()
    const val TEXT = 0xFFFAFAFA.toInt()
    const val DIM = 0xFF9C9C9C.toInt()
    const val SPARK = 0xFFD9261C.toInt()
    const val BAR = 56
    // The Hub and other reading screens are black on white.
    const val PAPER = 0xFFFCFCFC.toInt()
    const val INK = 0xFF1C1C1C.toInt()
    const val INK2 = 0xFF6A6A6A.toInt()
    const val PLINE = 0xFFDADADA.toInt()
    const val BLUE = 0xFF0A78B8.toInt()
    fun titleBar(): Drawable = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF1392D6.toInt(), 0xFF0A6CA8.toInt()))
    fun actionBar(): Drawable = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF2B2B2B.toInt(), 0xFF101010.toInt()))

    var regular: Typeface = Typeface.DEFAULT; private set
    var light: Typeface = Typeface.DEFAULT; private set
    var medium: Typeface = Typeface.DEFAULT_BOLD; private set
    fun init(c: Context) {
        regular = c.resources.getFont(R.font.open_sans_regular); light = c.resources.getFont(R.font.open_sans_light); medium = c.resources.getFont(R.font.open_sans_semibold)
    }

    fun pressable(color: Int = 0, radius: Float = 0f): Drawable {
        val base = GradientDrawable().apply { setColor(color); cornerRadius = radius }
        val down = GradientDrawable().apply { setColor(ACCENT); alpha = 150; cornerRadius = radius }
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
    fun openNotificationAccess()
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
            if (last) { foot.addView(line(context), lp(MATCH, 1)); foot.addView(r, lp(MATCH, dp(54))) } else items.addView(r, lp(MATCH, dp(54)))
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
fun Context.action(res: Int, name: String, selected: Boolean = false, click: () -> Unit) = col(this).apply {
    gravity = Gravity.CENTER; contentDescription = name
    background = Ui.pressable(if (selected) 0xFF3A3A3A.toInt() else 0)
    addView(icon(res, "", pad = 0), lp(dp(23), dp(23))); addView(label(name, 10.5f, lines = 1).apply { setPadding(0, dp(4), 0, 0) }, lp(WRAP, WRAP))
    setOnClickListener { click() }
}

/** Slanted blue rule that sets the back button apart. */
class Slant(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.ACCENT; strokeWidth = dp(2).toFloat() }
    override fun onDraw(c: Canvas) = c.drawLine(width - dp(2).toFloat(), 0f, dp(2).toFloat(), height.toFloat(), p)
}
