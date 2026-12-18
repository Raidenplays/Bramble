package ca.itsraiden.bramble

import ca.itsraiden.bramble.system.R
import android.content.*
import android.graphics.*
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.Settings
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.view.View

/** Bramble's own status bar: battery and alerts on the left, clock in the middle, signal on the right. */
class StatusStrip(ctx: Context) : View(ctx) {
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; textAlign = Paint.Align.CENTER; typeface = Ui.regular; setShadowLayer(dp(2).toFloat(), 0f, 0f, 0x99000000.toInt()) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; style = Paint.Style.STROKE; strokeWidth = dp(1.2).toFloat() }
    /** The lock screen has a bigger clock of its own. */
    var clock = true
    /** Whether anything new is waiting in the Hub. */
    var news: () -> Boolean = { NotifStore.spark() }
    /** Only its background: Android's own bar is showing on top of it. */
    var blank = false
    private val sq = ctx.square
    private var level = 100; private var charging = false
    private val mark = BatteryMark(ctx) { onLevel(level); invalidate() }
    /** The bar gives the level in numbers itself. */
    val says get() = mark.mode != BatteryMark.OFF
    /** Horizontal span of a camera cutout, so the clock can step aside. */
    var cutout: Rect? = null; set(v) { if (field != v) { field = v; invalidate() } }
    private val icons = HashMap<Int, Drawable>()
    private val filter = IntentFilter().apply {
        addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
        addAction(Intent.ACTION_BATTERY_CHANGED); addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
    }
    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_BATTERY_CHANGED) {
                val max = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / max; charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0; onLevel(level)
            }
            invalidate()
        }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); mark.start(); context.registerReceiver(rx, filter) }
    override fun onDetachedFromWindow() { mark.stop(); runCatching { context.unregisterReceiver(rx) }; super.onDetachedFromWindow() }

    private fun icon(c: Canvas, res: Int, x: Float, cy: Float, s: Float) {
        icons.getOrPut(res) { context.getDrawable(res)!!.mutate() }.apply { setTint(-1); setBounds(x.toInt(), (cy - s / 2).toInt(), (x + s).toInt(), (cy + s / 2).toInt()); draw(c) }
    }
    private fun signal(): Int = runCatching { context.getSystemService(TelephonyManager::class.java).signalStrength?.level ?: 0 }.getOrDefault(0)
    private fun onWifi(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java); cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }.getOrDefault(false)

    /** Battery level, for the lock screen to spell out. */
    var onLevel: (Int) -> Unit = {}
    override fun onDraw(c: Canvas) {
        if (blank) return
        val cy = height / 2f; val u = dp(1).toFloat(); val pad = dp(if (sq) 5.5f else 12f).toFloat(); val s = dp(if (sq) 13 else 14).toFloat(); val wide = if (sq) 22 else 20
        // battery
        val inside = mark.mode == BatteryMark.INSIDE; val tall = if (inside) 6f else 5f
        val b = RectF(pad, cy - tall * u, pad + (wide + if (inside) 4 else 0) * u, cy + tall * u)
        c.drawRoundRect(b, u, u, edge); c.drawRect(b.right + u, cy - 2 * u, b.right + 2.6f * u, cy + 2 * u, fill)
        val low = level <= 15 && !charging; fill.color = if (low) Ui.SPARK else -1; val gap = if (inside) 1.4f * u else 2 * u
        val full = RectF(b.left + gap, b.top + gap, b.left + gap + (b.width() - 2 * gap) * level / 100f, b.bottom - gap)
        c.drawRect(full, fill); fill.color = -1
        var x = b.right + 8 * u
        if (says) {
            val n = "$level"; text.typeface = Ui.medium; text.clearShadowLayer()
            if (inside) {
                // Dark where the battery is full and white where it's empty, so it reads at any level.
                text.textAlign = Paint.Align.CENTER; text.textSize = (if (level == 100) 8.6f else 9.8f) * u; val y = cy + text.textSize * .357f
                c.save(); c.clipRect(full); text.color = if (low) -1 else 0xFF101010.toInt(); c.drawText(n, b.centerX(), y, text); c.restore()
                c.save(); c.clipRect(full.right, b.top, b.right, b.bottom); text.color = -1; c.drawText(n, b.centerX(), y, text); c.restore()
            } else {
                x = b.right + 5 * u; text.typeface = Ui.regular; text.textAlign = Paint.Align.LEFT; text.textSize = 12 * u; text.setShadowLayer(2 * u, 0f, 0f, 0x99000000.toInt()); c.drawText("$n%", x, cy + text.textSize * .357f, text); x += text.measureText("$n%") + 5 * u
            }
            text.color = -1; text.setShadowLayer(2 * u, 0f, 0f, 0x99000000.toInt())
        }
        if (charging) {
            c.drawPath(Path().apply { moveTo(x + 5 * u, cy - 6 * u); lineTo(x, cy + u); lineTo(x + 3.4f * u, cy + u); lineTo(x + 2 * u, cy + 6 * u); lineTo(x + 7 * u, cy - u); lineTo(x + 3.6f * u, cy - u); close() }, fill); x += 12 * u
        }
        if (context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock != null) { icon(c, R.drawable.i_alarm, x, cy, s); x += s + 5 * u }
        when (context.getSystemService(AudioManager::class.java).ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> { icon(c, R.drawable.i_vibrate, x, cy, s); x += s + 5 * u }
            AudioManager.RINGER_MODE_SILENT -> { icon(c, R.drawable.i_mute, x, cy, s); x += s + 5 * u }
        }
        if (news()) { Ui.spark(c, x + 7 * u, cy, 7 * u); x += 18 * u }
        // signal
        var r = width - pad
        if (Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1) { icon(c, R.drawable.i_airplane, r - s, cy, s); r -= s + 6 * u }
        else {
            val lv = signal()
            for (i in 0 until 5) { val bx = r - (5 - i) * 3.4f * u; fill.alpha = if (i < lv * 5 / 4f) 255 else 80; c.drawRect(bx, cy + 5 * u - (2.5f + i * 1.9f) * u, bx + 2.2f * u, cy + 5 * u, fill) }
            fill.alpha = 255; r -= 22 * u
        }
        if (onWifi()) icon(c, R.drawable.i_wifi, r - s, cy, s)
        if (!clock) return
        // clock
        // Thin figures with a small AM or PM after them.
        val sd = resources.displayMetrics.scaledDensity; val day = DateFormat.is24HourFormat(context); val now = System.currentTimeMillis()
        val t = DateFormat.format(if (day) "H:mm" else "h:mm", now).toString(); val m = if (day) "" else DateFormat.format("a", now).toString().uppercase()
        text.typeface = Ui.light; text.textSize = 17.5f * sd; val tw = text.measureText(t); text.typeface = Ui.regular; text.textSize = 8.5f * sd; val mw = if (day) 0f else text.measureText(m) + 2 * u; val w = tw + mw
        val cut = cutout; var tx = width / 2f
        if (cut != null && cut.left < tx + w / 2 + 6 * u && cut.right > tx - w / 2 - 6 * u) tx = cut.left - w / 2 - 10 * u
        text.textAlign = Paint.Align.LEFT; text.typeface = Ui.light; text.textSize = 17.5f * sd; val base = cy + text.textSize * .357f
        c.drawText(t, tx - w / 2, base, text); text.typeface = Ui.regular; text.textSize = 8.5f * sd; if (!day) c.drawText(m, tx - w / 2 + tw + 2 * u, base, text)
    }
}
