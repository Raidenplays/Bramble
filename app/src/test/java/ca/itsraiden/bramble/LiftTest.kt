package ca.itsraiden.bramble

import android.graphics.Point
import android.graphics.RectF
import android.os.Looper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Putting an app away with a finger, with Android's side of it played by a stand-in. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class LiftTest {
    private val log = ArrayList<String>(); private var at = FloatArray(6); private var ready: Grab.Ready? = null; private var can = true
    private val app = object : Held {
        override fun place(x: Float, y: Float, scale: Float, tall: Float, round: Float, alpha: Float) { at = floatArrayOf(x, y, scale, tall, round, alpha) }
        override fun finish(home: Boolean) { log += if (home) "home" else "app" }
    }
    private val tile = RectF(40f, 60f, 350f, 250f)
    private val lift = Lift({ r -> ready = r; can }, { Point(716, 720) }, 2f, { tile }, { log += "plain" })
    private fun pass(ms: Long = 2000) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun itShrinksUnderTheFingerAndLandsOnItsFrame() {
        assertTrue(lift.begin()); ready!!.held(app); pass(200); lift.drag(0f, -150f); val a = at.copyOf(); lift.drag(0f, -300f); val b = at.copyOf()
        assertTrue("$a", a[2] < 1f && b[2] < a[2] && b[2] > .4f); assertEquals("Its middle stays put", 358f, b[0] + 716 * b[2] / 2, 1f)
        assertEquals("Its foot goes with the finger", 720 - 300 * .85f, b[1] + 720 * b[2], 1f)
        lift.drag(100f, -300f); assertTrue(at[0] > b[0] + 80)
        lift.toFrames(); assertTrue(lift.active); pass()
        assertEquals(listOf("home"), log); assertFalse(lift.active)
        assertEquals(40f, at[0], .5f); assertEquals(60f, at[1], .5f); assertEquals(310f, at[2] * 716, .5f); assertEquals(190f, at[3] * at[2], .5f); assertEquals(0f, at[5], .01f)
    }
    @Test fun lettingGoEarlyPutsItBack() { lift.begin(); ready!!.held(app); pass(200); lift.drag(0f, -60f); lift.drop(); pass(); assertEquals(listOf("app"), log); assertEquals(1f, at[2], .001f); assertEquals(0f, at[1], .01f) }
    @Test fun underTheHubItGoesBackOnceCovered() { lift.begin(); ready!!.held(app); pass(200); lift.drag(400f, -300f); lift.toHub(); pass(100); assertTrue(log.isEmpty() && at[2] < 1f); pass(); assertEquals(listOf("app"), log); assertEquals(1f, at[2], 0f) }
    @Test fun aFlickFasterThanAndroidStillLands() { lift.begin(); lift.drag(0f, -200f); lift.toFrames(); pass(100); assertTrue(lift.active); ready!!.held(app); pass(); assertEquals(listOf("home"), log) }
    @Test fun ifAndroidNeverAnswersHomeIsAskedForTheOrdinaryWay() {
        lift.begin(); lift.toFrames(); pass(); assertEquals(listOf("plain"), log); assertFalse(lift.active)
        // It turns up after all: home has been asked for, so home it is.
        ready!!.held(app); assertEquals(listOf("plain", "home"), log)
    }
    @Test fun heldForAWhileBeforeAndroidAnswersIsFine() { lift.begin(); pass(5000); assertTrue(lift.active); ready!!.held(app); pass(200); lift.drag(0f, -300f); lift.toFrames(); pass(); assertEquals(listOf("home"), log) }
    @Test fun takenAwayHalfway() { lift.begin(); ready!!.held(app); pass(200); lift.drag(0f, -200f); ready!!.held(null); assertFalse(lift.active); lift.toFrames(); pass(); assertTrue(log.isEmpty()); assertTrue(lift.begin()) }
    @Test fun refused() { can = false; assertFalse(lift.begin()); assertFalse(lift.active); can = true; lift.begin(); ready!!.held(null); assertFalse(lift.active) }
    @Test fun refusedAfterLettingGoStillGoesHome() { lift.begin(); lift.toFrames(); ready!!.held(null); pass(); assertEquals(listOf("plain"), log) }
}
