package ca.itsraiden.bramble

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.AlarmClock
import android.provider.Settings
import android.view.*
import android.widget.*

/** One quick setting. In the ROM the same tiles get direct switches in place of the settings screens. */
class Tile(val icon: () -> Int, val name: String, val on: () -> Boolean, val state: () -> String, val hold: Intent?, val tap: () -> Unit)

/** The pull-down panel. No notifications in here on purpose: those live in the Hub. */
class QuickPanel(ctx: Context) : FrameLayout(ctx) {
    private val scrim = View(ctx).apply { setBackgroundColor(0xA6000000.toInt()); setOnClickListener { close() } }
    private val sheet = col(ctx).apply { setBackgroundColor(Ui.SURFACE); isClickable = true }
    private val grid = col(ctx)
    private val slider = SeekBar(ctx).apply { max = 100; contentDescription = "Brightness" }
    private val cam = ctx.getSystemService(CameraManager::class.java)
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val flashId = runCatching { cam.cameraIdList.firstOrNull { cam.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true } }.getOrNull()
    private var torch = false
    private val torchCb = object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, on: Boolean) { if (id == flashId && torch != on) { torch = on; refresh() } } }
    val isOpen get() = visibility == VISIBLE
    private val h get() = sheet.height.toFloat().coerceAtLeast(1f)

    private fun global(k: String) = Settings.Global.getInt(context.contentResolver, k, 0) == 1
    private fun start(i: Intent) { close(); runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    private fun onOff(b: Boolean) = if (b) "On" else "Off"
    private fun canWrite(): Boolean {
        if (Settings.System.canWrite(context)) return true
        Toast.makeText(context, "Allow Bramble to change system settings first", Toast.LENGTH_LONG).show()
        start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName))); return false
    }
    private fun wifi() = runCatching { context.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrDefault(false)
    private fun rotate() = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

    private val tiles = listOf(
        Tile({ R.drawable.i_wifi }, "Wi-Fi", ::wifi, { onOff(wifi()) }, Intent(Settings.ACTION_WIFI_SETTINGS)) { start(Intent(Settings.Panel.ACTION_WIFI)) },
        Tile({ R.drawable.i_bluetooth }, "Bluetooth", { global(Settings.Global.BLUETOOTH_ON) }, { onOff(global(Settings.Global.BLUETOOTH_ON)) }, null) { start(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        Tile({ R.drawable.i_airplane }, "Airplane", { global(Settings.Global.AIRPLANE_MODE_ON) }, { onOff(global(Settings.Global.AIRPLANE_MODE_ON)) }, null) { start(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) },
        Tile({ R.drawable.i_flash }, "Flashlight", { torch }, { onOff(torch) }, null) { flashId?.let { runCatching { cam.setTorchMode(it, !torch) } } ?: Toast.makeText(context, "No flash on this phone", Toast.LENGTH_SHORT).show() },
        Tile({ R.drawable.i_rotate }, "Rotation", ::rotate, { if (rotate()) "Auto" else "Locked" }, Intent(Settings.ACTION_DISPLAY_SETTINGS)) { if (canWrite()) { Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (rotate()) 0 else 1); refresh() } },
        Tile({ if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) R.drawable.i_sound else R.drawable.i_vibrate }, "Sound", { audio.ringerMode == AudioManager.RINGER_MODE_NORMAL }, { when (audio.ringerMode) { AudioManager.RINGER_MODE_NORMAL -> "Ring"; AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"; else -> "Silent" } }, Intent(Settings.ACTION_SOUND_SETTINGS)) {
            runCatching { audio.ringerMode = if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL }; refresh() },
        Tile({ R.drawable.i_alarm }, "Alarms", { next() != null }, { next() ?: "None" }, null) { start(Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
        Tile({ R.drawable.i_settings }, "Settings", { false }, { "Open" }, null) { start(Intent(Settings.ACTION_SETTINGS)) },
    )
    private fun next() = context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock?.let { android.text.format.DateFormat.getTimeFormat(context).format(it.triggerTime) }

    init {
        visibility = INVISIBLE
        addView(scrim, fl(MATCH, MATCH))
        sheet.addView(grid.apply { setPadding(dp(6), dp(10), dp(6), dp(4)) }, lp(MATCH, WRAP))
        sheet.addView(row(ctx).apply {
            setPadding(dp(4), 0, dp(12), dp(6)); addView(ctx.icon(R.drawable.i_bright, "", Ui.DIM, 14), lp(dp(48), dp(52))); addView(slider, lp(0, dp(52), 1f))
        }, lp(MATCH, WRAP))
        sheet.addView(View(ctx).apply { setBackgroundColor(Ui.ACCENT) }, lp(MATCH, dp(2)))
        addView(sheet, fl(MATCH, WRAP, Gravity.TOP)); refresh()
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { if (user && Settings.System.canWrite(context)) bright(p) }
            override fun onStartTrackingTouch(s: SeekBar) { canWrite() }
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
    }
    /** Perceived brightness isn't linear, so square it. */
    private fun bright(p: Int) {
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (p * p / 10000f * 254).toInt() + 1)
    }

    fun refresh() {
        grid.removeAllViews()
        tiles.chunked(4).forEach { four -> grid.addView(row(context).apply { four.forEach { t ->
            val on = t.on()
            addView(col(context).apply {
                gravity = Gravity.CENTER; contentDescription = "${t.name}, ${t.state()}"
                background = Ui.pressable(if (on) 0xFF0A7FB0.toInt() else Ui.RAISED, dp(4).toFloat())
                addView(context.icon(t.icon(), "", if (on) -1 else 0xFFC5CBCF.toInt(), 0), lp(dp(28), dp(28)))
                addView(context.label(t.name, 13f, lines = 1).apply { setPadding(0, dp(8), 0, 0) }, lp(WRAP, WRAP))
                addView(context.label(t.state(), 11.5f, if (on) 0xFFD3EEFA.toInt() else Ui.DIM, lines = 1), lp(WRAP, WRAP))
                setOnClickListener { t.tap() }; if (t.hold != null) setOnLongClickListener { start(Intent(t.hold)); true }
            }, lp(0, dp(96), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        } }, lp(MATCH, WRAP)) }
        slider.progress = Math.sqrt(Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 100) / 255.0).times(100).toInt()
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); runCatching { cam.registerTorchCallback(torchCb, handler) } }
    override fun onDetachedFromWindow() { runCatching { cam.unregisterTorchCallback(torchCb) }; super.onDetachedFromWindow() }

    /** Follows the finger: [dy] is how far it has been pulled. */
    fun drag(dy: Float) {
        if (!isOpen) { refresh(); visibility = VISIBLE }
        sheet.animate().cancel(); sheet.translationY = (dy - h).coerceAtMost(0f); scrim.alpha = (1 + sheet.translationY / h).coerceIn(0f, 1f)
    }
    fun release(velocity: Float) { if (velocity > dp(300) || velocity > -dp(300) && sheet.translationY > -h * .6f) open() else close() }
    fun open() {
        if (!isOpen) { refresh(); visibility = VISIBLE; sheet.translationY = -h; scrim.alpha = 0f }
        sheet.animate().translationY(0f).setDuration(170).withEndAction(null).start(); scrim.animate().alpha(1f).setDuration(170).start()
    }
    fun close() {
        if (!isOpen) return
        scrim.animate().alpha(0f).setDuration(150).start(); sheet.animate().translationY(-h).setDuration(150).withEndAction { visibility = INVISIBLE }.start()
    }

    private var sy = 0f; private var sx = 0f; private var pulling = false; private var vt: VelocityTracker? = null
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { sy = e.y; sx = e.x; pulling = false; vt?.recycle(); vt = VelocityTracker.obtain() }
        vt?.addMovement(e)
        if (e.actionMasked == MotionEvent.ACTION_MOVE && sy - e.y > slop && sy - e.y > Math.abs(e.x - sx)) pulling = true
        return pulling
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        vt?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (pulling) drag(h + e.y - sy)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { vt?.computeCurrentVelocity(1000); release(vt?.yVelocity ?: 0f); pulling = false }
        }
        return true
    }
}
