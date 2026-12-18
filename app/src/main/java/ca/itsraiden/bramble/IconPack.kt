package ca.itsraiden.bramble

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** Icon packs, in the format nearly all of them share: an "appfilter" list that says which picture is for which app. */
object IconPack {
    private val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme", "com.anddoes.launcher.THEME")

    /** What an appfilter says. [back], [mask] and [upon] dress the icons the pack has no picture for. */
    class Filter(val icons: Map<String, String>, val back: List<String>, val mask: String?, val upon: String?, val scale: Float)
    class Open(val filter: Filter, val find: (String) -> Drawable?)

    private var name = ""
    private var pack: Open? = null
    /** Goes up whenever icons may look different, so copies kept elsewhere know to go. */
    @Volatile var version = 0; private set
    /** A test can hand over a pack of its own. */
    var opener: (Context, String) -> Open? = ::read

    private fun prefs(c: Context) = c.getSharedPreferences("icons", Context.MODE_PRIVATE)
    /** Bramble's own tiles, which are what apps wear until something else is picked. Empty means each app's own icon. */
    const val TILES = "*tiles"
    fun chosen(c: Context): String = prefs(c).getString("pack", TILES)!!
    /** Apps set to keep their own icon whatever the rest wear. */
    fun plain(c: Context, pkg: String) = pkg in prefs(c).getStringSet("plain", null).orEmpty()
    fun setPlain(c: Context, pkg: String, on: Boolean) { val l = prefs(c).getStringSet("plain", null).orEmpty(); prefs(c).edit().putStringSet("plain", if (on) l + pkg else l - pkg).apply(); forget() }
    /** Apps we have drawn an icon for, but set to show their own symbol on a tile. */
    fun symbol(c: Context, pkg: String) = pkg in prefs(c).getStringSet("symbol", null).orEmpty()
    fun setSymbol(c: Context, pkg: String, on: Boolean) { val l = prefs(c).getStringSet("symbol", null).orEmpty(); prefs(c).edit().putStringSet("symbol", if (on) l + pkg else l - pkg).apply(); forget() }
    /** Drawn for BrambleOS already. On another phone nothing is. */
    fun ours(c: Context, app: ApplicationInfo) = app.flags and ApplicationInfo.FLAG_SYSTEM != 0 && Powers.builtIn(c)
    /** Whether it may also replace the icons drawn for BrambleOS's own apps. */
    fun everywhere(c: Context) = prefs(c).getBoolean("everywhere", false)
    fun choose(c: Context, pkg: String) { prefs(c).edit().putString("pack", pkg).apply(); forget() }
    fun setEverywhere(c: Context, on: Boolean) { prefs(c).edit().putBoolean("everywhere", on).apply(); forget() }
    @Synchronized fun forget() { pack = null; name = ""; version++; changed() }
    /** Someone outside this process has copies too. */
    @Volatile var changed: () -> Unit = {}

    fun installed(c: Context): List<Pair<String, String>> = ACTIONS.flatMap { runCatching { c.packageManager.queryIntentActivities(Intent(it), 0) }.getOrDefault(emptyList()) }
        .distinctBy { it.activityInfo.packageName }.map { it.activityInfo.packageName to it.activityInfo.applicationInfo.loadLabel(c.packageManager).toString() }.sortedBy { it.second.lowercase() }

    @Synchronized private fun current(c: Context): Open? {
        val want = chosen(c); if (want.isEmpty() || want == TILES) return null
        if (want != name) { name = want; pack = runCatching { opener(c, want) }.getOrNull() }
        return pack
    }

    /** The pack's picture for an app, or null to leave the app's own alone. */
    fun icon(c: Context, who: ComponentName, app: ApplicationInfo, px: Int, own: () -> Drawable): Drawable? {
        if (plain(c, who.packageName)) return null
        if (chosen(c) == TILES) return if (ours(c, app)) runCatching { Drawn.own(c, who.packageName) }.getOrNull() else (if (symbol(c, who.packageName)) null else runCatching { Drawn.icon(c, who.packageName) }.getOrNull()) ?: runCatching { BitmapDrawable(c.resources, Tiles.make(own(), px)) }.getOrNull()
        val p = current(c) ?: return null
        if (!everywhere(c) && app.flags and ApplicationInfo.FLAG_SYSTEM != 0) return null
        p.filter.icons[who.flattenToString()]?.let { n -> runCatching { p.find(n) }.getOrNull()?.let { return it } }
        if (p.filter.back.isEmpty() && p.filter.mask == null && p.filter.upon == null) return null
        return runCatching { BitmapDrawable(c.resources, dress(p, who, own(), px)) }.getOrNull()
    }
    /** The same, for the places that only know an app by its package. */
    fun icon(c: Context, pkg: String, px: Int): Drawable? {
        if (chosen(c).isEmpty()) return null
        val r = c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg), 0).firstOrNull() ?: return null
        return icon(c, ComponentName(r.activityInfo.packageName, r.activityInfo.name), r.activityInfo.applicationInfo, px) { r.loadIcon(c.packageManager) }
    }

    private fun dress(p: Open, who: ComponentName, own: Drawable, px: Int): Bitmap {
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(out); val f = p.filter; val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val all = RectF(0f, 0f, px.toFloat(), px.toFloat()); val edge = px * (1 - f.scale) / 2
        val layer = c.saveLayer(all, null)
        c.drawBitmap(Apps.tile(own, px), null, RectF(edge, edge, px - edge, px - edge), pen)
        // Wherever a mask is solid, the icon is cut away.
        f.mask?.let(p.find)?.let { pen.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT); c.drawBitmap(Apps.raster(it, px), null, all, pen); pen.xfermode = null }
        if (f.back.isNotEmpty()) p.find(f.back[(who.hashCode() and 0x7FFFFFFF) % f.back.size])?.let { pen.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER); c.drawBitmap(Apps.raster(it, px), null, all, pen); pen.xfermode = null }
        c.restoreToCount(layer)
        f.upon?.let(p.find)?.let { it.setBounds(0, 0, px, px); it.draw(c) }
        return out
    }

    private fun read(c: Context, pkg: String): Open? {
        val res = c.packageManager.getResourcesForApplication(pkg)
        fun id(type: String, n: String) = res.getIdentifier(n, type, pkg)
        val x: XmlPullParser = id("xml", "appfilter").takeIf { it != 0 }?.let { res.getXml(it) }
            ?: XmlPullParserFactory.newInstance().newPullParser().apply { setInput(id("raw", "appfilter").takeIf { it != 0 }?.let { res.openRawResource(it) } ?: res.assets.open("appfilter.xml"), "UTF-8") }
        return Open(parse(x)) { n -> (id("drawable", n).takeIf { it != 0 } ?: id("mipmap", n).takeIf { it != 0 })?.let { res.getDrawable(it, null) } }
    }

    fun parse(x: XmlPullParser): Filter {
        val icons = HashMap<String, String>(); val back = ArrayList<String>(); var mask: String? = null; var upon: String? = null; var scale = 1f
        fun imgs() = (0 until x.attributeCount).filter { x.getAttributeName(it).startsWith("img") }.map { x.getAttributeValue(it) }
        while (x.next() != XmlPullParser.END_DOCUMENT) {
            if (x.eventType != XmlPullParser.START_TAG) continue
            when (x.name) {
                "item" -> { val who = x.getAttributeValue(null, "component"); val pic = x.getAttributeValue(null, "drawable")
                    if (who != null && !pic.isNullOrBlank() && who.startsWith("ComponentInfo{")) ComponentName.unflattenFromString(who.substringAfter('{').substringBefore('}'))?.let { icons.putIfAbsent(it.flattenToString(), pic) } }
                "iconback" -> back += imgs(); "iconmask" -> mask = imgs().firstOrNull(); "iconupon" -> upon = imgs().firstOrNull()
                "scale" -> x.getAttributeValue(null, "factor")?.toFloatOrNull()?.let { scale = it.coerceIn(.3f, 1.5f) }
            }
        }
        return Filter(icons, back, mask, upon, scale)
    }
}
