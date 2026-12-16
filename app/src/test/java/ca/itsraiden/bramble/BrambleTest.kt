package ca.itsraiden.bramble

import android.app.*
import android.content.*
import android.content.pm.*
import android.graphics.*
import android.graphics.drawable.*
import android.os.*
import android.service.notification.StatusBarNotification
import android.view.*
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*
import java.io.File
import java.time.Duration

class TestLauncher : LauncherActivity() { override fun loadInBackground() = false }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
class BrambleTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val names = listOf("Calendar", "Camera", "Chrome", "Clock", "Contacts", "Discord", "Drive", "Files", "Gallery", "Gmail", "Maps", "Messages", "Minecraft", "Music", "Notes", "Phone", "Photos", "Play Store", "Reddit", "Settings", "Signal", "Spotify", "Steam", "Translate", "Twitch", "Weather", "YouTube", "Wallet", "Calculator")
    private val backend = object : NotifStore.Backend { val gone = ArrayList<String>(); override fun dismiss(key: String) { gone += key }; override fun snooze(key: String, ms: Long) {} }
    private lateinit var a: TestLauncher
    private lateinit var ctl: android.app.Activity

    private fun pkg(n: String) = "t." + n.lowercase().replace(" ", "")

    @Before fun up() {
        val pm = shadowOf(app.packageManager)
        names.forEachIndexed { i, n ->
            val c = ComponentName(pkg(n), pkg(n) + ".Main")
            pm.addOrUpdateActivity(ActivityInfo().apply { packageName = c.packageName; name = c.className; nonLocalizedLabel = n; exported = true; applicationInfo = ApplicationInfo().apply { packageName = c.packageName; nonLocalizedLabel = n; name = n } })
            pm.addIntentFilterForActivity(c, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
            val b = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888); val k = Canvas(b)
            val p = Paint(1).apply { color = Color.HSVToColor(floatArrayOf(i * 47f % 360, .7f, .85f)) }
            k.drawRoundRect(4f, 4f, 156f, 156f, 34f, 34f, p); p.color = -1; p.textSize = 90f; p.textAlign = Paint.Align.CENTER; k.drawText(n.take(1), 80f, 112f, p)
            pm.addActivityIcon(c, BitmapDrawable(app.resources, b)); pm.setApplicationIcon(c.packageName, BitmapDrawable(app.resources, b))
        }
        app.getSharedPreferences("home", 0).edit().clear().putBoolean("asked", true).commit()
        Apps.iconSource = { r -> art(r.activityInfo.nonLocalizedLabel?.toString() ?: "?") }
        NotifStore.init(app); NotifStore.backend = backend; NotifStore.reset(emptyList())
        val c = Robolectric.buildActivity(TestLauncher::class.java).setup(); a = c.get(); a.window.decorView.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF0B1E2D.toInt(), 0xFF2B6A7C.toInt(), 0xFFB9785A.toInt(), 0xFF2A1420.toInt())); idle()
    }
    private val glyphs = listOf(R.drawable.i_phone, R.drawable.i_camera, R.drawable.i_web, R.drawable.i_alarm, R.drawable.i_folder, R.drawable.i_star, R.drawable.i_send, R.drawable.i_edit, R.drawable.i_bell, R.drawable.i_info, R.drawable.i_bright, R.drawable.i_sound)
    private val shades = intArrayOf(0xFFEFB310.toInt(), 0xFF2F5FA8.toInt(), 0xFF1BA1E2.toInt(), 0xFF3C3F94.toInt(), 0xFF2E7D32.toInt(), 0xFFB3261E.toInt(), 0xFF00897B.toInt(), 0xFFEF7D00.toInt(), 0xFF455A64.toInt(), 0xFF7B2D8E.toInt())
    /** Stand-in adaptive icons, so the pictures look like a real phone. */
    private fun art(n: String): Drawable { val i = names.indexOf(n).coerceAtLeast(0)
        val g = app.getDrawable(glyphs[i % glyphs.size])!!.mutate().apply { setTint(-1) }
        return AdaptiveIconDrawable(ColorDrawable(shades[(i * 7) % shades.size]), InsetDrawable(g, 0.31f)) }
    private fun idle(ms: Long = 900) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun shot(n: String) {
        idle(); val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File("build/shots").mkdirs(); File("build/shots/$n.png").outputStream().use { Bitmap.createScaledBitmap(b, v.width / 2, v.height / 2, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun touch(act: Int, x: Float, y: Float, t: Long) { val e = MotionEvent.obtain(t0, t0 + t, act, x, y, 0); a.root.dispatchTouchEvent(e); e.recycle() }
    private var t0 = 0L
    private fun swipe(x0: Float, y0: Float, x1: Float, y1: Float, up: Boolean = true, hold: Long = 0) {
        t0 = SystemClock.uptimeMillis(); touch(0, x0, y0, 0); if (hold > 0) idle(hold)
        for (i in 1..12) { idle(16); touch(2, x0 + (x1 - x0) * i / 12, y0 + (y1 - y0) * i / 12, hold + i * 16L) }
        if (up) { touch(1, x1, y1, hold + 200); idle() }
    }
    private fun post(n: String, id: Int, ageMin: Int, ongoing: Boolean = false, b: Notification.Builder.() -> Unit): StatusBarNotification {
        val x = Notification.Builder(app, "c").setSmallIcon(R.drawable.i_bell).setWhen(System.currentTimeMillis() - ageMin * 60000L).setOngoing(ongoing).apply(b).build()
        val s = StatusBarNotification(pkg(n), pkg(n), id, null, 1, 1, 0, x, Process.myUserHandle(), System.currentTimeMillis() - ageMin * 60000L)
        NotifStore.put(HubItem.from(s)); return s
    }
    private fun pi(n: String, mutable: Boolean = false) = PendingIntent.getBroadcast(app, n.hashCode(), Intent(n), if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
    private fun fill() {
        val alex = android.app.Person.Builder().setName("Alex").build(); val me = android.app.Person.Builder().setName("Me").build(); val now = System.currentTimeMillis()
        post("Messages", 1, 3) {
            setStyle(Notification.MessagingStyle(me).addMessage("You around tonight?", now - 400000, alex).addMessage("Off at 9", now - 300000, null as android.app.Person?).addMessage("Nice, want to hop on the server after?", now - 180000, alex))
            setContentTitle("Alex")
            addAction(Notification.Action.Builder(null as Icon?, "Reply", pi("REPLY", true)).addRemoteInput(RemoteInput.Builder("r").build()).build())
            addAction(Notification.Action.Builder(null as Icon?, "Mark as read", pi("READ")).build())
        }
        post("Gmail", 2, 25) { setContentTitle("GitHub"); setContentText("Your build finished"); setContentIntent(pi("OPEN")); setAutoCancel(true) }
        post("YouTube", 3, 60) { setContentTitle("New comment"); setContentText("This one actually got me") }
        post("Discord", 4, 60 * 26) { setContentTitle("#builds"); setContentText("New screenshots are up") }
        post("Drive", 5, 1, true) { setContentTitle("Uploading 3 files"); setContentText("42%"); setProgress(100, 42, false) }
        post("Phone", 6, 4, true) { setContentTitle("Call with Sam"); setUsesChronometer(true); addAction(Notification.Action.Builder(null as Icon?, "Hang up", pi("HANG")).build()) }
        idle()
    }

    @Test fun screens() {
        shot("1_apps"); assertEquals(2, a.pager.page)
        fill()
        listOf("Music", "Reddit", "Messages", "YouTube", "Gmail").forEach { n -> a.open(a.apps.forPkg(pkg(n))!!.key); idle(20) }
        a.pager.go(1); shot("2_frames"); a.pager.go(1, false); a.pager.scrollTo(a.pager.width * 35 / 100, 0); a.pager.onScroll(.35f); shot("2b_peek"); a.pager.go(1, false)
        a.pager.go(2); a.apps.combine(2, 1); idle(); shot("3_apps_sparks")
        a.folder.open(a.apps.slots[1]); shot("4_folder"); a.folder.close()
        a.quick.open(); shot("5_quick"); a.quick.close(); idle()
        a.pager.go(0); shot("6_hub"); a.hub.findViewWithText("Accounts")?.performClick(); shot("6b_drawer"); a.hub.closeDrawer(); idle()
        a.hub.openItem(NotifStore.visible().first { it.pkg == pkg("Messages") }); shot("7_detail"); a.hub.closeDetail(); idle()
        a.appMenu(a.apps.forPkg(pkg("Maps"))!!.key); shot("8_menu"); a.side.close(); idle()
        a.search.open(); val f = a.search.findFocus() as android.widget.EditText; f.setText("m"); shot("9_search")
        NotifStore.reset(emptyList()); a.search.close(); shot("10_hub_empty")
        NotifStore.backend = null; shot("11_hub_setup")
    }

    /** Titan Pocket: 716x720 and a hardware keyboard. */
    @Test @Config(sdk = [30], qualifiers = "w358dp-h360dp-xhdpi") fun squareKeyboardPhone() {
        shot("t1_apps"); assertEquals(15, (a.pager.getChildAt(2) as ViewGroup).childCount); fill()
        listOf("Music", "Reddit", "Messages", "Gmail").forEach { n -> a.open(a.apps.forPkg(pkg(n))!!.key); idle(20) }
        a.pager.go(1); shot("t2_frames"); a.quick.open(); shot("t3_quick"); a.quick.close(); idle(); a.pager.go(0); shot("t4_hub")
        a.hub.openItem(NotifStore.visible().first { it.pkg == pkg("Messages") }); shot("t5_detail"); a.hub.closeDetail(); a.pager.go(2); idle()
        a.window.decorView.clearFocus(); a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_S)); assertTrue(a.search.isOpen); shot("t6_search")
    }

    /** What the Titan Pocket really reports: 720 x 720 at 220 dpi, which reads as a much bigger screen. */
    @Test @Config(sdk = [34], qualifiers = "w524dp-h524dp-220dpi") fun titanAtItsRealDensity() {
        assertTrue(a.square); assertEquals(360, a.resources.configuration.screenWidthDp); shot("r1_apps"); assertEquals(15, (a.pager.getChildAt(2) as ViewGroup).childCount); fill()
        a.quick.open(); shot("r2_quick"); a.quick.close(); idle(); a.pager.go(0); shot("r3_hub")
        val c = ContextThemeWrapper(app, R.style.Launcher).apply { applyOverrideConfiguration(app.roomier()) }
        val v = LockView(c); v.paper(picture()); a.setContentView(v); shot("r4_lock")
    }

    /** What SystemUI sends: the app switch key, then a disconnect that must be answered. */
    @Test fun switcherAnswersSystemUi() {
        val b = Robolectric.buildService(SwitcherService::class.java).create().get().onBind(Intent())
        val face = "com.android.systemui.shared.recents.ILauncherProxy"
        fun send(code: Int, fill: (Parcel) -> Unit = {}) { val p = Parcel.obtain(); p.writeInterfaceToken(face); fill(p); p.setDataPosition(0); assertTrue(b.transact(code, p, null, 1)); p.recycle(); idle() }
        send(13) { it.writeInt(0) }; send(17) { it.writeLong(0); it.writeInt(0) }
        a.pager.go(2, false); idle(); while (shadowOf(app).nextStartedActivity != null) Unit
        send(7); assertEquals(LauncherActivity.FRAMES, shadowOf(app).nextStartedActivity.action)
        var answered = 0
        val cb = object : Binder() { override fun onTransact(c: Int, d: Parcel, r: Parcel?, f: Int): Boolean { d.enforceInterface("android.os.IRemoteCallback"); assertEquals(1, c); answered++; return true } }
        send(36) { it.writeStrongBinder(cb) }; assertEquals(1, answered)
    }
    @Test fun framesRequestLandsOnFrames() {
        a.pager.go(0, false); a.onNewIntent(Intent(LauncherActivity.FRAMES)); idle(); assertEquals(1, a.pager.page)
        a.onNewIntent(Intent(LauncherActivity.SEARCH)); idle(); assertTrue(a.search.isOpen)
    }
    /** The Hub over another app: half pulled, open, stepped back out of. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun peekOverAnotherApp() {
        fill(); var gone = false
        val p = Peek(ContextThemeWrapper(app, R.style.Launcher), { gone = true }, {}); val host = android.widget.FrameLayout(a).apply { setBackgroundColor(0xFF1E88A8.toInt()); addView(p) }
        a.setContentView(host); idle(); p.drag(300f); shot("p1_peek"); p.open(); idle(); shot("p2_open")
        fun back() { p.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)); p.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)); idle() }
        val hub = p.getChildAt(1) as HubView; hub.openItem(NotifStore.visible().first { it.pkg == pkg("Messages") }); idle(); assertTrue(hub.detailOpen)
        back(); assertFalse(hub.detailOpen); assertFalse(gone); back(); assertTrue(gone)
    }
    /** Dragged open before its first layout, as it is over another app. */
    @Test fun quickPanelStartsHiddenWhenDragged() {
        val q = QuickPanel(ContextThemeWrapper(app, R.style.Launcher)); var closed = 0; q.onClosed = { closed++ }
        q.drag(40f); val sheet = q.getChildAt(1); assertTrue(sheet.translationY < -200f)
        a.setContentView(q); idle(); q.release(-5000f); idle(); assertEquals(1, closed)
    }

    private fun find(v: View, d: String): View? { if (v.contentDescription?.startsWith(d) == true) return v; if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), d)?.let { return it }; return null }

    /** Two columns that scroll on the Titan, closing only once there's nothing more to scroll to. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun quickTilesSwitchAndScroll() {
        android.provider.Settings.System.putInt(app.contentResolver, "screen_brightness_mode", 1); android.provider.Settings.Global.putInt(app.contentResolver, "bluetooth_on", 1)
        a.pager.go(2, false); a.quick.open(); shot("q1_titan"); val am = app.getSystemService(android.media.AudioManager::class.java)
        find(a.quick, "Notifications, Normal, switch")!!.performClick(); assertEquals(1, am.ringerMode); find(a.quick, "Notifications, Vibrate")!!.performClick(); assertEquals(0, am.ringerMode)
        val l = IntArray(2); find(a.quick, "Wi-Fi")!!.getLocationOnScreen(l); val x = l[0] + 20f; val y = l[1].toFloat()
        swipe(x, y + 200, x, y + 20); shot("q2_scrolled"); assertTrue(a.quick.isOpen)
        find(a.quick, "Brightness, Auto, on")!!.let { b -> (b.parent as ViewGroup).getChildAt(1).performClick() }; idle(); assertNotNull(find(a.quick, "Brightness")); shot("q3_brightness")
        swipe(x, y + 250, x, y - 350); swipe(x, y + 250, x, y - 350); swipe(x, y + 250, x, y - 350); assertFalse(a.quick.isOpen)
    }
    /** As it looks over another app, with its own status bar. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun quickPanelOverAnotherApp() {
        val q = QuickPanel(ContextThemeWrapper(app, R.style.Launcher), true); q.inset(52); q.drag(40f)
        a.setContentView(android.widget.FrameLayout(a).apply { setBackgroundColor(0xFF1E88A8.toInt()); addView(q) }); idle(); q.drag(300f); idle(); shot("q4_half"); q.release(900f); idle(); shot("q5_over_app"); assertTrue(q.isOpen)
    }
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun bannersShowCallsAndMessages() {
        fill(); var gone = 0; var replied: HubItem? = null
        val look = Look(app); val v = Banner(ContextThemeWrapper(app, R.style.Launcher), { look.icon(it.pkg) }, { look.name(it.pkg) }, { replied = it }, { gone++ })
        a.setContentView(android.widget.FrameLayout(a).apply { setBackgroundColor(0xFF1E88A8.toInt()); addView(v, android.widget.FrameLayout.LayoutParams(-1, -2)) })
        v.show(NotifStore.visible().first { it.pkg == pkg("Messages") }); idle(); shot("b1_message")
        val sam = android.app.Person.Builder().setName("Sam").build()
        val s = post("Phone", 9, 0) { setContentTitle("Sam"); setContentText("Incoming call"); setCategory(Notification.CATEGORY_CALL); setStyle(Notification.CallStyle.forIncomingCall(sam, pi("NO"), pi("YES"))); setFullScreenIntent(pi("FULL"), true) }
        val call = NotifStore.find(s.key)!!; assertTrue(call.call); assertEquals(listOf("Decline", "Answer"), call.actions.map { it.title.toString() })
        v.show(call); idle(); shot("b2_call"); idle(60_000); assertEquals(0, gone)
        val o = ArrayList<View>(); v.findViewsWithText(o, "Answer", View.FIND_VIEWS_WITH_TEXT); o.single().performClick(); idle()
        assertEquals("YES", shadowOf(app as android.app.Application).broadcastIntents.last().action); assertEquals(1, gone)
        val w = Banner(ContextThemeWrapper(app, R.style.Launcher), { null }, { "" }, { replied = it }, { gone++ }); a.setContentView(w); w.show(NotifStore.visible().first { it.pkg == pkg("Messages") })
        idle(5000); assertEquals(1, gone); idle(2500); assertEquals(2, gone)
    }
    private fun picture(): Bitmap { val b = Bitmap.createBitmap(716, 720, Bitmap.Config.ARGB_8888); GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF0B1E2D.toInt(), 0xFF2B6A7C.toInt(), 0xFFB9785A.toInt(), 0xFF2A1420.toInt())).apply { setBounds(0, 0, 716, 720); draw(Canvas(b)) }; return b }
    private fun lockShots(n: String) {
        fill(); post("Signal", 8, 2) { setContentTitle("Bank"); setContentText("Your code is 123456"); setVisibility(Notification.VISIBILITY_PRIVATE) }; post("Steam", 12, 2) { setContentTitle("Secret"); setVisibility(Notification.VISIBILITY_SECRET) }
        val ms = android.media.session.MediaSession(app, "m").apply { setMetadata(android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Night Drive").putString("android.media.metadata.ARTIST", "The Band").build()) }
        val v = LockView(ContextThemeWrapper(app, R.style.Launcher)); v.paper(picture()); a.setContentView(v); shot("${n}_lock")
        assertNull(find(v, "Steam")); find(v, "Messages")!!.performClick(); idle(); shot("${n}_preview")
        post("Music", 13, 0, true) { setContentTitle("Night Drive"); setContentText("The Band"); setStyle(Notification.MediaStyle().setMediaSession(ms.sessionToken)) }; find(v, "Messages")!!.performClick(); shot("${n}_music")
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true); android.provider.Settings.Secure.putInt(app.contentResolver, "lock_screen_allow_private_notifications", 0)
        find(v, "Signal")!!.performClick(); idle(); val o = ArrayList<View>()
        v.findViewsWithText(o, "123456", View.FIND_VIEWS_WITH_TEXT); assertTrue(o.isEmpty()); v.findViewsWithText(o, "Unlock to read", View.FIND_VIEWS_WITH_TEXT); assertEquals(1, o.size); shot("${n}_private")
    }
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun lockScreenOnTitan() = lockShots("k1")
    @Test fun lockScreenOnTallPhone() = lockShots("k2")

    /** When it shows, steps aside, and gives up, as SystemUI's signals change. */
    @Test fun lockFollowsSystemUi() {
        val S = Lock.SHOWING; val C = Lock.COVERED; val B = Lock.BOUNCER; val on = ArrayList<LockView>(); val km = shadowOf(app.getSystemService(KeyguardManager::class.java))
        val l = Lock(ContextThemeWrapper(app, R.style.Launcher), { on += it; a.setContentView(it) }, { on -= it }); l.start(); idle()
        fun up() { val v = on.single(); val w = v.width / 2f; val h = v.height * .9f; t0 = SystemClock.uptimeMillis()
            fun t(act: Int, y: Float, n: Long) { val e = MotionEvent.obtain(t0, t0 + n, act, w, y, 0); v.dispatchTouchEvent(e); e.recycle() }
            t(0, h, 0); for (i in 1..10) t(2, h - v.height * .05f * i, i * 16L); t(1, h - v.height * .5f, 170); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) }
        km.setKeyguardLocked(true); l.state(S); assertEquals(1, on.size); idle()
        // A call or the camera covers the lock, then goes.
        l.state(C); assertEquals(0, on.size); l.state(S); assertEquals(1, on.size); idle(); while (shadowOf(app).nextStartedActivity != null) Unit
        // Up asks Android to unlock. No blink until its PIN screen is there, and back if that's called off.
        up(); assertEquals(UnlockActivity::class.java.name, shadowOf(app).nextStartedActivity.component!!.className)
        l.state(C); assertEquals(1, on.size); l.state(C or B); assertEquals(0, on.size); idle(5000); l.state(S); assertEquals(1, on.size); idle()
        // Unlocked.
        up(); l.state(C); l.state(C or B); l.state(0); assertEquals(0, on.size)
        // An unlock that goes nowhere leaves Android's lock screen usable, until next time.
        l.state(S); idle(); up(); assertEquals(1, on.size); idle(3000); assertEquals(0, on.size); l.state(S); assertEquals(0, on.size); l.screenOff(); assertEquals(1, on.size)
        l.stop(); assertEquals(0, on.size)
    }
    /** SystemUI only looks for the switcher once, while the phone is still locked after starting. */
    @Test fun switcherIsFoundBeforeFirstUnlock() {
        val s = app.packageManager.getServiceInfo(ComponentName(app, SwitcherService::class.java), PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE); assertTrue(s.directBootAware)
    }

    @Test fun swipesMoveBetweenPages() {
        val w = a.root.width.toFloat(); val y = a.root.height / 2f
        swipe(w * .2f, y, w * .8f, y); assertEquals(1, a.pager.page)
        swipe(w * .2f, y, w * .8f, y); assertEquals(0, a.pager.page)
        swipe(w * .8f, y, w * .2f, y); assertEquals(1, a.pager.page)
    }
    @Test fun pullDownOpensQuickPanelAndUpCloses() {
        val w = a.root.width / 2f; val h = a.root.height.toFloat()
        swipe(w, h * .1f, w, h * .6f); assertTrue(a.quick.isOpen)
        swipe(w, h * .8f, w, h * .2f); assertFalse(a.quick.isOpen)
    }
    @Test fun swipeRightDismissesInHubAndLeftGoesHome() {
        fill(); a.pager.go(0); idle(); val before = NotifStore.visible().size
        val row = rows().first { it.item.pkg == pkg("Gmail") }; val l = IntArray(2); row.getLocationOnScreen(l); val y = l[1] + row.height / 2f
        swipe(200f, y, 900f, y); assertEquals(before - 1, NotifStore.visible().size); assertEquals(0, a.pager.page); assertEquals(1, backend.gone.size)
        swipe(900f, y, 200f, y); assertEquals(1, a.pager.page)
    }
    private fun rows(): List<HubView.HubRow> { val o = ArrayList<HubView.HubRow>(); fun go(v: View) { if (v is HubView.HubRow) o += v; if (v is ViewGroup) for (i in 0 until v.childCount) go(v.getChildAt(i)) }; go(a.hub); return o }

    private fun center(i: Int): PointF { val p = a.pager.getChildAt(2) as IconPage; val v = p.getChildAt(i); val l = IntArray(2); v.getLocationOnScreen(l); return PointF(l[0] + v.width / 2f, l[1] + v.height / 2f) }
    @Test fun longPressDragMakesFolderAndReorders() {
        val first = a.apps.slots[0].apps[0]; val n = a.apps.slots.size
        val f = center(0); val t = center(5); swipe(f.x, f.y, t.x, t.y, hold = 700)
        assertEquals(n - 1, a.apps.slots.size); val s = a.apps.slots.first { it.folder != null }; assertTrue(first in s.apps); assertEquals(2, s.apps.size)
        val k = a.apps.slots[0].apps[0]; val f2 = center(0); val t2 = center(2); val cw = center(1).x - center(0).x
        swipe(f2.x, f2.y, t2.x + cw * .4f, t2.y, hold = 700); assertEquals(k, a.apps.slots[2].apps[0])
    }
    @Test fun longPressWithoutMovingOpensMenu() {
        val f = center(3); t0 = SystemClock.uptimeMillis(); touch(0, f.x, f.y, 0); idle(700); touch(1, f.x, f.y, 700); idle(); assertTrue(a.side.isOpen)
    }
    @Test fun layoutAndFramesSurviveRestart() {
        a.apps.combine(0, 1); a.apps.rename(a.apps.slots[0], "Work"); a.open(a.apps.forPkg(pkg("Maps"))!!.key); idle()
        val b = Robolectric.buildActivity(TestLauncher::class.java).setup().get()
        assertEquals("Work", b.apps.slots[0].folder); assertEquals(listOf(a.apps.forPkg(pkg("Maps"))!!.key), b.apps.recents)
    }
    @Test fun usageAccessFillsFramesAndClosingSticks() {
        shadowOf(app.getSystemService(AppOpsManager::class.java)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED)
        val u = shadowOf(app.getSystemService(android.app.usage.UsageStatsManager::class.java)); val now = System.currentTimeMillis()
        u.addEvent(pkg("Maps"), now - 5000, android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED); u.addEvent(pkg("Steam"), now - 3000, android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED)
        assertTrue(a.apps.syncUsage()); assertEquals(listOf(pkg("Steam"), pkg("Maps")), a.apps.recents.map { a.apps.all[it]!!.pkg })
        a.apps.closeFrame(a.apps.recents[0]); a.apps.syncUsage(); assertEquals(1, a.apps.recents.size)
    }
    @Test fun hubReadStateReplyAndGroups() {
        fill(); assertTrue(NotifStore.spark()); assertEquals(4, NotifStore.unreadCount())
        NotifStore.markSeen(); assertFalse(NotifStore.spark()); assertEquals(4, NotifStore.unreadCount())
        val m = NotifStore.visible().first { it.pkg == pkg("Messages") }
        assertEquals(3, m.messages.size); assertNull(m.messages[1].sender); assertEquals(1, m.actions.size)
        assertTrue(NotifStore.reply(a, m, "sure")); idle()
        val i = shadowOf(app as android.app.Application).broadcastIntents.last { it.action == "REPLY" }
        assertEquals("sure", RemoteInput.getResultsFromIntent(i)!!.getCharSequence("r").toString()); assertEquals(3, NotifStore.unreadCount())
        NotifStore.toggleMute(pkg("YouTube")); assertEquals(2, NotifStore.unreadCount()); NotifStore.toggleMute(pkg("YouTube"))
        val g = NotifStore.visible().first { it.pkg == pkg("Gmail") }; NotifStore.open(a, g); assertNull(NotifStore.find(g.key))
        NotifStore.clear(null); assertTrue(NotifStore.visible().all { it.ongoing })
        post("Signal", 1, 0) { setContentTitle("2 chats"); setGroup("g"); setGroupSummary(true) }; assertEquals(1, NotifStore.visible().count { it.pkg == pkg("Signal") })
        post("Signal", 2, 0) { setContentTitle("Kim"); setContentText("hey"); setGroup("g") }; assertEquals("Kim", NotifStore.visible().single { it.pkg == pkg("Signal") }.title)
    }
}

private fun View.findViewWithText(d: String): View? = ArrayList<View>().also { findViewsWithText(it, d, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION) }.firstOrNull()
