package ca.itsraiden.bramble

import android.content.Context
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageView

/**
 * A new message or a call, shown over whatever is open. Android stops showing its own banners
 * once its shade is hidden, so without this a call could ring with nothing on screen.
 */
class Banner(ctx: Context, private val icon: (HubItem) -> android.graphics.drawable.Drawable?, private val name: (HubItem) -> String, private val reply: (HubItem) -> Unit, private val gone: () -> Unit) : FrameLayout(ctx) {
    var item: HubItem? = null; private set
    private val card = col(ctx).apply { setBackgroundColor(0xFF111111.toInt()) }
    private var closing = false
    private val hide = Runnable { close() }
    init { addView(card, fl(MATCH, WRAP)) }

    fun show(i: HubItem) {
        val first = item == null; item = i; closing = false; card.removeAllViews()
        card.addView(row(context).apply {
            setPadding(dp(12), dp(9), dp(12), dp(9)); background = Ui.pressable(); contentDescription = "${name(i)}: ${i.title}, ${i.text}"
            addView(ImageView(context).apply { setImageDrawable(icon(i)) }, lp(dp(34), dp(34)))
            addView(col(context).apply {
                setPadding(dp(12), 0, 0, 0)
                addView(context.label(i.title.ifEmpty { name(i) }, 15.5f, face = Ui.medium, lines = 1))
                if (i.text.isNotEmpty()) addView(context.label(i.text, 13.5f, 0xFFC8C8C8.toInt(), lines = 2).apply { setPadding(0, dp(2), 0, 0) })
            }, lp(0, WRAP, 1f))
            setOnClickListener { if (!NotifStore.open(context, i)) i.full?.let { NotifStore.fire(context, it) }; close() }
        }, lp(MATCH, WRAP))
        val buttons = i.actions.take(if (i.reply != null) 2 else 3).map { a -> (a.title ?: "").toString() to { a.actionIntent?.let { NotifStore.markRead(i); NotifStore.fire(context, it) }; close() } } +
            (if (i.reply != null) listOf("Reply" to { close(); reply(i) }) else emptyList())
        if (buttons.isNotEmpty()) {
            card.addView(line(context), lp(MATCH, 1))
            card.addView(row(context).apply { buttons.forEachIndexed { n, (t, run) ->
                if (n > 0) addView(line(context), lp(1, MATCH))
                addView(context.label(t, 14.5f, Ui.ACCENT, Ui.medium, 1).apply { gravity = Gravity.CENTER; background = Ui.pressable(); setOnClickListener { run() } }, lp(0, MATCH, 1f))
            } }, lp(MATCH, dp(42)))
        }
        card.addView(line(context, Ui.ACCENT), lp(MATCH, dp(2)))
        removeCallbacks(hide); if (!i.call) postDelayed(hide, 6000)
        card.animate().cancel(); card.alpha = 1f
        if (first) { card.translationY = -dp(110).toFloat(); card.animate().translationY(0f).setDuration(170).start() } else card.translationY = 0f
    }
    fun close() {
        if (closing) return; closing = true; removeCallbacks(hide)
        card.animate().translationY(-card.height.toFloat()).alpha(0f).setDuration(140).withEndAction { if (closing) gone() }.start()
    }

    // Flick it up to put it away. It stays in the Hub.
    private var sy = 0f; private var up = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { sy = e.rawY; up = false }
        if (e.actionMasked == MotionEvent.ACTION_MOVE && sy - e.rawY > slop) up = true
        return up
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (up) card.translationY = (e.rawY - sy).coerceAtMost(0f)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (up) { if (sy - e.rawY > dp(20)) close() else card.animate().translationY(0f).setDuration(100).start() }
        }
        return true
    }
}
