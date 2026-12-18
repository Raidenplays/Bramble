package ca.itsraiden.bramble

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.*
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class App(val key: String, val label: String, val icon: Bitmap, val tint: Int) {
    val component: ComponentName get() = ComponentName.unflattenFromString(key)!!
    val pkg get() = component.packageName
}

/** A spot on the home screen: one app, or a folder when [folder] is set. */
class Slot(var folder: String?, val apps: MutableList<String>)

/** Installed apps, the order they sit in, and what was used last. */
class Apps(private val c: Context, private val background: Boolean = true) {
    private val prefs = c.getSharedPreferences("home", Context.MODE_PRIVATE)
    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    var all: Map<String, App> = emptyMap(); private set
    val slots = ArrayList<Slot>()
    /** Last use of each app, by key. Active Frames is built from this. */
    private val used = HashMap<String, Long>()
    private val closed = HashMap<String, Long>()
    private val lately get() = used.keys.filter { it in all && used[it]!! > (closed[it] ?: 0) }.sortedByDescending { used[it] }
    val recents: List<String> get() = lately.take(FRAMES)
    var onChange: () -> Unit = {}
    /** Lets a test supply artwork. */
    private fun iconFor(r: android.content.pm.ResolveInfo) = iconSource?.invoke(r)
    private val byPkg = HashMap<String, App?>()

    private val receiver = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) { if (i.data?.schemeSpecificPart == IconPack.chosen(c)) IconPack.forget(); load() } }

    fun start() {
        c.registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED); addAction(Intent.ACTION_PACKAGE_REPLACED); addDataScheme("package")
        })
        load()
    }
    fun stop() { runCatching { c.unregisterReceiver(receiver) }; io.shutdown() }

    fun load() {
        if (background) { if (!io.isShutdown) io.execute { val m = query(); ui.post { apply(m) } } } else apply(query())
    }

    private fun query(): Map<String, App> {
        val pm = c.packageManager; val px = (60 * c.resources.displayMetrics.density).toInt()
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != c.packageName }
            .mapNotNull { r -> runCatching {
                val who = ComponentName(r.activityInfo.packageName, r.activityInfo.name)
                val b = tile(iconFor(r) ?: IconPack.icon(c, who, r.activityInfo.applicationInfo, px) { r.loadIcon(pm) } ?: r.loadIcon(pm), px)
                App(who.flattenToString(), r.loadLabel(pm).toString(), b, tint(b))
            }.getOrNull() }
            .sortedBy { it.label.lowercase() }.associateBy { it.key }
    }

    private fun apply(m: Map<String, App>) {
        all = m; byPkg.clear()
        if (slots.isEmpty()) read()
        slots.forEach { s -> s.apps.retainAll { it in m } }
        tidy()
        val placed = slots.flatMapTo(HashSet()) { it.apps }
        m.keys.filter { it !in placed }.forEach { slots += Slot(null, mutableListOf(it)) }
        used.keys.retainAll(m.keys); closed.keys.retainAll(m.keys)
        syncUsage(); save(); onChange()
    }

    private fun tidy() {
        slots.removeAll { it.apps.isEmpty() }
        slots.forEach { if (it.apps.size == 1) it.folder = null }
    }

    private fun read() = runCatching {
        val a = JSONArray(prefs.getString("slots", "[]"))
        for (i in 0 until a.length()) a.getJSONObject(i).let { o ->
            val l = o.getJSONArray("a"); slots += Slot(if (o.has("f")) o.getString("f") else null, MutableList(l.length()) { l.getString(it) })
        }
        fun times(k: String, into: HashMap<String, Long>) = JSONObject(prefs.getString(k, "{}")!!).let { o -> o.keys().forEach { into[it] = o.getLong(it) } }
        times("used", used); times("closed", closed)
    }

    private fun save() = prefs.edit()
        .putString("slots", JSONArray(slots.map { s -> JSONObject().put("a", JSONArray(s.apps)).apply { s.folder?.let { put("f", it) } } }).toString())
        .putString("used", JSONObject(used as Map<*, *>).toString()).putString("closed", JSONObject(closed as Map<*, *>).toString()).apply()

    private fun edited() { tidy(); save(); onChange() }

    fun forPkg(p: String) = byPkg.getOrPut(p) { all.values.firstOrNull { it.pkg == p } }

    /** Moves [from] so it lands in front of the slot currently at [to]. */
    fun move(from: Int, to: Int) {
        if (from !in slots.indices || to == from || to == from + 1) return
        val s = slots.removeAt(from); slots.add((if (to > from) to - 1 else to).coerceIn(0, slots.size), s); edited()
    }
    /** Drops the slot at [from] onto [onto], making or extending a folder. */
    fun combine(from: Int, onto: Int) {
        if (from == onto || from !in slots.indices || onto !in slots.indices) return
        val a = slots[from]; val b = slots[onto]
        b.folder = b.folder ?: a.folder ?: "Folder"; b.apps += a.apps; slots.removeAt(from); edited()
    }
    fun takeOut(s: Slot, key: String) {
        val at = slots.indexOf(s); if (at < 0 || !s.apps.remove(key)) return
        slots.add(at + 1, Slot(null, mutableListOf(key))); edited()
    }
    fun ungroup(s: Slot) {
        val at = slots.indexOf(s); if (at < 0) return
        slots.removeAt(at); slots.addAll(at, s.apps.map { Slot(null, mutableListOf(it)) }); edited()
    }
    fun rename(s: Slot, n: String) { s.folder = n.trim().ifEmpty { "Folder" }; edited() }

    /** An app grows out of whatever was tapped to open it. */
    private fun from(v: android.view.View?) = v?.takeIf { it.isAttachedToWindow && it.width > 0 }?.let { android.app.ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle() }
    fun launch(key: String, v: android.view.View? = null): Boolean {
        val a = all[key] ?: return false
        val ok = runCatching {
            c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(a.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), from(v))
        }.isSuccess
        if (ok) { used[key] = System.currentTimeMillis(); save(); ui.postDelayed({ onChange() }, if (background) 400 else 0) }
        return ok
    }
    /** One tile on the Active Frames page. [task] is set when Bramble is the real switcher. */
    class Frame(val app: App, val task: Int?)
    fun frames(): List<Frame> =
        if (Powers.switcher(c)) fill(Powers.recent(c, 24)) else recents.mapNotNull { k -> all[k]?.let { Frame(it, null) } }
    /** Android stops listing an app it hasn't seen for six hours once there are five, so the rest come from Bramble's own list. */
    fun fill(open: List<Powers.Task>): List<Frame> {
        val live = open.mapNotNull { t -> forPkg(t.pkg)?.let { Frame(it, t.id) } }.distinctBy { it.app.pkg }
        val have = live.mapTo(HashSet()) { it.app.pkg }
        return (live + lately.mapNotNull { all[it] }.filter { have.add(it.pkg) }.map { Frame(it, null) }).take(FRAMES)
    }
    fun open(f: Frame, v: android.view.View? = null) = f.task != null && Powers.resume(f.task, from(v)) || launch(f.app.key, v)
    fun close(f: Frame) { if (f.task != null) Powers.recent(c, 24).filter { it.pkg == f.app.pkg }.map { it.id }.plus(f.task).distinct().forEach { Powers.end(it) }; closeFrame(f.app.key) }

    fun closeFrame(key: String) { closed[key] = System.currentTimeMillis(); save(); onChange() }

    fun canSeeUsage() = c.getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED

    /** Picks up apps opened from anywhere: notifications, links, other apps. Returns true if anything moved. */
    fun syncUsage(): Boolean {
        if (all.isEmpty() || !canSeeUsage()) return false
        val before = recents; val now = System.currentTimeMillis()
        val ev = c.getSystemService(UsageStatsManager::class.java).queryEvents(now - 24 * 3600_000L, now) ?: return false
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e); if (e.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
            val cls = "${e.packageName}/${e.className}"
            val k = all.keys.firstOrNull { it == cls } ?: forPkg(e.packageName)?.key ?: continue
            if (e.timeStamp > (used[k] ?: 0)) used[k] = e.timeStamp
        }
        return (recents != before).also { if (it) save() }
    }

    companion object {
        const val FRAMES = 8
        var iconSource: ((android.content.pm.ResolveInfo) -> Drawable?)? = null

        /** Gives every app the same square shape. Adaptive icons fill it; older ones keep their own outline. */
        fun tile(d: Drawable, px: Int): Bitmap {
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(b)
            if (d is android.graphics.drawable.AdaptiveIconDrawable) {
                val r = px * .07f
                c.clipPath(Path().apply { addRoundRect(0f, 0f, px.toFloat(), px.toFloat(), r, r, Path.Direction.CW) })
                val e = (px * .25f).toInt()
                listOf(d.background, d.foreground).forEach { l -> l?.setBounds(-e, -e, px + e, px + e); l?.draw(c) }
                // a faint light from above, so flat tiles don't look pasted on
                c.drawRect(0f, 0f, px.toFloat(), px.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, 0f, px.toFloat(), intArrayOf(0x2EFFFFFF, 0, 0x24000000), null, Shader.TileMode.CLAMP) })
            } else { d.setBounds(0, 0, px, px); d.draw(c) }
            return b
        }
        fun raster(d: Drawable, px: Int): Bitmap {
            if (d is BitmapDrawable && d.bitmap.width == px) return d.bitmap
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); d.setBounds(0, 0, px, px); d.draw(Canvas(b)); return b
        }
        /** The icon's most characteristic colour, darkened enough for white text. */
        fun tint(b: Bitmap): Int {
            val s = Bitmap.createScaledBitmap(b, 12, 12, true); val hsv = FloatArray(3)
            var r = 0f; var g = 0f; var bl = 0f; var w = 0f
            for (x in 0 until 12) for (y in 0 until 12) {
                val p = s.getPixel(x, y); if (Color.alpha(p) < 128) continue
                Color.colorToHSV(p, hsv); val k = .02f + hsv[1] * hsv[2]
                r += Color.red(p) * k; g += Color.green(p) * k; bl += Color.blue(p) * k; w += k
            }
            if (w == 0f) return 0xFF3A4046.toInt()
            Color.colorToHSV(Color.rgb((r / w).toInt(), (g / w).toInt(), (bl / w).toInt()), hsv)
            hsv[1] = hsv[1].coerceAtMost(.75f); hsv[2] = hsv[2].coerceIn(.28f, .5f)
            return Color.HSVToColor(hsv)
        }
    }
}
