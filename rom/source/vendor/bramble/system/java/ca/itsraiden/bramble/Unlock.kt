package ca.itsraiden.bramble

import android.app.KeyguardManager
import android.content.Context

/** Asks Android to unlock the phone, then carries on. Bramble never sees the PIN: Android's own screen takes it. */
object Unlock {
    private var next: (() -> Unit)? = null
    /** Tells the lock screen that an unlock is on its way. */
    var asked: () -> Unit = {}
    /** The direct way. False if Android won't take it from Bramble, as when it's a normal app. */
    var direct: (Context, (Boolean) -> Unit) -> Boolean = Powers::dismissKeyguard
    /** Another way to ask, from whoever has one. */
    var other: (Context) -> Boolean = { false }
    fun run(c: Context, then: () -> Unit = {}) {
        if (!c.getSystemService(KeyguardManager::class.java).isKeyguardLocked) { then(); return }
        next = then; asked()
        if (direct(c, ::done)) return
        if (!other(c)) next = null
    }
    fun done(ok: Boolean) { val n = next; next = null; if (ok) n?.invoke() }
}
