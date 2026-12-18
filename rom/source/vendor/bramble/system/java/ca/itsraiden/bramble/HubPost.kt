package ca.itsraiden.bramble

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/**
 * Email and Bluesky in the Hub. On BlackBerry 10 neither had an app to open: every message was here, read or not, until it was
 * deleted. The Email app fetches it all and keeps it. This asks what there is, and passes on what's done with it.
 */
object HubPost {
    const val PKG = "ca.itsraiden.bramble.mail"
    val AT: Uri = Uri.parse("content://$PKG.hub")
    class Whose(val id: Long, val name: String, val unread: Int, val trouble: Boolean) { val sky get() = id < 0 }
    /** Mail has numbers above zero, Bluesky below. */
    class Kept(val id: Long, val account: Long, val read: Boolean, val star: Boolean, val talk: Boolean) { val sky get() = id < 0 }
    var accounts: List<Whose> = emptyList(); private set
    private val line = Executors.newSingleThreadExecutor(); private val ui = Handler(Looper.getMainLooper()); private var app: Context? = null
    /** Stands in for the Email app in tests. */
    var ask: (Context, String, Bundle?) -> Bundle? = { c, what, with -> HubLink.ask(c, AT, what, with = with) }

    fun start(c: Context) {
        if (app != null) return; app = c.applicationContext
        runCatching { c.contentResolver.registerContentObserver(AT, false, object : ContentObserver(ui) { override fun onChange(self: Boolean) = fetch() }) }; fetch(); tell("check")
    }
    private val again = Runnable { line.execute { val c = app ?: return@execute; val b = ask(c, "list", null) ?: return@execute; b.classLoader = javaClass.classLoader; ui.post { take(b) } } }
    fun fetch() { ui.removeCallbacks(again); ui.postDelayed(again, 80) }
    @Suppress("DEPRECATION") fun take(b: Bundle) {
        accounts = b.getParcelableArrayList<Bundle>("accounts").orEmpty().map { Whose(it.getLong("id"), it.getString("name").orEmpty(), it.getInt("unread"), it.getBoolean("trouble")) }
        NotifStore.file(b.getParcelableArrayList<Bundle>("items").orEmpty().map { item(it) })
    }
    private fun item(b: Bundle): HubItem { val k = Kept(b.getLong("id"), b.getLong("account"), b.getBoolean("read"), b.getBoolean("star"), b.getBoolean("talk")); val text = b.getString("text").orEmpty()
        return HubItem("kept:${k.id}", PKG, b.getString("from").orEmpty(), text, b.getLong("time"), listOf(Msg("", text, b.getLong("time"))), false, false, false, null, emptyList(), null, "kept:${k.id}", false, null, null, null, 0, 0, false, null, false, kept = k) }
    fun tell(what: String, ids: List<Long> = emptyList()) { val c = app ?: return; line.execute { ask(c, what, Bundle().apply { putLongArray("ids", ids.toLongArray()) }) } }
    fun open(id: Long, then: String? = null): Intent = Intent("$PKG.OPEN").setPackage(PKG).putExtra("id", id).putExtra("then", then).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun page(what: String, account: Long = 0): Intent = Intent("$PKG.$what").setPackage(PKG).putExtra("account", account).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun here(c: Context) = app != null && runCatching { c.packageManager.getPackageInfo(PKG, 0) }.isSuccess
}
