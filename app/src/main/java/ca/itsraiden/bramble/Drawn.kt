package ca.itsraiden.bramble

import android.content.Context
import android.graphics.drawable.AdaptiveIconDrawable

/** Icons drawn by hand for popular downloaded apps, from what each one does. None of them copy the app's own logo. Drawings are in art/icons/x_*.svg. */
object Drawn {
    private val ALL = mapOf(
        "com.discord" to (R.drawable.x_discord_back to R.drawable.x_discord_front),
        "com.instagram.android" to (R.drawable.x_instagram_back to R.drawable.x_instagram_front),
        "org.fdroid.fdroid" to (R.drawable.x_fdroid_back to R.drawable.x_fdroid_front),
        "de.danoeh.antennapod" to (R.drawable.x_antennapod_back to R.drawable.x_antennapod_front))
    val packages get() = ALL.keys
    fun has(pkg: String) = pkg in ALL
    fun icon(c: Context, pkg: String) = ALL[pkg]?.let { (back, front) -> AdaptiveIconDrawable(c.getDrawable(back), c.getDrawable(front)) }
}
