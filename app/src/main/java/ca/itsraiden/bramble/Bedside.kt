package ca.itsraiden.bramble

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.*

/** The same clock from quick settings. On the lock screen it's the lock screen's own that opens. */
class BedsideActivity : Activity() {
    private var clock: Bedside? = null
    override fun attachBaseContext(c: Context) { super.attachBaseContext(c); c.roomier()?.let(::applyOverrideConfiguration) }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Ui.init(this); LockView.showing?.takeIf { it.isShown }?.let { it.bedtime(); finish(); return }
        window.setDecorFitsSystemWindows(false); window.attributes = window.attributes.apply { screenBrightness = .01f }
        clock = Bedside(this) { finish() }.also { setContentView(it); it.open() }
    }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) window.insetsController?.run { systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsets.Type.systemBars()) } }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) clock?.shut(true) }
}
