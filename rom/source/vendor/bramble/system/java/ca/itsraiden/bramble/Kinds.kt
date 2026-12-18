package ca.itsraiden.bramble

import ca.itsraiden.bramble.system.R
import android.app.Notification
import android.content.Context
import android.provider.Telephony
import android.telecom.TelecomManager
import android.widget.ImageView

/**
 * What sort of thing a notification is, and the plain picture the Hub gives it. The same as BlackBerry's: a yellow bubble
 * or envelope, a green phone, a chat app's own mark, and one yellow bell for everything else. Grey once it's read.
 */
enum class Kind { CALL, TEXT, MAIL, CHAT, BELL }

object Kinds {
    const val BELLS = "*bell"; const val PRIORITY = "*priority"; const val SKY = "*sky"
    private const val YELLOW = 0xFFF5B800.toInt(); private const val GREEN = 0xFF779933.toInt(); private const val READ = 0xFF929292.toInt()

    fun of(c: Context, i: HubItem): Kind = when {
        i.kept != null -> if (i.kept.sky) Kind.CHAT else Kind.MAIL
        i.category == Notification.CATEGORY_MISSED_CALL || i.category == Notification.CATEGORY_VOICEMAIL -> Kind.CALL
        runCatching { c.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull() == i.pkg -> Kind.CALL
        runCatching { Telephony.Sms.getDefaultSmsPackage(c) }.getOrNull() == i.pkg -> Kind.TEXT
        i.category == Notification.CATEGORY_EMAIL -> Kind.MAIL
        i.category == Notification.CATEGORY_MESSAGE || i.category == Notification.CATEGORY_SOCIAL || i.reply != null || i.messages.any { !it.sender.isNullOrEmpty() } -> Kind.CHAT
        else -> Kind.BELL
    }
    /** Where it's counted: all the bells together, everything else by app. */
    fun home(c: Context, i: HubItem) = if (i.kept?.sky == true) SKY else if (of(c, i) == Kind.BELL) BELLS else i.pkg

    class Group(val key: String, val kind: Kind, val items: List<HubItem>)
    /** Newest first. */
    fun groups(c: Context, all: List<HubItem>) = all.groupBy { home(c, it) }.map { (k, l) -> Group(k, of(c, l.first()), l) }
    fun name(g: Group, app: (String) -> String) = if (g.kind == Kind.BELL) "Notifications" else if (g.key == SKY) "Bluesky" else app(g.key)

    /** Draws the picture: in its own colour, grey once read, or all one colour when [flat] is set. */
    fun draw(v: ImageView, i: HubItem, read: Boolean = false, flat: Int? = null) {
        val c = v.context
        fun plain(res: Int, color: Int) { v.setImageResource(res); v.setColorFilter(flat ?: if (read) READ else color) }
        when (of(c, i)) {
            Kind.CALL -> plain(R.drawable.i_phone, GREEN); Kind.TEXT -> plain(R.drawable.i_text, YELLOW); Kind.MAIL -> plain(if (read && i.kept != null) R.drawable.i_mailopen else R.drawable.i_mail, YELLOW); Kind.BELL -> plain(R.drawable.i_bell, YELLOW)
            Kind.CHAT -> {
                if (i.kept != null) { plain(R.drawable.i_sky, Ui.BLUE); return }
                val m = i.mark?.let { runCatching { it.loadDrawable(c) }.getOrNull() }
                if (m == null) { plain(R.drawable.i_text, Ui.BLUE); return }
                // The app picks its own colour. One that would be lost on the page becomes our blue.
                val own = i.color or 0xFF000000.toInt(); val use = if (i.color and 0xFFFFFF == 0 || android.graphics.Color.luminance(own).let { if (Ui.dark) it < .06f else it > .6f }) Ui.BLUE else own
                v.setImageDrawable(m); v.setColorFilter(flat ?: if (read) READ else use)
            }
        }
    }
}
