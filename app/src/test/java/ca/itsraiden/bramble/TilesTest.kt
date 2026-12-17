package ca.itsraiden.bramble

import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.graphics.*
import android.graphics.drawable.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

/** Tiles for other people's apps, on made-up icons. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34])
class TilesTest {
    private val c get() = RuntimeEnvironment.getApplication()
    private val N = 160
    private fun shape(inset: Float, draw: (Canvas, Paint) -> Unit = { k, p -> k.drawCircle(108f, 108f, 108f * (1 - 2 * inset), p) }, color: Int = Color.BLACK) = BitmapDrawable(c.resources, Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), Paint(1).apply { this.color = color }) })
    private fun app(bg: Int, fg: Int, mono: Drawable?) = AdaptiveIconDrawable(ColorDrawable(bg), shape(.3f, color = fg), mono)
    private fun hue(p: Int) = FloatArray(3).also { Color.colorToHSV(p, it) }
    private fun same(a: Bitmap, b: Bitmap) = a.sameAs(b)
    @After fun down() { IconPack.choose(c, "") ; IconPack.setPlain(c, "x.one", false) }

    @Test fun symbolInTheAppsColour() {
        val b = Tiles.make(app(0xFF1DB954.toInt(), -1, shape(.3f)), N)
        val edge = hue(b.getPixel(12, 80)); assertTrue(edge[0] in 130f..155f); assertTrue(edge[1] > .4f); assertEquals(0, Color.alpha(b.getPixel(0, 0)))
        // White and lit from above in the middle, and always the same size whatever room the app gave it.
        assertTrue(hue(b.getPixel(80, 50))[1] < .12f); assertTrue(Color.green(b.getPixel(80, 40)) > Color.green(b.getPixel(80, 120)))
        val small = Tiles.make(app(0xFF1DB954.toInt(), -1, shape(.45f)), N); assertTrue(hue(small.getPixel(80, 36))[1] < .12f); assertTrue(hue(small.getPixel(80, 20))[1] > .3f)
    }
    @Test fun colourComesFromTheSymbolWhenTheBackIsWhite() { val (t, _) = Tiles.colours(Apps.tile(app(-1, 0xFFE53935.toInt(), null), 48)); assertTrue(hue(t)[0].let { it < 12 || it > 348 }) }
    @Test fun blackAndWhiteIsSlate() { val (t, l) = Tiles.colours(Apps.tile(app(Color.BLACK, -1, null), 48)); assertEquals(0xFF56626D.toInt(), t); assertTrue(Color.luminance(l) < Color.luminance(t)) }
    @Test fun wholeIconWithoutAUsableSymbol() {
        val plain = app(Color.BLUE, -1, null); assertTrue(same(Apps.tile(plain, N), Tiles.make(plain, N)))
        for (bad in listOf(shape(0f, { k, _ -> k.drawColor(Color.BLACK) }), shape(0f, { _, _ -> }))) { val d = app(Color.BLUE, -1, bad); assertTrue(same(Apps.tile(d, N), Tiles.make(d, N))) }
    }
    @Test fun oldIconsSitOnATile() { val b = Tiles.make(ColorDrawable(Color.RED), N); assertEquals(0xFF, Color.alpha(b.getPixel(10, 80))); assertTrue(hue(b.getPixel(10, 80))[1] < .1f); assertTrue(hue(b.getPixel(80, 80))[1] > .8f) }
    @Test fun chosenUnlessToldOtherwise() {
        c.getSharedPreferences("icons", 0).edit().clear().commit(); IconPack.forget(); assertEquals(IconPack.TILES, IconPack.chosen(c))
        val own = app(0xFF1DB954.toInt(), -1, shape(.3f)); fun look(p: String) = IconPack.icon(c, ComponentName(p, "$p.Main"), ApplicationInfo(), N) { own }
        assertNotNull(look("x.one")); IconPack.setPlain(c, "x.one", true); assertNull(look("x.one")); assertNotNull(look("x.two")); IconPack.setPlain(c, "x.one", false); assertNotNull(look("x.one")); IconPack.choose(c, ""); assertNull(look("x.one"))
    }
}
