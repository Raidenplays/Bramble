package ca.itsraiden.bramble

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
    private var level = 100; private var charging = false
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
                level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / max; charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            }
            invalidate()
        }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); context.registerReceiver(rx, filter) }
    override fun onDetachedFromWindow() { runCatching { context.unregisterReceiver(rx) }; super.onDetachedFromWindow() }

    private fun icon(c: Canvas, res: Int, x: Float, cy: Float, s: Float) {
        icons.getOrPut(res) { context.getDrawable(res)!!.mutate() }.apply { setTint(-1); setBounds(x.toInt(), (cy - s / 2).toInt(), (x + s).toInt(), (cy + s / 2).toInt()); draw(c) }
    }
    private fun signal(): Int = runCatching { context.getSystemService(TelephonyManager::class.java).signalStrength?.level ?: 0 }.getOrDefault(0)
    private fun onWifi(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java); cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }.getOrDefault(false)

    override fun onDraw(c: Canvas) {
        val cy = height / 2f; val u = dp(1).toFloat(); val pad = dp(12).toFloat(); val s = dp(14).toFloat()
        // battery
        val b = RectF(pad, cy - 5 * u, pad + 20 * u, cy + 5 * u)
        c.drawRoundRect(b, u, u, edge); c.drawRect(b.right + u, cy - 2 * u, b.right + 2.6f * u, cy + 2 * u, fill)
        fill.color = if (level <= 15 && !charging) Ui.SPARK else -1
        c.drawRect(b.left + 2 * u, b.top + 2 * u, b.left + 2 * u + (b.width() - 4 * u) * level / 100f, b.bottom - 2 * u, fill); fill.color = -1
        var x = b.right + 8 * u
        if (charging) {
            c.drawPath(Path().apply { moveTo(x + 5 * u, cy - 6 * u); lineTo(x, cy + u); lineTo(x + 3.4f * u, cy + u); lineTo(x + 2 * u, cy + 6 * u); lineTo(x + 7 * u, cy - u); lineTo(x + 3.6f * u, cy - u); close() }, fill); x += 12 * u
        }
        if (context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock != null) { icon(c, R.drawable.i_alarm, x, cy, s); x += s + 5 * u }
        when (context.getSystemService(AudioManager::class.java).ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> { icon(c, R.drawable.i_vibrate, x, cy, s); x += s + 5 * u }
            AudioManager.RINGER_MODE_SILENT -> { icon(c, R.drawable.i_mute, x, cy, s); x += s + 5 * u }
        }
        if (NotifStore.spark()) { Ui.spark(c, x + 7 * u, cy, 7 * u); x += 18 * u }
        // signal
        var r = width - pad
        if (Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1) { icon(c, R.drawable.i_airplane, r - s, cy, s); r -= s + 6 * u }
        else {
            val lv = signal()
            for (i in 0 until 4) { val bx = r - (4 - i) * 4.4f * u; fill.alpha = if (i < lv) 255 else 80; c.drawRect(bx, cy + 5 * u - (3 + i * 2.4f) * u, bx + 3 * u, cy + 5 * u, fill) }
            fill.alpha = 255; r -= 24 * u
        }
        if (onWifi()) icon(c, R.drawable.i_wifi, r - s, cy, s)
        if (!clock) return
        // clock
        text.textSize = 15f * resources.displayMetrics.scaledDensity
        val t = DateFormat.getTimeFormat(context).format(System.currentTimeMillis()); val w = text.measureText(t)
        val cut = cutout; var tx = width / 2f
        if (cut != null && cut.left < tx + w / 2 + 6 * u && cut.right > tx - w / 2 - 6 * u) tx = cut.left - w / 2 - 10 * u
        c.drawText(t, tx, cy - (text.ascent() + text.descent()) / 2, text)
    }
}
