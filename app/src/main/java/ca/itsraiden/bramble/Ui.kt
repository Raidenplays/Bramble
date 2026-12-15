package ca.itsraiden.bramble

import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.*

/** Shared look: near-black surfaces, one blue accent, red only for "new". */
object Ui {
    const val ACCENT = 0xFF12A5E0.toInt()
    const val BG = 0xFF101214.toInt()
    const val SURFACE = 0xFF1B1E21.toInt()
    const val RAISED = 0xFF282C30.toInt()
    const val LINE = 0xFF2C3034.toInt()
    const val TEXT = 0xFFF4F6F7.toInt()
    const val DIM = 0xFF9BA3A9.toInt()
    const val SPARK = 0xFFE8372C.toInt()
    const val BAR = 56

    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val light: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)

    fun pressable(color: Int = 0, radius: Float = 0f): Drawable {
        val base = GradientDrawable().apply { setColor(color); cornerRadius = radius }
        val mask = GradientDrawable().apply { setColor(-1); cornerRadius = radius }
        return RippleDrawable(android.content.res.ColorStateList.valueOf(0x5512A5E0), base, mask)
    }

    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SPARK; strokeCap = Paint.Cap.ROUND }

    /** The "something new" mark. */
    fun spark(c: Canvas, cx: Float, cy: Float, r: Float) {
        sparkPaint.strokeWidth = r * .42f
        for (i in 0 until 4) {
            val a = Math.PI * i / 4
            val x = (Math.cos(a) * r).toFloat(); val y = (Math.sin(a) * r).toFloat()
            c.drawLine(cx - x, cy - y, cx + x, cy + y, sparkPaint)
        }
    }
}

fun View.dp(v: Number) = (v.toFloat() * resources.displayMetrics.density + .5f).toInt()
fun View.buzz() = performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

fun Context.label(text: CharSequence = "", size: Float = 15f, color: Int = Ui.TEXT, face: Typeface = Typeface.DEFAULT, lines: Int = 0) =
    TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); typeface = face
        if (lines > 0) { maxLines = lines; ellipsize = android.text.TextUtils.TruncateAt.END }
    }

fun Context.icon(res: Int, desc: String, tint: Int = Ui.TEXT, pad: Int = 16, click: ((View) -> Unit)? = null) =
    ImageView(this).apply {
        setImageResource(res); setColorFilter(tint); contentDescription = desc
        setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
        if (click != null) { background = Ui.pressable(radius = dp(4).toFloat()); setOnClickListener(click) }
    }

fun row(ctx: Context, gravity: Int = Gravity.CENTER_VERTICAL) = LinearLayout(ctx).apply { this.gravity = gravity }
fun col(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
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
}

/** Dark panel that slides in from the right edge over a dimmed screen. */
class SideMenu(ctx: Context) : FrameLayout(ctx) {
    private val scrim = View(ctx).apply { setBackgroundColor(0x99000000.toInt()); setOnClickListener { close() } }
    private val panel = col(ctx).apply { setBackgroundColor(Ui.SURFACE); isClickable = true }
    private val scroll = ScrollView(ctx).apply { addView(panel, fl(MATCH, WRAP)); setBackgroundColor(Ui.SURFACE) }
    val isOpen get() = visibility == VISIBLE

    init {
        visibility = GONE
        addView(scrim, fl(MATCH, MATCH)); addView(scroll, fl(dp(256), MATCH, Gravity.END))
    }

    fun show(title: String, items: List<MenuItem>) {
        panel.removeAllViews()
        panel.addView(context.label(title, 20f, face = Ui.light, lines = 2).apply { setPadding(dp(20), dp(28), dp(16), dp(20)) })
        for (m in items) panel.addView(row(context).apply {
            background = Ui.pressable(); minimumHeight = dp(56)
            addView(context.icon(m.icon, "", if (m.on) Ui.ACCENT else Ui.DIM, 16), lp(dp(60), dp(56)))
            addView(context.label(m.title, 16f, if (m.on) Ui.ACCENT else Ui.TEXT), lp(0, WRAP, 1f))
            setOnClickListener { close(); m.run() }
        }, lp(MATCH, WRAP))
        visibility = VISIBLE
        scroll.translationX = dp(256).toFloat(); scrim.alpha = 0f
        scroll.animate().translationX(0f).setDuration(180).setListener(null).start()
        scrim.animate().alpha(1f).setDuration(180).start()
    }

    fun close() {
        if (!isOpen) return
        scrim.animate().alpha(0f).setDuration(140).start()
        scroll.animate().translationX(dp(256).toFloat()).setDuration(140).withEndAction { visibility = GONE }.start()
    }
}
