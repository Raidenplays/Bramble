package ca.itsraiden.bramble

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper

/** Whether the battery says how full it is in numbers, and where. It's LineageOS's own setting, so Android's status bar goes by it too. */
class BatteryMark(private val c: Context, private val changed: () -> Unit) {
    var mode = OFF; private set
    private val o = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(self: Boolean) { read(); changed() } }
    fun start() { read(); runCatching { c.contentResolver.registerContentObserver(AT, false, o) } }
    fun stop() { runCatching { c.contentResolver.unregisterContentObserver(o) } }
    private fun read() { mode = runCatching { c.contentResolver.query(AT, arrayOf("value"), null, null, null)?.use { if (it.moveToFirst()) it.getString(0)?.toIntOrNull() else null } }.getOrNull()?.takeIf { it in OFF..OUTSIDE } ?: OFF }
    companion object {
        const val OFF = 0; const val INSIDE = 1; const val OUTSIDE = 2
        val AT: Uri = Uri.parse("content://lineagesettings/system/status_bar_show_battery_percent")
    }
}
