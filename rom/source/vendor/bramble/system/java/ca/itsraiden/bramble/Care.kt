package ca.itsraiden.bramble

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Without SystemUI there's no lock screen to get past and no way into the phone. So if it keeps stopping soon after it starts, what
 * BrambleOS adds to it is left out the next time, and Android's own lock screen and PIN box are there instead. After a minute
 * without trouble it counts from nothing again, so a restart tries everything once more.
 */
object Care {
    private const val TRIES = 3; private const val CALM = 60_000L
    private var answer: Boolean? = null
    /** Whether BrambleOS's parts should be started. The same for all of them, for as long as SystemUI runs. Main thread. */
    @JvmStatic fun safe(c: Context): Boolean = answer ?: check(c).also { answer = it; if (!it) Log.e("Care", "Stopped $TRIES times in a row. Android's own parts this time.") }
    private fun check(c: Context): Boolean = runCatching {
        val p = c.getSharedPreferences("bramble_care", Context.MODE_PRIVATE); val n = p.getInt("starts", 0)
        // Written before anything is tried, or a crash would be forgotten.
        p.edit().putInt("starts", n + 1).commit()
        Handler(Looper.getMainLooper()).postDelayed({ p.edit().putInt("starts", 0).apply() }, CALM)
        n < TRIES
    }.getOrDefault(true)
    fun forget() { answer = null }
}
