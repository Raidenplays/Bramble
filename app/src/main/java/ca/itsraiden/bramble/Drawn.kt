package ca.itsraiden.bramble

import android.content.Context
import android.graphics.drawable.AdaptiveIconDrawable

/** Icons drawn by hand for popular downloaded apps, from what each one does. None of them copy the app's own logo. Drawings are in art/icons/apps. */
object Drawn {
    val packages get() = DRAWN.keys
    fun has(pkg: String) = pkg in DRAWN
    fun icon(c: Context, pkg: String) = DRAWN[pkg]?.let { paint(c, it) }
    /** BrambleOS's own apps wear theirs already, all but these two, which don't reliably take one from outside. */
    fun own(c: Context, pkg: String) = OWN[pkg]?.let { paint(c, it) }
    private val OWN = mapOf("com.android.documentsui" to (R.drawable.own_files_back to R.drawable.own_files_front), "com.google.android.gms" to (R.drawable.own_microg_back to R.drawable.own_microg_front))
    private fun paint(c: Context, art: Pair<Int, Int>) = AdaptiveIconDrawable(c.getDrawable(art.first), c.getDrawable(art.second))
}
