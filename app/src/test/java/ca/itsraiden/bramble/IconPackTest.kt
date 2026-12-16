package ca.itsraiden.bramble

import android.content.*
import android.content.pm.*
import android.graphics.*
import android.graphics.drawable.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.xmlpull.v1.XmlPullParserFactory

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class IconPackTest {
    private val c get() = RuntimeEnvironment.getApplication()
    private val xml = """<?xml version="1.0" encoding="utf-8"?><resources><iconback img1="back" /><iconmask img1="mask" /><iconupon img1="upon" /><scale factor="0.5" />
        <item component="ComponentInfo{x.one/x.one.Main}" drawable="one" /><item component="ComponentInfo{x.two/.Main}" drawable="missing" />
        <item component=":BROWSER" drawable="web" /><item component="ComponentInfo{nonsense" drawable="one" /><item drawable="one" /></resources>"""
    private fun filter(s: String = xml) = IconPack.parse(XmlPullParserFactory.newInstance().newPullParser().apply { setInput(s.reader()) })
    private val parts = mapOf("one" to Color.GREEN, "back" to Color.BLUE, "upon" to 0)
    private val user = ApplicationInfo(); private val system = ApplicationInfo().apply { flags = ApplicationInfo.FLAG_SYSTEM }
    private fun look(pkg: String, app: ApplicationInfo = user) = IconPack.icon(c, ComponentName(pkg, "$pkg.Main"), app, 100) { ColorDrawable(Color.RED) }?.let { Apps.raster(it, 100) }

    @Before fun up() { Apps.iconSource = null; IconPack.opener = { _, _ -> IconPack.Open(filter()) { n -> parts[n]?.let(::ColorDrawable) } }; IconPack.setEverywhere(c, false); IconPack.choose(c, "x.pack") }
    @After fun down() { IconPack.choose(c, "") }

    @Test fun readsTheList() { val f = filter(); assertEquals(mapOf("x.one/x.one.Main" to "one", "x.two/x.two.Main" to "missing"), f.icons); assertEquals(listOf("back"), f.back); assertEquals("mask", f.mask); assertEquals(.5f, f.scale, 0f) }
    @Test fun usesThePacksPicture() = assertEquals(Color.GREEN, look("x.one")!!.getPixel(50, 50))
    /** No picture for it, or one the pack promises but doesn't have: its own icon, smaller, on the pack's backing. */
    @Test fun dressesTheRest() = listOf("x.three", "x.two").forEach { val b = look(it)!!; assertEquals(Color.RED, b.getPixel(50, 50)); assertEquals(Color.BLUE, b.getPixel(5, 5)) }
    @Test fun leavesOursAloneUnlessAsked() { assertNull(look("x.one", system)); IconPack.setEverywhere(c, true); assertEquals(Color.GREEN, look("x.one", system)!!.getPixel(50, 50)) }
    @Test fun noPackOrABrokenOneChangesNothing() {
        IconPack.opener = { _, _ -> error("broken") }; IconPack.choose(c, "x.bad"); assertNull(look("x.one"))
        IconPack.choose(c, ""); assertNull(look("x.one"))
    }
    @Test fun reachesTheHomeScreenAndEverywhereElse() {
        val pm = Shadows.shadowOf(c.packageManager); val who = ComponentName("x.one", "x.one.Main")
        pm.addOrUpdateActivity(ActivityInfo().apply { packageName = "x.one"; name = who.className; nonLocalizedLabel = "One"; exported = true; applicationInfo = ApplicationInfo().apply { packageName = "x.one" } })
        pm.addIntentFilterForActivity(who, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }); pm.setApplicationIcon("x.one", ColorDrawable(Color.RED)); pm.addActivityIcon(who, ColorDrawable(Color.RED))
        val apps = Apps(c, false); apps.load(); val look = Look(c)
        fun seen() = listOf(apps.forPkg("x.one")!!.icon, Apps.raster(look.icon("x.one")!!, 100)).map { it.getPixel(40, 40) }
        assertEquals(listOf(Color.GREEN, Color.GREEN), seen())
        IconPack.choose(c, ""); apps.load(); val (home, rest) = seen(); assertNotEquals(Color.GREEN, home); assertEquals(Color.RED, rest)
    }
}
