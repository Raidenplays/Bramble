package ca.itsraiden.bramble

import ca.itsraiden.bramble.system.R
import android.app.KeyguardManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.Settings
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.view.*
import android.widget.*

/**
 * One quick setting: a square icon with its name beside it, underlined in blue while it's on.
 * When [open] is set, the icon is the switch and the name opens the details. Otherwise the whole tile does [tap].
 */
class Tile(val icon: () -> Int, val name: String, val on: () -> Boolean, val state: () -> String, val open: (() -> Unit)? = null, val tap: () -> Unit)

/** The pull-down panel. No notifications in here on purpose: those live in the Hub. */
class QuickPanel(ctx: Context, ownBar: Boolean = false) : FrameLayout(ctx) {
    /** Over other apps it brings its own status bar, since it covers Android's. */
    private val bar = if (ownBar) StatusStrip(ctx).apply { setBackgroundColor(0xFF000000.toInt()) } else null
    /** How far down it is, from 0 to 1. */
    var onMove: (Float) -> Unit = {}
    private fun shade(f: Float) { scrim.alpha = f; bar?.alpha = (f * 3).coerceAtMost(1f); onMove(f) }
    private val scrim = View(ctx).apply { setBackgroundColor(0xA6000000.toInt()); setOnClickListener { close() } }
    private val sq = ctx.square
    private val date = ctx.label("", if (sq) 13f else 14f, lines = 1).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(if (sq) 4 else 12), 0, dp(12), 0) }
    /** Two pages of tiles on a Classic's screen. A tall one has room for all of them at once. */
    private val pages = Pager(ctx).apply { onScroll = { spots.invalidate() } }
    private val spots: View = object : View(ctx) {
        private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: android.graphics.Canvas) { val n = pages.childCount; if (n > 1) for (k in 0 until n) { p.color = if (k == Math.round(pages.position)) -1 else 0xFF6E6E6E.toInt(); c.drawCircle(width / 2f + (k - (n - 1) / 2f) * dp(9), height / 2f, dp(1.5f).toFloat(), p) } }
    }
    private val sheet = col(ctx).apply {
        setBackgroundColor(0xFF000000.toInt()); isClickable = true
        addView(date, lp(MATCH, dp(if (sq) 20 else 30))); addView(line(ctx, 0xFF5A5A5A.toInt()), lp(MATCH, 1)); addView(spots, lp(MATCH, dp(10))); addView(pages, lp(MATCH, dp(100)))
        addView(line(ctx, 0xFF1A1A1A.toInt()), lp(MATCH, 1)); addView(Grip(ctx).apply { contentDescription = "Close"; setOnClickListener { close() } }, lp(MATCH, dp(22)))
    }
    private val slider = SeekBar(ctx).apply { max = 100; contentDescription = "Brightness" }
    private var dimming = false; private var sliding = false
    private val cam = ctx.getSystemService(CameraManager::class.java)
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val keys = ctx.getSystemService(KeyguardManager::class.java)
    private val wm = ctx.applicationContext?.getSystemService(WifiManager::class.java) ?: ctx.getSystemService(WifiManager::class.java)
    private val flashId = runCatching { cam.cameraIdList.firstOrNull { cam.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true } }.getOrNull()
    private var torch = false
    /** roge-rm's Titan port runs its light from a system setting, not the camera. */
    private val pocketLight get() = Settings.Global.getInt(context.contentResolver, "pocket_torch_available", 0) == 1
    private fun light() = if (pocketLight) global("pocket_torch") else torch
    private fun flipLight() {
        if (pocketLight) { runCatching { Settings.Global.putInt(context.contentResolver, "pocket_torch", if (light()) 0 else 1) }; soon() }
        else flashId?.let { runCatching { cam.setTorchMode(it, !torch) } } ?: say("No flash on this phone")
    }
    private val torchCb = object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, on: Boolean) { if (id == flashId && torch != on) { torch = on; refresh() } } }
    val isOpen get() = visibility == VISIBLE
    var onClosed: () -> Unit = {}
    private val h: Float get() {
        // Opened by a drag, it's needed before the first layout.
        if (sheet.height == 0) { val w = resources.displayMetrics.widthPixels; sheet.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED); return sheet.measuredHeight.toFloat().coerceAtLeast(1f) }
        return sheet.height.toFloat()
    }

    private fun say(s: String) = Toast.makeText(context, s, Toast.LENGTH_SHORT).show()
    private fun global(k: String) = Settings.Global.getInt(context.contentResolver, k, 0) == 1
    private fun system(k: String, v: Int) = Settings.System.getInt(context.contentResolver, k, v)
    private fun put(k: String, v: Int) { Settings.System.putInt(context.contentResolver, k, v) }
    private fun start(i: Intent) {
        close(); Unlock.run(context) { runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { say("Couldn't open that") } }
    }
    private fun page(action: String): () -> Unit = { start(Intent(action)) }
    private fun onOff(b: Boolean) = if (b) "On" else "Off"
    private fun canWrite(): Boolean {
        if (Settings.System.canWrite(context)) return true
        say("Allow Bramble to change system settings first")
        start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName))); return false
    }
    /** Connections and location stay out of reach while the phone is locked. They ask for an unlock first. Where [flip] isn't allowed, as in a normal app, [page] opens instead. */
    private fun guarded(page: String, flip: () -> Boolean) = guarded(Intent(page), flip)
    private val tether = Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.TetherSettings"))
    private fun guarded(page: Intent, flip: () -> Boolean): () -> Unit = {
        if (keys.isDeviceLocked) { close(); Unlock.run(context) { if (!(Powers.builtIn(context) && runCatching(flip).getOrDefault(false))) start(page) } }
        else if (Powers.builtIn(context) && runCatching(flip).getOrDefault(false)) soon() else start(page)
    }
    private fun soon() { refresh(); for (t in longArrayOf(400, 1200, 2500)) postDelayed({ if (isOpen) refresh() }, t) }

    private fun wifi() = runCatching { wm.isWifiEnabled }.getOrDefault(false)
    @Suppress("DEPRECATION")
    private fun wifiName(): String {
        if (!wifi()) return "Off"
        val i = runCatching { wm.connectionInfo }.getOrNull(); if (i == null || i.networkId == -1 && i.ipAddress == 0) return "Not connected"
        return i.ssid?.trim('"')?.takeIf { it.isNotEmpty() && it != WifiManager.UNKNOWN_SSID } ?: "Connected"
    }
    private fun bt() = global(Settings.Global.BLUETOOTH_ON)
    @Suppress("DEPRECATION", "MissingPermission")
    private fun flipBt() = context.getSystemService(BluetoothManager::class.java).adapter.run { if (bt()) disable() else enable() }
    private val tel = ctx.getSystemService(TelephonyManager::class.java)
    private fun data() = runCatching { tel.isDataEnabled }.getOrDefault(false)
    private fun carrier() = when { global(Settings.Global.AIRPLANE_MODE_ON) -> "Airplane mode"; tel.simState == TelephonyManager.SIM_STATE_ABSENT -> "No SIM"; !data() -> "Off"; else -> tel.networkOperatorName?.takeIf { it.isNotBlank() } ?: "On" }
    private val loc = ctx.getSystemService(LocationManager::class.java)
    private val power = ctx.getSystemService(PowerManager::class.java)
    private fun locked() = system(Settings.System.ACCELEROMETER_ROTATION, 0) == 0
    private fun auto() = system(Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1
    private fun level() = Math.sqrt(system(Settings.System.SCREEN_BRIGHTNESS, 100) / 255.0).times(100).toInt()
    private fun next() = context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock?.let { DateFormat.getTimeFormat(context).format(it.triggerTime) }
    private fun battery() = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).let { if (it in 0..100) "Battery $it%" else "" }
    /** Normal, then vibrate, then silent. */
    private fun cycleSound() {
        val to = when (audio.ringerMode) { AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE; AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT; else -> AudioManager.RINGER_MODE_NORMAL }
        // Silent needs Do Not Disturb access. Without it, go back round to normal.
        runCatching { audio.ringerMode = to }.onFailure { runCatching { audio.ringerMode = AudioManager.RINGER_MODE_NORMAL } }; refresh()
    }

    private val tiles = listOf(
        Tile({ R.drawable.i_settings }, "Settings", { false }, { "" }, tap = page(Settings.ACTION_SETTINGS)),
        Tile({ R.drawable.i_antenna }, "Mobile network", { data() && !global(Settings.Global.AIRPLANE_MODE_ON) }, ::carrier, page(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), guarded(Settings.ACTION_WIRELESS_SETTINGS) { Powers.mobileData(tel, !data()) }),
        Tile({ R.drawable.i_wifi }, "Wi-Fi", ::wifi, ::wifiName, page(Settings.ACTION_WIFI_SETTINGS), @Suppress("DEPRECATION") guarded(Settings.Panel.ACTION_WIFI) { wm.setWifiEnabled(!wifi()) }),
        Tile({ R.drawable.i_bulb }, "Flashlight", ::light, { "" }) { flipLight() },
        Tile({ R.drawable.i_alarm }, "Alarm", { next() != null }, { next().orEmpty() }, tap = page(AlarmClock.ACTION_SHOW_ALARMS)),
        Tile({ when (audio.ringerMode) { AudioManager.RINGER_MODE_NORMAL -> R.drawable.i_bell; AudioManager.RINGER_MODE_VIBRATE -> R.drawable.i_vibrate; else -> R.drawable.i_mute } }, "Notifications", { audio.ringerMode != AudioManager.RINGER_MODE_NORMAL },
            { when (audio.ringerMode) { AudioManager.RINGER_MODE_NORMAL -> "Normal"; AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"; else -> "Silent" } }, page(Settings.ACTION_SOUND_SETTINGS), ::cycleSound),
        Tile({ R.drawable.i_bluetooth }, "Bluetooth", ::bt, { onOff(bt()) }, page(Settings.ACTION_BLUETOOTH_SETTINGS), guarded(Settings.ACTION_BLUETOOTH_SETTINGS, ::flipBt)),
        Tile({ R.drawable.i_lock }, "Rotation Lock", ::locked, { "" }) { if (canWrite()) { put(Settings.System.ACCELEROMETER_ROTATION, if (locked()) 1 else 0); refresh() } },
        Tile({ R.drawable.i_leaf }, "Battery saving", { power.isPowerSaveMode }, { onOff(power.isPowerSaveMode) }, page(Settings.ACTION_BATTERY_SAVER_SETTINGS)) { if (Powers.builtIn(context) && Powers.saver(power, !power.isPowerSaveMode)) soon() else start(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) },
        Tile({ R.drawable.i_chart }, "Device monitor", { false }, ::battery, tap = page(Intent.ACTION_POWER_USAGE_SUMMARY)),
        Tile({ R.drawable.i_bright }, "Brightness", ::auto, { if (auto()) "Auto" else "${level()}%" }, { dimming = !dimming; refresh() }) { if (canWrite()) { put(Settings.System.SCREEN_BRIGHTNESS_MODE, if (auto()) 0 else 1); refresh() } },
        Tile({ R.drawable.i_airplane }, "Airplane mode", { global(Settings.Global.AIRPLANE_MODE_ON) }, { onOff(global(Settings.Global.AIRPLANE_MODE_ON)) }, page(Settings.ACTION_AIRPLANE_MODE_SETTINGS), guarded(Settings.ACTION_AIRPLANE_MODE_SETTINGS) { Powers.airplane(context, !global(Settings.Global.AIRPLANE_MODE_ON)) }),
        Tile({ R.drawable.i_pin }, "Location", { loc.isLocationEnabled }, { onOff(loc.isLocationEnabled) }, page(Settings.ACTION_LOCATION_SOURCE_SETTINGS), guarded(Settings.ACTION_LOCATION_SOURCE_SETTINGS) { Powers.location(loc, !loc.isLocationEnabled) }),
        Tile({ R.drawable.i_hotspot }, "Mobile hotspot", { Powers.hotspot(wm) }, { onOff(Powers.hotspot(wm)) }, { start(tether) }, guarded(tether) { Powers.flipHotspot(context, !Powers.hotspot(wm)) }),
        // It opens over the lock screen too, so it needs no unlock.
        Tile({ R.drawable.i_snooze }, "Bedside clock", { false }, { "" }) { close(); LockView.showing?.takeIf { it.isShown }?.bedtime() ?: runCatching { context.startActivity(Intent("ca.itsraiden.bramble.BEDSIDE").setPackage(Powers.ME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
    )

    init {
        visibility = INVISIBLE
        addView(scrim, fl(MATCH, MATCH)); addView(sheet, fl(MATCH, WRAP, Gravity.TOP)); refresh()
        bar?.let { clipToPadding = false; addView(it, fl(MATCH, 0, Gravity.TOP)) }
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { if (user && Settings.System.canWrite(context)) bright(p) }
            override fun onStartTrackingTouch(s: SeekBar) { sliding = canWrite() }
            override fun onStopTrackingTouch(s: SeekBar) { sliding = false; refresh() }
        })
    }
    /** Perceived brightness isn't linear, so square it. */
    private fun bright(p: Int) { put(Settings.System.SCREEN_BRIGHTNESS_MODE, 0); put(Settings.System.SCREEN_BRIGHTNESS, (p * p / 10000f * 254).toInt() + 1) }

    fun refresh() {
        // Rebuilding would pull the slider out from under a finger.
        if (sliding) return
        date.text = DateFormat.format(DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEEMMMMd"), System.currentTimeMillis())
        (slider.parent as? ViewGroup)?.removeView(slider); pages.removeAllViews()
        val high = dp(if (sq) 45 else 52); val gap = dp(10); var most = 0
        tiles.chunked(if (sq) 8 else tiles.size).forEach { some ->
            val g = col(context).apply { setPadding(dp(13), 0, dp(14.5f), 0) }; var n = 0
            some.chunked(2).forEach { two ->
                g.addView(row(context).apply { two.forEachIndexed { k, t -> addView(tile(t, high), lp(0, MATCH, 1f).apply { if (k > 0) marginStart = dp(14.5f) }) }; if (two.size == 1) addView(View(context), lp(0, MATCH, 1f).apply { marginStart = dp(14.5f) }) }, lp(MATCH, high).apply { bottomMargin = gap }); n++
                if (dimming && two.any { it.name == "Brightness" }) { slider.progress = level(); g.addView(slider, lp(MATCH, high).apply { bottomMargin = gap }); n++ }
            }
            pages.addView(g); most = maxOf(most, n)
        }
        pages.layoutParams.let { it.height = most * (high + gap); pages.layoutParams = it }; spots.invalidate()
    }
    /** An icon that switches, and a name that opens the details. Where there's only one thing to do, they're joined. */
    private fun tile(t: Tile, high: Int): View {
        val on = t.on(); val sub = t.state(); val split = t.open != null
        val words = "${t.name}${if (sub.isEmpty()) "" else ", $sub"}${if (on) ", on" else ""}"
        val box = FrameLayout(context).apply {
            setBackgroundColor(if (on) LIT else FACE)
            addView(context.icon(t.icon(), "", if (on) Ui.ACCENT else -1, 0), fl(high * 66 / 100, high * 66 / 100, Gravity.CENTER))
            if (on) addView(line(context, Ui.ACCENT), fl(MATCH, dp(2), Gravity.BOTTOM))
            if (split) { foreground = Ui.pressable(); contentDescription = "$words, switch"; setOnClickListener { t.tap() } }
        }
        val text = col(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(FACE); setPadding(dp(if (split) 7 else 12), 0, dp(2), 0)
            addView(context.label(t.name, if (sq) 13f else 14.5f, -1, Ui.medium, 1))
            if (sub.isNotEmpty()) addView(context.label(sub, if (sq) 12f else 13f, 0xFF8C8C8C.toInt(), lines = 1).apply { setPadding(0, dp(2), 0, 0) })
            if (split) { foreground = Ui.pressable(); contentDescription = words; setOnClickListener { t.open!!() } }
        }
        val whole = row(context).apply { addView(box, lp(high, MATCH)); addView(text, lp(0, MATCH, 1f).apply { marginStart = if (split) dp(4.5f) else 0 }) }
        if (split) return whole
        return FrameLayout(context).apply { addView(whole, fl(MATCH, MATCH)); foreground = Ui.pressable(); contentDescription = words; setOnClickListener { t.tap() } }
    }

    fun inset(top: Int) { setPadding(0, top, 0, 0); bar?.let { it.layoutParams = fl(MATCH, top, Gravity.TOP).apply { topMargin = -top } } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); runCatching { cam.registerTorchCallback(torchCb, handler) } }
    override fun onDetachedFromWindow() { runCatching { cam.unregisterTorchCallback(torchCb) }; super.onDetachedFromWindow() }

    private fun show() { dimming = false; refresh(); pages.go(0, false); visibility = VISIBLE }
    /** Follows the finger: [dy] is how far it has been pulled. */
    fun drag(dy: Float) {
        if (!isOpen) show()
        sheet.animate().cancel(); sheet.translationY = (dy - h).coerceAtMost(0f); shade((1 + sheet.translationY / h).coerceIn(0f, 1f))
    }
    fun release(velocity: Float) { if (velocity > dp(300) || velocity > -dp(300) && sheet.translationY > -h * .6f) open() else close() }
    fun open() {
        if (!isOpen) { show(); sheet.translationY = -h; shade(0f) }
        sheet.animate().translationY(0f).setDuration(170).withEndAction(null).start(); scrim.animate().alpha(1f).setDuration(170).setUpdateListener { shade(scrim.alpha) }.start()
    }
    fun close() {
        if (!isOpen) return
        scrim.animate().alpha(0f).setDuration(150).setUpdateListener { shade(scrim.alpha) }.start(); sheet.animate().translationY(-h).setDuration(150).withEndAction { visibility = INVISIBLE; onClosed() }.start()
    }

    private var sy = 0f; private var sx = 0f; private var pulling = false; private var vt: VelocityTracker? = null
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            sy = e.y; sx = e.x; pulling = false; vt?.recycle(); vt = VelocityTracker.obtain()
        }
        vt?.addMovement(e)
        // Up puts it away. Across is the other page of tiles.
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
    private companion object { const val FACE = 0xFF1C1C1C.toInt(); const val LIT = 0xFF303030.toInt() }
}

/** The three short lines under the tiles. */
private class Grip(ctx: Context) : View(ctx) {
    private val p = android.graphics.Paint().apply { color = 0xFF4A4A4A.toInt() }
    override fun onDraw(c: android.graphics.Canvas) { for (i in -1..1) { val y = height / 2f + i * dp(4); c.drawRect(width / 2f - dp(13), y, width / 2f + dp(13), y + dp(1), p) } }
}
