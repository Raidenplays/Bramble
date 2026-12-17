package ca.itsraiden.bramble.messenger

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.*
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/** The page with BlackBerry 10.3's bar underneath, and the steps for linking a phone in front of it until one is. */
class MessengerActivity : Activity(), Link.Host {
    private lateinit var web: GeckoView; private lateinit var bar: Bar; private lateinit var steps: View; private lateinit var trouble: View; private lateinit var busy: ProgressBar
    private var picked: ((List<Uri>) -> Unit)? = null
    private var signing = false

    /** The Titan counts its small screen as 524 dp across, which leaves everything tiny. Lay out as if it were 360. */
    override fun attachBaseContext(c: Context) {
        val m = c.resources.displayMetrics; val k = c.resources.configuration; val w = k.screenWidthDp * m.density; val h = k.screenHeightDp * m.density
        if (k.screenWidthDp <= 400 || h >= w * 1.25f || w >= h * 1.25f || w > 1100) return super.attachBaseContext(c)
        val d = w / 360f
        super.attachBaseContext(c.createConfigurationContext(Configuration().apply { densityDpi = (d * 160).toInt(); screenWidthDp = 360; screenHeightDp = (h / d).toInt(); smallestScreenWidthDp = minOf(360, screenHeightDp) }))
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        web = GeckoView(this); bar = Bar(this); steps = Steps(this) { signing = true; changed(Link.screen); if (Link.screen.name != "signin") Link.signIn() }; trouble = trouble()
        busy = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { isIndeterminate = true; visibility = View.GONE }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK); clipChildren = false
            addView(FrameLayout(context).apply {
                setBackgroundColor(Color.WHITE)
                val fill = FrameLayout.LayoutParams(-1, -1); addView(web, fill); addView(steps, fill); addView(trouble, fill)
                addView(busy, FrameLayout.LayoutParams(-1, dp(14), Gravity.TOP))
            }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(bar, LinearLayout.LayoutParams(-1, dp(48)))
        }
        root.setOnApplyWindowInsetsListener { v, i -> val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout()); v.setPadding(b.left, b.top, b.right, b.bottom); WindowInsets.CONSUMED }
        setContentView(root)
        onBackInvokedDispatcherCompat()
        Link.channels(this)
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != 0) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Link.start(this); intent?.let(::tapped); changed(Link.screen)
    }
    private fun onBackInvokedDispatcherCompat() { if (android.os.Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { goBack() } }
    @Deprecated("") override fun onBackPressed() = goBack()
    private fun goBack() { if (signing && !Link.screen.linked && Link.screen.name != "google") { signing = false; changed(Link.screen) } else if (!Link.back()) moveTaskToBack(true) }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); tapped(i) }
    private fun tapped(i: Intent) { if (i.action == "open") i.getStringExtra("tag")?.let(Link::opened) }
    override fun onStart() { super.onStart(); Link.host = this; Link.session?.let(::attach); Link.visible(true); changed(Link.screen) }
    override fun onStop() { Link.visible(false); if (Link.host === this) Link.host = null; if (web.session != null) web.releaseSession(); super.onStop() }

    override fun attach(s: GeckoSession) { if (web.session !== s) { if (web.session != null) web.releaseSession(); web.setSession(s) } }
    override fun changed(s: Screen) {
        if (s.linked) signing = false
        // Their page already says "Sign in" once ours has been read.
        steps.visibility = if (!signing && (s.name == "signin" || s.name == "other" && !Link.wasLinked(this))) View.VISIBLE else View.GONE
        bar.show(s)
    }
    override fun loading(on: Boolean) { busy.visibility = if (on) View.VISIBLE else View.GONE }
    override fun failed(on: Boolean) { trouble.visibility = if (on) View.VISIBLE else View.GONE }

    override fun pickFiles(many: Boolean, types: Array<String>, done: (List<Uri>) -> Unit) {
        picked?.invoke(emptyList()); picked = done
        val t = types.filter { '/' in it }
        try { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(t.singleOrNull() ?: "*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many).apply { if (t.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, t.toTypedArray()) }, 2) }
        catch (_: Exception) { picked = null; done(emptyList()) }
    }
    @Deprecated("") override fun onActivityResult(r: Int, code: Int, d: Intent?) {
        if (r != 2) return super.onActivityResult(r, code, d)
        val f = picked ?: return; picked = null
        f(if (code != RESULT_OK || d == null) emptyList() else d.clipData?.let { c -> List(c.itemCount) { c.getItemAt(it).uri } } ?: listOfNotNull(d.data))
    }
    override fun ask(title: String?, text: String?, done: (Boolean) -> Unit) {
        var yes = false
        AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton(android.R.string.ok) { _, _ -> yes = true }.setNegativeButton(android.R.string.cancel, null).setOnDismissListener { done(yes) }.show()
    }

    private fun trouble() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.WHITE); isClickable = true; visibility = View.GONE
        addView(context.text(R.string.no_network, 20f)); addView(context.button(R.string.retry) { failed(false); Link.reload() }, LinearLayout.LayoutParams(dp(160), dp(44)).apply { topMargin = dp(16) })
    }

    companion object {
        const val BLUE = 0xFF0092CC.toInt(); const val DEEP = 0xFF087099.toInt(); const val INK = 0xFF262626.toInt(); const val DIM = 0xFF5C5C5C.toInt(); const val BAND = 0xFFEFEFEF.toInt()
        fun pressed(up: Int, down: Int) = StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(down)); addState(intArrayOf(), ColorDrawable(up)) }
    }
}

fun View.dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
fun Context.dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()

class TitleBar(private val d: Float) : Drawable() {
    private val p = Paint()
    override fun draw(c: Canvas) { val b = bounds; p.color = MessengerActivity.BAND; c.drawRect(b, p); p.color = MessengerActivity.BLUE; c.drawRect(b.left.toFloat(), b.bottom - 2 * d, b.right.toFloat(), b.bottom.toFloat(), p) }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = PixelFormat.OPAQUE
}

/** Light, with the slanted blue line by Back. The buttons press the page's own. */
class Bar(c: Context) : FrameLayout(c) {
    private val back = icon(R.drawable.ic_back, "Back") { (context as? Activity)?.onBackPressed() }
    private val slant = object : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MessengerActivity.BLUE; strokeWidth = dp(2).toFloat() }
        override fun onDraw(k: Canvas) = k.drawLine(width - dp(2).toFloat(), 0f, dp(2).toFloat(), height.toFloat(), p)
    }
    private val people = action(R.drawable.ic_people, "People") { Link.press("people") }
    private val send = action(R.drawable.ic_send, "Send") { Link.press("send") }
    private val new = icon(R.drawable.ic_new, "New chat") { Link.press("new") }.apply {
        setColorFilter(Color.WHITE); elevation = dp(2).toFloat(); translationY = -dp(14).toFloat()
        background = StateListDrawable().apply { for ((on, c) in listOf(true to MessengerActivity.DEEP, false to MessengerActivity.BLUE)) addState(if (on) intArrayOf(android.R.attr.state_pressed) else intArrayOf(), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c) }) }
    }
    private val more = icon(R.drawable.ic_more, "More") { Link.press("more") }
    init {
        setBackgroundColor(MessengerActivity.BAND); visibility = GONE; clipChildren = false
        addView(back, LayoutParams(dp(50), -1)); addView(slant, LayoutParams(dp(14), -1).apply { leftMargin = dp(50) })
        addView(people, LayoutParams(dp(80), -1, Gravity.CENTER_HORIZONTAL).apply { rightMargin = dp(30) }); addView(send, LayoutParams(dp(80), -1, Gravity.CENTER_HORIZONTAL).apply { leftMargin = dp(52) })
        addView(new, LayoutParams(dp(48), dp(48), Gravity.CENTER_HORIZONTAL)); addView(more, LayoutParams(dp(48), -1, Gravity.END))
    }
    fun show(s: Screen) {
        fun View.on(b: Boolean) { visibility = if (b) VISIBLE else GONE }
        this.on(s.linked); val chat = s.name == "chat"; val list = s.name == "list"
        back.on(!list); slant.on(!list); people.on(chat); send.on(chat); new.on(list); more.on(chat || list)
        send.isEnabled = s.canSend; send.alpha = if (s.canSend) 1f else .4f
    }
    private fun icon(r: Int, d: String, run: () -> Unit) = ImageView(context).apply {
        setImageResource(r); setColorFilter(MessengerActivity.INK); contentDescription = d; scaleType = ImageView.ScaleType.CENTER
        background = MessengerActivity.pressed(0, 0xFFB9DCEA.toInt()); setOnClickListener { run() }
    }
    private fun action(r: Int, t: String, run: () -> Unit) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; contentDescription = t; background = MessengerActivity.pressed(0, 0xFFB9DCEA.toInt()); setOnClickListener { if (isEnabled) run() }
        addView(ImageView(context).apply { setImageResource(r); setColorFilter(MessengerActivity.INK) }, LinearLayout.LayoutParams(dp(24), dp(24)))
        addView(TextView(context).apply { text = t; textSize = 11f; gravity = Gravity.CENTER; setTextColor(MessengerActivity.INK) })
    }
}

/** How to link a phone, before handing over to Google's own sign-in. */
class Steps(c: Context, go: () -> Unit) : LinearLayout(c) {
    init {
        orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE); isClickable = true
        addView(context.text(R.string.link_title, 18f, true).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(10), dp(2)); background = TitleBar(resources.displayMetrics.density) }, LinearLayout.LayoutParams(-1, dp(40)))
        addView(ScrollView(context).apply { addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(12))
            listOf(R.string.link_1, R.string.link_2, R.string.link_3).forEachIndexed { n, t -> addView(LinearLayout(context).apply {
                setPadding(0, dp(5), 0, dp(5)); isBaselineAligned = false
                addView(TextView(context).apply { text = "${n + 1}"; textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; typeface = Typeface.create(Typeface.SANS_SERIF, 600, false); background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(BLUE) } }, LinearLayout.LayoutParams(dp(24), dp(24)))
                addView(context.text(t, 14.5f).apply { setPadding(dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
            }) }
            addView(context.button(R.string.link_go, go), LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8) })
            addView(context.text(R.string.app_long, 12.5f, true, DIM).apply { setPadding(0, dp(12), 0, 0) })
            addView(context.text(R.string.link_note, 12.5f, color = DIM).apply { setPadding(0, dp(2), 0, 0) })
        }) }, LinearLayout.LayoutParams(-1, 0, 1f))
    }
}

private const val INK = MessengerActivity.INK; private const val DIM = MessengerActivity.DIM; private const val BLUE = MessengerActivity.BLUE
fun Context.text(res: Int, size: Float, bold: Boolean = false, color: Int = INK) = TextView(this).apply { setText(res); textSize = size; setTextColor(color); if (bold) typeface = Typeface.create(Typeface.SANS_SERIF, 600, false) }
fun Context.button(res: Int, run: () -> Unit) = text(res, 16f, true, Color.WHITE).apply {
    gravity = Gravity.CENTER; background = MessengerActivity.pressed(BLUE, MessengerActivity.DEEP); setOnClickListener { run() }
}
