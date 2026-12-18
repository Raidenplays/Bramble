package ca.itsraiden.bramble

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.Executors

/** Both ends need this permission, which only parts of the system can have. */
private const val ONLY = "android.permission.STATUS_BAR_SERVICE"

/** A provider that answers calls and holds no tables. */
abstract class Calls : ContentProvider() {
    override fun onCreate() = true
    abstract fun answer(what: String, arg: String?, with: Bundle?): Bundle?
    final override fun call(method: String, arg: String?, extras: Bundle?): Bundle? { context!!.enforceCallingOrSelfPermission(ONLY, "Not yours to ask"); return answer(method, arg, extras) }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(u: Uri) = null
    override fun insert(u: Uri, v: ContentValues?) = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

/**
 * The Hub is in SystemUI, and the home screen has a page of it too. Both hear every notification from Android directly, so all
 * that has to pass between them is what's been read, seen, muted or put first. SystemUI's copy is the one that counts.
 */
class HubLink : Calls() {
    /** Android makes this before anything else in SystemUI, so what was saved is back before the home screen can ask. */
    override fun onCreate(): Boolean { runCatching { NotifStore.init(context!!) }.onFailure { Log.e("HubLink", "start", it) }; return true }
    override fun answer(what: String, arg: String?, with: Bundle?): Bundle? {
        if (what == "picture" || what == "keep picture") return Picture.answer(context!!, what, with)
        if (what == "marks") return Bundle().apply { NotifStore.marks.forEach { (k, v) -> putStringArrayList(k, ArrayList(v)) } }
        val l = with?.getStringArrayList("what").orEmpty()
        Handler(Looper.getMainLooper()).post { if (what == "pull") pull() else if (what == "front") front = l.firstOrNull() == "1" else if (what == "frame") frame = l.mapNotNull(String::toFloatOrNull).takeIf { it.size == 4 }?.let { RectF(it[0], it[1], it[2], it[3]) }?.takeIf { it.width() > 1 && it.height() > 1 } else { NotifStore.hear(what, l); context?.let(::changed) } }
        return null
    }
    companion object {
        val HUB: Uri = Uri.parse("content://${Powers.ME}.hub")
        /** The home screen is showing its own page of the Hub. */
        var front = false; private set
        /** The home screen is being pulled down on, away from the top edge. */
        var pull: () -> Unit = {}
        /** Where the home screen puts the app you've just left. */
        var frame: RectF? = null; private set
        fun changed(c: Context) { runCatching { c.contentResolver.notifyChange(HUB, null) } }
        /** Unstable on purpose: with the ordinary kind, Android ends one side's app whenever the other's stops. */
        fun ask(c: Context, to: Uri, what: String, arg: String? = null, with: Bundle? = null): Bundle? = runCatching {
            c.contentResolver.acquireUnstableContentProviderClient(to)?.use { it.call(what, arg, with) }
        }.onFailure { Log.w("HubLink", what, it) }.getOrNull()
    }
}

/** The home screen's end: passes its marks on to SystemUI, and takes SystemUI's whenever they change. */
object HubMirror {
    private val line = Executors.newSingleThreadExecutor(); private val ui = Handler(Looper.getMainLooper()); private var on = false
    fun start(c: Context) {
        if (on) return; on = true; val app = c.applicationContext
        NotifStore.told = { op, l -> line.execute { HubLink.ask(app, HubLink.HUB, op, with = Bundle().apply { putStringArrayList("what", ArrayList(l)) }) } }
        app.contentResolver.registerContentObserver(HubLink.HUB, false, object : ContentObserver(ui) { override fun onChange(self: Boolean) = fetch(app) })
        // Muted and priority apps chosen before SystemUI had the Hub come along, once.
        val p = app.getSharedPreferences("hub", Context.MODE_PRIVATE)
        if (!p.getBoolean("moved", false)) { if (NotifStore.muted.isNotEmpty()) NotifStore.told("mute", NotifStore.muted.toList()); if (NotifStore.priority.isNotEmpty()) NotifStore.told("first", NotifStore.priority.toList()); p.edit().putBoolean("moved", true).apply() }
        fetch(app)
    }
    private fun fetch(c: Context) = line.execute {
        val b = HubLink.ask(c, HubLink.HUB, "marks") ?: return@execute
        val m = b.keySet().associateWith { b.getStringArrayList(it).orEmpty() }; ui.post { NotifStore.take(m) }
    }
}

/**
 * App names and pictures for SystemUI. The pictures are the home screen's, so an app looks the same in both. They're fetched
 * out of sight, and Android's own stands in until then, or for good if the home screen doesn't answer.
 */
class HomeLooks(private val c: Context, private val ready: () -> Unit) : Looks {
    private val line = Executors.newSingleThreadExecutor(); private val ui = Handler(Looper.getMainLooper())
    private val names = HashMap<String, String>(); private val icons = HashMap<String, Bitmap>(); private val asked = HashSet<String>()
    private val observer = object : ContentObserver(ui) { override fun onChange(self: Boolean) { icons.clear(); asked.clear(); ready() } }
    fun start() { runCatching { c.contentResolver.registerContentObserver(ICONS, false, observer) } }
    override fun name(pkg: String) = names.getOrPut(pkg) { runCatching { c.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg) }
    override fun icon(pkg: String): Drawable? { fetch(pkg); return icons[pkg]?.let { BitmapDrawable(c.resources, it) } ?: runCatching { c.packageManager.getApplicationIcon(pkg) }.getOrNull() }
    /** Worth calling as soon as a notification lands, so its picture is here by the time anyone looks. */
    fun fetch(pkg: String) {
        if (!asked.add(pkg)) return
        line.execute {
            @Suppress("DEPRECATION") val b = HubLink.ask(c, ICONS, "icon", pkg)?.getParcelable<Bitmap>("icon")
            // Not there yet, as just after the phone starts: worth another try next time.
            ui.post { if (b != null) { icons[pkg] = b; ready() } else asked -= pkg }
        }
    }
    companion object { val ICONS: Uri = Uri.parse("content://${Powers.ME}.icons") }
}
