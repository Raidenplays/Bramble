package ca.itsraiden.bramble

import android.content.Context
import android.graphics.drawable.AdaptiveIconDrawable

/** Icons drawn by hand for popular downloaded apps, from what each one does. None of them copy the app's own logo. Drawings are in art/icons/apps. */
object Drawn {
    val packages get() = DRAWN.keys
    fun has(pkg: String) = pkg in DRAWN
    fun icon(c: Context, pkg: String) = DRAWN[pkg]?.let { (back, front) -> AdaptiveIconDrawable(c.getDrawable(back), c.getDrawable(front)) }
}
