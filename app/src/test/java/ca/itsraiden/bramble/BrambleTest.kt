package ca.itsraiden.bramble

import android.app.*
import android.content.*
import android.content.pm.*
import android.graphics.*
import android.graphics.drawable.*
import android.provider.Settings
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
    private val names = listOf("Calendar", "Camera", "Browser", "Clock", "Contacts", "Discord", "Drive", "Files", "Pictures", "Gmail", "Maps", "Messages", "BRM", "Music", "Notes", "Phone", "Radio", "Play Store", "Reddit", "Settings", "Signal", "Spotify", "Steam", "Documents", "Equalizer", "Updates", "YouTube", "Voice Notes", "Calculator")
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
        NotifStore::class.java.getDeclaredField("muted").apply { isAccessible = true }.set(NotifStore, emptySet<String>())
        for (n in listOf("read", "seen", "listeners")) NotifStore::class.java.getDeclaredField(n).apply { isAccessible = true }.let { (it.get(NotifStore) as MutableCollection<*>).clear() }
        NotifStore.init(app); NotifStore.backend = backend; NotifStore.reset(emptyList())
        val c = Robolectric.buildActivity(TestLauncher::class.java).setup(); a = c.get(); a.window.decorView.background = BitmapDrawable(app.resources, wall("bramble")); idle()
    }
    private val glyphs = listOf(R.drawable.i_phone, R.drawable.i_camera, R.drawable.i_web, R.drawable.i_alarm, R.drawable.i_folder, R.drawable.i_star, R.drawable.i_send, R.drawable.i_edit, R.drawable.i_bell, R.drawable.i_info, R.drawable.i_bright, R.drawable.i_sound)
    private val shades = intArrayOf(0xFFEFB310.toInt(), 0xFF2F5FA8.toInt(), 0xFF1BA1E2.toInt(), 0xFF3C3F94.toInt(), 0xFF2E7D32.toInt(), 0xFFB3261E.toInt(), 0xFF00897B.toInt(), 0xFFEF7D00.toInt(), 0xFF455A64.toInt(), 0xFF7B2D8E.toInt())
    /** Stand-in adaptive icons, so the pictures look like a real phone. */
    private fun art(n: String): Drawable { val own = mapOf("BRM" to "messenger", "Voice Notes" to "voicenotes")[n] ?: n.lowercase()
        // Bramble's own drawings, from art/icons. Other people's apps keep a stand-in.
        javaClass.getResourceAsStream("/icons/$own.png")?.use { return AdaptiveIconDrawable(ColorDrawable(0), InsetDrawable(BitmapDrawable(app.resources, BitmapFactory.decodeStream(it)), 1 / 6f)) }
        val i = names.indexOf(n).coerceAtLeast(0)
        val g = app.getDrawable(glyphs[i % glyphs.size])!!.mutate().apply { setTint(-1) }
        val mono = InsetDrawable(app.getDrawable(glyphs[i % glyphs.size])!!.mutate(), 0.31f)
        if (android.os.Build.VERSION.SDK_INT < 33) return AdaptiveIconDrawable(ColorDrawable(shades[(i * 7) % shades.size]), InsetDrawable(g, 0.31f))
        return BitmapDrawable(app.resources, Tiles.make(AdaptiveIconDrawable(ColorDrawable(shades[(i * 7) % shades.size]), InsetDrawable(g, 0.31f), mono), 160)) }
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
        org.robolectric.shadows.ShadowTelephony.ShadowSms.setDefaultSmsPackage(pkg("Messages"))
        post("Messages", 1, 3) {
            setStyle(Notification.MessagingStyle(me).addMessage("You around tonight?", now - 400000, alex).addMessage("Off at 9", now - 300000, null as android.app.Person?).addMessage("Nice, want to hop on the server after?", now - 180000, alex))
            setContentTitle("Alex")
            addAction(Notification.Action.Builder(null as Icon?, "Reply", pi("REPLY", true)).addRemoteInput(RemoteInput.Builder("r").build()).build())
            addAction(Notification.Action.Builder(null as Icon?, "Mark as read", pi("READ")).build())
        }
        post("Gmail", 2, 25) { setCategory(Notification.CATEGORY_EMAIL); setContentTitle("GitHub"); setContentText("Your build finished"); setContentIntent(pi("OPEN")); setAutoCancel(true) }
        post("YouTube", 3, 60) { setContentTitle("New comment"); setContentText("This one actually got me") }
        post("Discord", 4, 60 * 26) { setCategory(Notification.CATEGORY_MESSAGE); setSmallIcon(R.drawable.i_hub); setColor(0xFF5865F2.toInt()); setContentTitle("#builds"); setContentText("New screenshots are up") }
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
        a.pager.go(1); shot("t2_frames"); a.quick.open(); shot("t3_quick"); a.quick.close(); idle(); a.pager.go(0); shot("t4_hub"); a.hub.findViewWithText("Accounts")?.performClick(); shot("t4_drawer"); a.hub.closeDrawer(); idle(); (find(a.hub, "More") as View).performClick(); shot("t4_menu"); a.side.close(); idle(); swipe(300f, 500f, 300f, 60f); shot("t4_scrolled"); a.hub.openItem(NotifStore.visible().first { it.pkg == pkg("Discord") }); shot("t5_plain"); a.hub.closeDetail(); idle()
        a.hub.openItem(NotifStore.visible().first { it.pkg == pkg("Messages") }); shot("t5_detail"); a.hub.closeDetail(); a.pager.go(2); idle()
        a.window.decorView.clearFocus(); a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_S)); assertTrue(a.search.isOpen); shot("t6_search")
    }

    /** What the Titan Pocket really reports: 720 x 720 at 220 dpi, which reads as a much bigger screen. */
    @Test @Config(sdk = [34], qualifiers = "w524dp-h524dp-220dpi") fun titanAtItsRealDensity() {
        assertTrue(a.square); assertEquals(360, a.resources.configuration.screenWidthDp); shot("r1_apps"); assertEquals(15, (a.pager.getChildAt(2) as ViewGroup).childCount); fill()
a.pager.go(3, false); shot("r1_apps2"); a.pager.go(2, false); a.search.open(); (a.search.findFocus() as android.widget.EditText).setText("s"); shot("r5_search"); a.search.close(); idle()
        a.quick.open(); shot("r2_quick"); a.quick.close(); idle(); a.pager.go(0); shot("r3_hub")
        val c = ContextThemeWrapper(app, R.style.Launcher).apply { applyOverrideConfiguration(app.roomier()) }
        val v = LockView(c, Look(c)); v.paper(picture()); a.setContentView(v); shot("r4_lock")
    }

    /** Typing a reply carries on when a message is sent or a new one lands. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun replyKeepsTheCursor() {
        fill(); a.pager.go(0, false); idle(); val i = NotifStore.visible().first { it.pkg == pkg("Messages") }; a.hub.openItem(i); idle()
        fun key(k: Int) { a.dispatchKeyEvent(KeyEvent(0, k)); a.dispatchKeyEvent(KeyEvent(1, k)); idle() }
        key(KeyEvent.KEYCODE_R); val box = a.hub.findFocus() as android.widget.EditText; assertTrue(box.hasFocus())
        key(KeyEvent.KEYCODE_O); assertEquals("o", box.text.toString())
        val d = HubView::class.java.getDeclaredField("detail").apply { isAccessible = true }.get(a.hub) as View
        d.javaClass.getDeclaredMethod("render").apply { isAccessible = true }.invoke(d); idle()
        assertTrue("the cursor left the reply", box.hasFocus()); key(KeyEvent.KEYCODE_W); assertEquals("ow", box.text.toString()); assertTrue(a.hub.detailOpen)
    }
    /** Letters always end up in search, wherever the home screen is. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun typingAlwaysLands() {
        fun key(k: Int) { a.dispatchKeyEvent(KeyEvent(0, k)); a.dispatchKeyEvent(KeyEvent(1, k)); idle() }
        val box = SearchView::class.java.getDeclaredField("input").apply { isAccessible = true }.get(a.search) as android.widget.EditText
        a.apps.combine(2, 1); idle(); a.folder.open(a.apps.slots[1]); idle(); key(KeyEvent.KEYCODE_M); assertTrue(a.search.isOpen); assertFalse(a.folder.isOpen); assertEquals("m", box.text.toString()); assertEquals("Folder", a.apps.slots[1].folder)
        key(KeyEvent.KEYCODE_A); assertEquals("ma", box.text.toString())
        box.isFocusable = false; box.clearFocus(); box.isFocusable = true; box.isFocusableInTouchMode = true; assertFalse(box.hasFocus()); a.onKeyDown(KeyEvent.KEYCODE_P, KeyEvent(0, KeyEvent.KEYCODE_P)); assertEquals("map", box.text.toString()); assertTrue(box.hasFocus())
        box.clearFocus(); if (!box.hasFocus()) { a.onKeyDown(KeyEvent.KEYCODE_DEL, KeyEvent(0, KeyEvent.KEYCODE_DEL)); assertEquals("ma", box.text.toString()) }
        a.search.close(); a.side.show("Menu", listOf(MenuItem(R.drawable.i_open, "Open") {})); idle(); key(KeyEvent.KEYCODE_C); assertTrue(a.search.isOpen); assertFalse(a.side.isOpen)
    }
    /** Android forgets all but five apps after six hours. Active Frames shouldn't. */
    @Test fun framesOutliveAndroidsList() {
        val all = listOf("Music", "Reddit", "Messages", "YouTube", "Gmail", "Maps", "Notes", "Signal", "Clock", "Drive")
        all.forEach { n -> a.open(a.apps.forPkg(pkg(n))!!.key); Thread.sleep(3) }; idle()
        val live = listOf("Drive", "Clock", "Clock", "Signal").mapIndexed { i, n -> Powers.Task(i + 1, pkg(n)) } + Powers.Task(9, "not.in.launcher")
        val f = a.apps.fill(live); assertEquals(listOf("Drive", "Clock", "Signal", "Notes", "Maps", "Gmail", "YouTube", "Messages"), f.map { it.app.label })
        assertEquals(listOf(1, 2, 4, null, null, null, null, null), f.map { it.task })
        a.apps.close(f[3]); assertFalse(a.apps.fill(live).any { it.app.label == "Notes" }); assertEquals(8, a.apps.fill(live).size)
    }

    /** What SystemUI sends: the app switch key, then a disconnect that must be answered. */
    @Test fun switcherAnswersSystemUi() {
        android.provider.Settings.Secure.putInt(RuntimeEnvironment.getApplication().contentResolver, "user_setup_complete", 1)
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
        a.onNewIntent(Intent(LauncherActivity.HUB)); idle(); assertFalse(a.search.isOpen); assertEquals(0, a.pager.page)
    }
    /** The Hub over another app: half pulled, open, stepped back out of. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun peekOverAnotherApp() {
        fill(); var gone = false
        val p = Peek(ContextThemeWrapper(app, R.style.Launcher), Look(app), { gone = true }, {}); val host = android.widget.FrameLayout(a).apply { setBackgroundColor(0xFF1E88A8.toInt()); addView(p) }
        a.setContentView(host); idle(); p.drag(300f); shot("p1_peek"); p.open(); idle(); shot("p2_open")
        fun back() { p.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)); p.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)); idle() }
        val hub = p.getChildAt(1) as HubView; hub.openItem(NotifStore.visible().first { it.pkg == pkg("Messages") }); idle(); assertTrue(hub.detailOpen)
        back(); assertFalse(hub.detailOpen); assertFalse(gone); back(); assertTrue(gone)
    }
    /** The Hub and what it opens follow the system, and the home screen changes over when that does. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-night-xhdpi") fun hubInTheDark() {
        fill(); idle(); assertTrue(Ui.dark); assertEquals(-0x1000000, Ui.PAPER)
        val p = Peek(ContextThemeWrapper(app, R.style.Launcher), Look(app), {}, {}); a.setContentView(android.widget.FrameLayout(a).apply { addView(p) }); idle(); p.open(); idle(); shot("n1_hub")
        (p.getChildAt(1) as HubView).openItem(NotifStore.visible().first { it.pkg == pkg("Messages") }); idle(); shot("n2_chat")
    }
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun homeChangesOverWithDarkMode() {
        assertFalse(Ui.dark); val c = android.content.res.Configuration(a.resources.configuration); a.onConfigurationChanged(c); idle(); assertFalse(shadowOf(a).let { a.isFinishing } || a.isDestroyed)
        c.uiMode = c.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv() or android.content.res.Configuration.UI_MODE_NIGHT_YES; var again = false
        runCatching { a.onConfigurationChanged(c) }; again = a.isChangingConfigurations || a.isDestroyed || shadowOf(Looper.getMainLooper()).nextScheduledTaskTime != Duration.ZERO; assertTrue(again)
    }
    /** Dragged open before its first layout, as it is over another app. */
    @Test fun quickPanelStartsHiddenWhenDragged() {
        val q = QuickPanel(ContextThemeWrapper(app, R.style.Launcher)); var closed = 0; q.onClosed = { closed++ }
        q.drag(40f); val sheet = q.getChildAt(1); assertTrue(sheet.translationY < -200f)
        a.setContentView(q); idle(); q.release(-5000f); idle(); assertEquals(1, closed)
    }

    private fun find(v: View, d: String): View? { if (v.contentDescription?.startsWith(d) == true) return v; if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), d)?.let { return it }; return null }

    /** Two pages of tiles on the Titan, as on a Classic: across turns the page, up puts it away. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun quickTilesSwitchAndTurnPages() {
        android.provider.Settings.System.putInt(app.contentResolver, "screen_brightness_mode", 1); android.provider.Settings.Global.putInt(app.contentResolver, "bluetooth_on", 1)
        a.pager.go(2, false); a.quick.open(); shot("q1_titan"); val am = app.getSystemService(android.media.AudioManager::class.java)
        find(a.quick, "Notifications, Normal, switch")!!.performClick(); assertEquals(1, am.ringerMode); find(a.quick, "Notifications, Vibrate")!!.performClick(); assertEquals(0, am.ringerMode)
        fun at(d: String) = IntArray(2).also { find(a.quick, d)!!.getLocationOnScreen(it) }
        idle(); val y = at("Wi-Fi")[1] + 20f; val b0 = at("Brightness, Auto, on")[0]; assertTrue(b0 > 716)
        swipe(600f, y, 100f, y); assertTrue(a.quick.isOpen); assertTrue(at("Brightness, Auto, on")[0] in 0..716); assertEquals(2, a.pager.page); shot("q2_second")
        find(a.quick, "Brightness, Auto, on")!!.let { b -> (b.parent as ViewGroup).getChildAt(1).performClick() }; idle(); shot("q3_brightness"); assertTrue(at("Brightness, Auto, on")[0] in 0..716)
        swipe(100f, y, 600f, y); assertTrue(at("Brightness, Auto, on")[0] > 716); swipe(300f, 420f, 300f, 60f); assertFalse(a.quick.isOpen)
    }
    /** Down over the lock screen, as on a Classic. Up puts it away, and the top edge is left to quick settings. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun bedsideClock() {
        val v = ContextThemeWrapper(app, R.style.Launcher).let { LockView(it, Look(it)) }; v.paper(picture()); a.setContentView(v); idle(50); var t = SystemClock.uptimeMillis()
        fun drag(y0: Float, y1: Float) { for (i in 0..11) { val y = y0 + (y1 - y0) * minOf(i, 10) / 10; val e = MotionEvent.obtain(t, t + i * 20, if (i == 0) 0 else if (i == 11) 1 else 2, 300f, y, 0); v.dispatchTouchEvent(e); e.recycle() }; t += 1000; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400)) }
        val b = find(v, "Bedside")!! as Bedside; drag(10f, 500f); assertFalse(b.isOpen); drag(200f, 260f); assertFalse(b.isOpen)
        drag(150f, 600f); assertTrue(b.isOpen); assertEquals(0f, b.translationY); snap(v, "n1_bedside"); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(8)); snap(v, "n2_calm")
        drag(600f, 560f); assertTrue(b.isOpen); drag(600f, 200f); assertFalse(b.isOpen); assertNull(shadowOf(app as android.app.Application).nextStartedActivity)
    }
    /** At night, on the charger, with an alarm in the morning, it comes by itself and keeps things quiet. Put away, it stays away. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun bedsideClockByItself() {
        val am = app.getSystemService(android.app.AlarmManager::class.java); val nm = app.getSystemService(NotificationManager::class.java); shadowOf(nm).setNotificationPolicyAccessGranted(true)
        fun at(h: Int) = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, 0) }.timeInMillis
        fun plug(n: Int) = app.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra("plugged", n))
        val night = at(23); plug(1); assertFalse(Night.due(app, night)); am.setAlarmClock(android.app.AlarmManager.AlarmClockInfo(night + 8 * 3600_000L, pi("A")), pi("A"))
        assertTrue(Night.due(app, night)); assertTrue(Night.due(app, night + 5 * 3600_000L)); assertFalse(Night.due(app, at(14))); assertFalse(Night.due(app, night - 24 * 3600_000L)); plug(0); assertFalse(Night.due(app, night)); plug(1)
        Night.quiet(app, true); assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, nm.currentInterruptionFilter); Night.quiet(app, false); assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE); Night.quiet(app, true); Night.quiet(app, false); assertEquals(NotificationManager.INTERRUPTION_FILTER_NONE, nm.currentInterruptionFilter); nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        val v = ContextThemeWrapper(app, R.style.Launcher).let { LockView(it, Look(it)) }; a.setContentView(v); idle(50); assertSame(v, LockView.showing); val b = find(v, "Bedside")!! as Bedside
        Robolectric.buildActivity(BedsideActivity::class.java).create(); idle(50); assertTrue(b.isOpen); assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, nm.currentInterruptionFilter)
        b.shut(true); assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
        // Whatever the time is where this runs, it comes exactly when it should.
        am.setAlarmClock(android.app.AlarmManager.AlarmClockInfo(System.currentTimeMillis() + 3600_000L, pi("A")), pi("A")); v.reset(); val want = Night.due(app); idle(7000); assertEquals(want, b.isOpen); b.shut(true); app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK)); idle(7000); assertFalse(b.isOpen)
        a.setContentView(View(a)); idle(50); assertNull(LockView.showing)
        val c = Robolectric.buildActivity(BedsideActivity::class.java).setup().get(); idle(1000); assertFalse(c.isFinishing); assertEquals(.01f, c.window.attributes.screenBrightness); (c.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as Bedside).shut(); idle(); assertTrue(c.isFinishing)
        assertEquals("Bedside clock", SettingsPages.find("bedsi").first().first)
    }
    private fun snap(v: View, n: String) { val m = Bitmap.createBitmap(716, 720, Bitmap.Config.ARGB_8888); v.draw(Canvas(m)); java.io.File("build/shots/$n.png").outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    /** Bells are counted together, messages by app. */
    @Test fun kindsLikeBlackBerrys() {
        fill(); val g = Kinds.groups(a, NotifStore.visible().filter { !it.ongoing }); assertEquals(listOf(Kind.TEXT, Kind.MAIL, Kind.BELL, Kind.CHAT), g.map { it.kind }); assertEquals(Kinds.BELLS, g[2].key)
        a.pager.go(0, false); idle(); find(a.hub, "Accounts")!!.performClick(); idle(); find(a.hub, "Notifications, 1 unread")!!.performClick(); idle(); assertEquals(listOf(pkg("YouTube")), rows().map { it.item.pkg })
    }
    /** Email and Bluesky are in the Hub whether or not there's a notification, as email was on a BlackBerry. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun mailLivesInTheHub() {
        fill(); val told = ArrayList<Pair<String, List<Long>>>(); fun set(n: String, v: Any) = HubPost::class.java.getDeclaredField(n).apply { isAccessible = true }.set(HubPost, v)
        set("app", app); HubPost.ask = { _, w, b -> synchronized(told) { told += w to b?.getLongArray("ids").orEmpty0() }; null }
        fun item(id: Long, acc: Long, from: String, text: String, min: Int, read: Boolean) = Bundle().apply { putLong("id", id); putLong("account", acc); putString("from", from); putString("text", text); putLong("time", System.currentTimeMillis() - min * 60000L); putBoolean("read", read); putBoolean("talk", id < 0) }
        fun acc(id: Long, name: String) = Bundle().apply { putLong("id", id); putString("name", name) }
        HubPost.take(Bundle().apply { putParcelableArrayList("accounts", arrayListOf(acc(1, "AOL"), acc(-1, "Bluesky"))); putParcelableArrayList("items", arrayListOf(item(11, 1, "Boston Pizza", "New schedule", 2, false), item(-5, -1, "Friend", "that looks so good!", 8, false), item(10, 1, "Aleas", "Friday?", 70, true))) })
        a.pager.go(0, false); idle(); shot("m1_hub"); assertTrue(rows().map { it.item.title }.containsAll(listOf("Boston Pizza", "Friend", "Aleas")))
        // Its notification makes the banner and the red mark, but isn't listed twice.
        NotifStore.markSeen(); assertFalse(NotifStore.spark()); val x = Notification.Builder(app, "c").setSmallIcon(R.drawable.i_bell).setContentTitle("Boston Pizza").setContentText("New schedule").build()
        NotifStore.put(HubItem.from(StatusBarNotification(HubPost.PKG, HubPost.PKG, 1, "11", 1, 1, 0, x, Process.myUserHandle(), System.currentTimeMillis()))); assertEquals(1, NotifStore.visible().count { it.title == "Boston Pizza" }); assertTrue(NotifStore.spark()); assertEquals(listOf("Boston Pizza"), NotifStore.visible().filter { it.kept != null && NotifStore.unread(it) && NotifStore.lately(it) }.map { it.title })
        find(a.hub, "Accounts")!!.performClick(); idle(); shot("m2_accounts"); find(a.hub, "AOL, 1 unread")!!.performClick(); idle(); shot("m3_aol"); assertEquals(listOf("Boston Pizza", "Aleas"), rows().map { it.item.title })
        a.hub.openItem(rows()[0].item); idle(); val i = shadowOf(a).nextStartedActivity; assertEquals("${HubPost.PKG}.OPEN", i.action); assertEquals(11L, i.getLongExtra("id", 0)); assertFalse(NotifStore.unread(rows()[0].item)); Thread.sleep(200); assertTrue(synchronized(told) { told.any { it.first == "read" && it.second == listOf(11L) } })
        HubPost.take(Bundle()); NotifStore.file(emptyList())
    }
    private fun LongArray?.orEmpty0() = this?.toList().orEmpty()
    /** As it looks over another app, with its own status bar. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun quickPanelOverAnotherApp() {
        val q = QuickPanel(ContextThemeWrapper(app, R.style.Launcher), true); q.inset(52); q.drag(40f)
        a.setContentView(android.widget.FrameLayout(a).apply { setBackgroundColor(0xFF1E88A8.toInt()); addView(q) }); idle(); q.drag(300f); idle(); shot("q4_half"); q.release(900f); idle(); shot("q5_over_app"); assertTrue(q.isOpen)
    }
    /** One finger down from the top of an app. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun appMenuOverAnotherApp() {
        val did = ArrayList<String>()
        fun menu() = AppMenu(ContextThemeWrapper(app, R.style.Launcher), pkg("Messages"), "Messages", art("Messages"), object : AppMenu.Acts { override fun own() { did += "own" }; override fun info() { did += "info" }; override fun alerts() { did += "alerts" }; override fun end() { did += "end" }; override fun gone() { did += "gone" } })
        fun put(m: AppMenu) { m.inset(52); a.setContentView(android.widget.FrameLayout(a).apply { setBackgroundColor(0xFF1E88A8.toInt()); addView(m) }); idle() }
        val m = menu(); m.drag(60f); put(m); m.drag(120f); idle(); shot("m1_half"); m.release(900f); idle(); shot("m2_menu")
        find(m, "Menu")!!.performClick(); idle(); assertEquals(listOf("gone", "own"), did)
        did.clear(); menu().let { put(it); it.open(); idle(); find(it, "Close app")!!.performClick(); idle() }; assertEquals(listOf("gone", "end"), did)
        did.clear(); menu().let { put(it); it.drag(60f); it.release(0f); idle() }; assertEquals(listOf("gone"), did)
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
    private fun paperTest(n: String) {
        val c = Robolectric.buildActivity(WallpaperActivity::class.java, Intent(Intent.ACTION_SET_WALLPAPER)).setup().get(); c.page.edges(40, 0); idle(); val wm = app.getSystemService(android.app.WallpaperManager::class.java)
        fun snap(s: String) { idle(); val v = c.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("build/shots/${n}_$s.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        fun tap(t: String) { val o = ArrayList<View>(); c.page.findViewsWithText(o, t, View.FIND_VIEWS_WITH_TEXT); (o.firstOrNull() ?: find(c.page, t)!!).performClick(); idle() }
        snap("1"); tap("Select Lock screen"); snap("2"); assertNotNull(find(c.page, "Your pictures"))
        val f = File(app.cacheDir, "w.jpg"); f.outputStream().use { wall("lighthouse").compress(Bitmap.CompressFormat.JPEG, 90, it) }
        assertTrue(c.page.crop(android.net.Uri.fromFile(f), WallpaperPage.LOCK)); snap("3")
        find(c.page, "Done")!!.performClick(); repeat(40) { if (c.page.busy) { Thread.sleep(50); idle(10) } }; assertFalse(c.page.busy); snap("4")
        assertTrue(wm.getWallpaperId(WallpaperPage.LOCK) >= 0); assertFalse(c.isFinishing); assertFalse(c.page.back())
        assertFalse(c.page.crop(android.net.Uri.parse("file:///nope.jpg"), WallpaperPage.HOME))
    }
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun wallpaperPage() = paperTest("w")
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-night-xhdpi") fun wallpaperPageInTheDark() = paperTest("wn")
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun cropAlwaysCovers() {
        val b = Bitmap.createBitmap(300, 900, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }; var out: Bitmap? = null; val c = Crop(a, b, {}, { out = it }); a.setContentView(c); idle()
        fun drag(x: Float, y: Float) { val t = SystemClock.uptimeMillis(); for ((i, e) in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP).withIndex()) c.onTouchEvent(MotionEvent.obtain(t, t + i * 20, e, 300f + x * minOf(i, 2), 200f + y * minOf(i, 2), 0)) }
        for ((x, y) in listOf(900f to 900f, -900f to -2000f)) { drag(x, y); val r = c.result(); for (q in listOf(0 to 0, r.width - 1 to 0, 0 to r.height - 1, r.width - 1 to r.height - 1)) assertEquals(Color.RED, r.getPixel(q.first, q.second)) }
        find(c, "Rotate")!!.performClick(); find(c, "Done")!!.performClick(); assertEquals(Color.RED, out!!.getPixel(0, 0)); assertEquals(c.width, out!!.width)
    }
    private fun wall(n: String): Bitmap = javaClass.getResourceAsStream("/$n.jpg")!!.use { BitmapFactory.decodeStream(it) }
    private fun picture() = wall("bramble")
    @Test @Config(sdk = [34], qualifiers = "w524dp-h524dp-220dpi") fun wallpapers() {
        val d = BitmapDrawable(app.resources, wall("first_light")); val b = filling(d, 716, 720)!!; assertEquals(716, b.width); assertEquals(720, b.height); for (p in listOf(0 to 0, 715 to 0, 0 to 719, 715 to 719)) assertEquals(255, Color.alpha(b.getPixel(p.first, p.second)))
        assertNull(filling(ColorDrawable(0), 716, 720)); assertEquals("Wallpaper", SettingsPages.find("wallp").first().first); assertEquals("Wallpaper", SettingsPages.find("backg").first().first)
        for (n in listOf("bramble", "close_up", "under_leaf", "first_light", "night_hedge", "after_rain", "lighthouse", "blue_ribbon", "ember", "facets", "first_snow", "slate")) { a.window.decorView.background = BitmapDrawable(app.resources, wall(n)); idle(); val v = a.window.decorView; val p = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(p)); File("build/shots/wall_$n.png").outputStream().use { p.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    /** How the PIN and pattern screens are meant to look, over the lock screen's own picture. */
    @Test @Config(sdk = [34], qualifiers = "w524dp-h524dp-220dpi") fun codeScreens() {
        val c = ContextThemeWrapper(app, R.style.Launcher).apply { applyOverrideConfiguration(app.roomier()) }
        fun page(n: String, title: String, said: String, bad: Boolean, pad: Boolean, middle: (android.widget.FrameLayout) -> Unit) {
            val f = android.widget.FrameLayout(c); f.background = LayerDrawable(arrayOf(BitmapDrawable(app.resources, filling(BitmapDrawable(app.resources, picture()), 720, 720)), ColorDrawable(0xA6000000.toInt())))
            f.addView(StatusStrip(c), fl(MATCH, f.dp(c.stripDp)))
            f.addView(c.label(title, 24f, -1, Ui.light).apply { gravity = Gravity.CENTER }, fl(MATCH, WRAP).apply { topMargin = f.dp(if (pad) 72 else 30) }); middle(f)
            f.addView(c.label(said, 14f, if (bad) 0xFFFF8A80.toInt() else 0xFFD0D0D0.toInt()).apply { gravity = Gravity.CENTER }, fl(MATCH, WRAP).apply { topMargin = f.dp(if (pad) 106 else 64) })
            fun foot(t: String, i: Int, g: Int) = f.addView(row(c).apply { setPadding(dp(14), 0, dp(14), 0); addView(android.widget.ImageView(c).apply { setImageResource(i); imageTintList = android.content.res.ColorStateList.valueOf(-1) }, lp(dp(18), dp(18))); addView(c.label(t, 14f, -1).apply { setPadding(dp(8), 0, 0, 0) }) }, fl(WRAP, f.dp(44), Gravity.BOTTOM or g))
            foot("Emergency call", R.drawable.i_phone, Gravity.START); if (pad) foot("Number pad", R.drawable.i_keypad, Gravity.END)
            a.setContentView(f); shot(n)
        }
        fun field(k: Int, bad: Boolean = false) = { f: android.widget.FrameLayout -> f.addView(CodeField(c).apply { count = k; wrong = bad }, fl(f.dp(220), f.dp(44), Gravity.CENTER_HORIZONTAL).apply { topMargin = f.dp(140) }) }
        page("code_pin0", "Enter PIN", "Type the numbers on your keyboard", false, true, field(0)); page("code_pin1", "Enter PIN", "", false, true, field(4)); page("code_pin2", "Enter PIN", "Wrong PIN. Try again.", true, true, field(0, true))
        fun dots(path: List<Int>, bad: Boolean) = { f: android.widget.FrameLayout -> f.addView(object : View(c) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(k: Canvas) {
                val d = resources.displayMetrics.density; val s = width / 3f; val x = { i: Int -> s * (i % 3 + .5f) }; val y = { i: Int -> s * (i / 3 + .5f) }; val on = if (bad) Ui.SPARK else Ui.ACCENT; val r = 15 * d
                p.color = on; p.strokeWidth = 4 * d; p.style = Paint.Style.STROKE
                for ((m, n) in path.zipWithNext()) { val dx = x(n) - x(m); val dy = y(n) - y(m); val l = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat(); k.drawLine(x(m) + dx * r / l, y(m) + dy * r / l, x(n) - dx * r / l, y(n) - dy * r / l, p) }
                for (i in 0..8) { if (i in path) { p.style = Paint.Style.STROKE; p.strokeWidth = 3 * d; p.color = on; k.drawCircle(x(i), y(i), r, p) }; p.style = Paint.Style.FILL; p.color = -1; k.drawCircle(x(i), y(i), 5 * d, p) }
            } }, fl(f.dp(222), f.dp(222), Gravity.CENTER_HORIZONTAL).apply { topMargin = f.dp(88) }) }
        fun knock(taps: Int, lit: Int, bad: Boolean = false) = { f: android.widget.FrameLayout -> f.addView(object : View(c) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(k: Canvas) {
                val d = resources.displayMetrics.density; val w = width.toFloat(); val top = 26 * d; val h = height - top; val on = if (bad) Ui.SPARK else Ui.ACCENT
                p.color = -1; for (i in 0 until taps) k.drawCircle(w / 2 + (i - (taps - 1) / 2f) * 16 * d, 8 * d, 4 * d, p)
                p.color = 0x59000000; k.drawRoundRect(0f, top, w, top + h, 2 * d, 2 * d, p)
                if (lit >= 0) { val x = w / 2 * (lit % 2); val y = top + h / 2 * (lit / 2); p.color = 0xB3087099.toInt(); k.drawRect(x, y, x + w / 2, y + h / 2, p); p.style = Paint.Style.STROKE; p.strokeWidth = 3 * d; p.color = on; k.drawCircle(x + w / 4, y + h / 4, 20 * d, p) }
                p.style = Paint.Style.STROKE; p.strokeWidth = d; p.color = if (bad) on else 0x99FFFFFF.toInt(); k.drawRoundRect(d / 2, top + d / 2, w - d / 2, top + h - d / 2, 2 * d, 2 * d, p); k.drawLine(w / 2, top, w / 2, top + h, p); k.drawLine(0f, top + h / 2, w, top + h / 2, p)
            } }, fl(f.dp(196), f.dp(222), Gravity.CENTER_HORIZONTAL).apply { topMargin = f.dp(88) }) }
        page("code_kn0", "Knock to unlock", "", false, false, knock(0, -1)); page("code_kn1", "Knock to unlock", "", false, false, knock(3, 1))
        for (moved in listOf(false, true)) { val f = android.widget.FrameLayout(c); f.background = LayerDrawable(arrayOf(BitmapDrawable(app.resources, filling(BitmapDrawable(app.resources, wall("lighthouse")), 720, 720)), ColorDrawable(0x33000000)))
            f.addView(object : View(c) { override fun onDraw(k: Canvas) {
                val d = resources.displayMetrics.density; val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; textAlign = Paint.Align.CENTER; typeface = Ui.medium; textSize = 19 * d; setShadowLayer(3 * d, 0f, d, 0xCC000000.toInt()) }; val r = java.util.Random(7); val ox = if (moved) 17 * d else 0f; val oy = if (moved) -13 * d else 0f
                for (y in -1..9) for (x in -1..8) k.drawText("${r.nextInt(10)}", (22 + x * 45) * d + ox, (48 + y * 40) * d + oy, p)
            } }, fl(MATCH, MATCH)); a.setContentView(f); shot(if (moved) "code_pp1" else "code_pp0") }
        page("code_pat0", "Draw your pattern", "", false, false, dots(emptyList(), false)); page("code_pat1", "Draw your pattern", "", false, false, dots(listOf(0, 1, 4, 7, 8), false)); page("code_pat2", "Draw your pattern", "Wrong pattern. Try again.", true, false, dots(listOf(0, 1, 4, 5), true))
    }
    /** Inside SystemUI: there when the phone is locked, only a picture behind the PIN, and gone without a trace once it's open. */
    @Test @Config(sdk = [34], qualifiers = "w524dp-h524dp-220dpi") fun lockSheet() {
        var glow = 0f; val h = LockHost(app) { glow = it }; val f = android.widget.FrameLayout(a); val under = View(a); f.addView(under, fl(MATCH, MATCH)); f.addView(h.view, fl(MATCH, MATCH)); a.setContentView(f); fill(); idle()
        assertEquals(View.GONE, h.view.visibility); assertFalse(h.taking)
        h.follow(true, false, false, false); idle(); assertTrue(h.taking); assertNotNull(find(h.view, "Messages")); h.view.paper(picture()); shot("sheet_lock")
        h.follow(true, false, true, false); idle(); assertFalse(h.taking); assertTrue(h.view.isShown); shot("sheet_pin")
        h.follow(true, false, false, false); idle(); assertTrue(h.taking)
        h.view.bedtime(); idle(); assertEquals(.01f, glow); h.follow(true, false, true, false); idle(); assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, glow)
        h.follow(true, false, false, true); assertFalse(h.taking); h.follow(true, false, false, false); assertTrue(h.taking)
        h.follow(true, true, false, false); assertFalse(h.taking); idle(); assertEquals(View.GONE, h.view.visibility)
        h.follow(true, false, false, false); assertTrue(h.taking); assertEquals(1f, h.view.alpha); h.follow(false, false, false, false); assertEquals(View.GONE, h.view.visibility); h.screenOff()
    }
    /** Four squares, 1 to 4, read like a page. */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h360dp-xhdpi") fun knockCode() {
        val got = ArrayList<String>(); var ticks = false; val v = KnockPad(a); v.on = object : KnockPad.On { override fun knock(number: Int) { got += "$number"; v.count++ }; override fun delete() { got += "x"; v.count-- }; override fun done() { got += "ok" }; override fun needsDone() = ticks }
        val f = android.widget.FrameLayout(a); f.background = BitmapDrawable(app.resources, picture()); f.addView(v, fl(MATCH, MATCH).apply { topMargin = 130 }); a.setContentView(f); idle()
        fun tap(x: Float, y: Float) { val t = SystemClock.uptimeMillis(); for (e in 0..1) { val m = MotionEvent.obtain(t, t + e, e, x, y, 0); v.dispatchTouchEvent(m); m.recycle() } }
        val w = v.width / 2f; val top = v.dp(36); val side = minOf(v.height - top, v.dp(210)); val m = top + side / 2f
        tap(w - 60, m - 60); tap(w + 60, m - 60); tap(w - 60, m + 60); tap(w + 60, m + 60); assertEquals(listOf("1", "2", "3", "4"), got); val b = Bitmap.createBitmap(f.width, f.height, Bitmap.Config.ARGB_8888); f.draw(Canvas(b)); File("build/shots/knock_pad.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        tap(w - side / 2f + 20, 20f); assertEquals("x", got.last()); tap(w + side / 2f - 20, 20f); assertEquals("x", got.last()); ticks = true; tap(w + side / 2f - 20, 20f); assertEquals("ok", got.last()); shot("knock_tick")
        v.isEnabled = false; tap(w - 60, m - 60); assertEquals("ok", got.last()); v.count = 0; v.wrong = true; assertTrue(v.wrong); v.count = 1; assertFalse(v.wrong)
        assertEquals("Knock to unlock", app.getString(Knock.word("keyguard_enter_pin"))); assertEquals(0, Knock.word("kg_sim_pin_instructions"))
    }
    /** The letters with numbers on them. */
    @Test fun typedBeforeThePin() {
        val k = { c: Int -> KeyEvent(KeyEvent.ACTION_DOWN, c) }; assertEquals(7, Codes.digit(k(KeyEvent.KEYCODE_7))); assertEquals(3, Codes.digit(k(KeyEvent.KEYCODE_NUMPAD_3))); assertEquals(-1, Codes.digit(k(KeyEvent.KEYCODE_ENTER))); assertFalse(Codes.wants(k(KeyEvent.KEYCODE_VOLUME_UP))); assertTrue(Codes.wants(k(KeyEvent.KEYCODE_W)))
        val got = ArrayList<Int>(); val me = Any(); val t = SystemClock.uptimeMillis(); val at = { c: Int -> KeyEvent(t, t, 0, c, 0) }
        Codes.hold(at(KeyEvent.KEYCODE_1), false); Codes.hold(at(KeyEvent.KEYCODE_2), true); Codes.listen(me) { got += it.keyCode; true }; assertEquals(listOf(KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2), got)
        Codes.hold(at(KeyEvent.KEYCODE_3), true); assertEquals(3, got.size); Codes.hold(at(KeyEvent.KEYCODE_4), false); assertEquals(3, got.size); Codes.forget(Any()); Codes.listen(me) { got += it.keyCode; true }; assertEquals(4, got.size)
        Codes.hold(at(KeyEvent.KEYCODE_5), false); Codes.forget(me); Codes.listen(me) { got += it.keyCode; true }; assertEquals(4, got.size); Codes.hold(at(KeyEvent.KEYCODE_6), false); idle(4000); Codes.listen(me) { got += it.keyCode; true }; assertEquals(4, got.size); Codes.forget(me)
    }
    /** The same spots give the same code from any hand that's close, on any size of screen, and never from one that isn't. */
    @Test fun pictureCode() {
        val r = java.util.Random(5); val cell = 1f / 9; var other = 0
        repeat(4000) { val x = r.nextFloat(); val y = r.nextFloat() / 1.2f; val n = r.nextInt(10); val sx = Picture.start(x); val sy = Picture.start(y); assertTrue(sx in 0f..cell && sy in 0f..cell); val want = Picture.part(n, x, y, sx, sy); assertEquals(3, want.length); assertTrue(want.all(Char::isDigit))
            fun near() = (r.nextFloat() - .5f) * cell * .98f
            assertEquals(want, Picture.part(n, (x + near()).coerceIn(0f, 1f), (y + near()).coerceIn(0f, 1 / 1.2f), sx, sy))
            if (x + cell * .6f <= 1) assertNotEquals(want, Picture.part(n, x + cell * .6f, y, sx, sy)); if (y - cell * .6f >= 0) assertNotEquals(want, Picture.part(n, x, y - cell * .6f, sx, sy)); if (Picture.part((n + 1) % 10, x, y, sx, sy) != want) other++ }
        assertEquals(4000, other)
        val f = floatArrayOf(.01f, .1f, 0f, .05f); assertArrayEquals(f, Picture.starts(Picture.text(f)), 0f); assertNull(Picture.starts("")); assertNull(Picture.starts(null)); assertNull(Picture.starts("1,2,3")); assertNull(Picture.starts("5,0,0,0"))
    }
    private fun padField(p: PicturePad, n: String) = PicturePad::class.java.getDeclaredField(n).apply { isAccessible = true }.get(p)
    /** Finds a number on the pad and drags it so that it ends at x, y. */
    private fun dragNumber(p: PicturePad, value: Int, x: Float, y: Float) {
        val w = p.width.toFloat(); val n = (padField(p, "grid") as List<*>).map { g -> fun get(f: String) = g!!.javaClass.getDeclaredField(f).apply { isAccessible = true }.get(g)
            Triple(get("value") as Int, get("x") as Float, get("y") as Float) }.filter { it.first == value && it.second in .02f..0.98f && it.third in .02f..0.8f }.maxByOrNull { Math.hypot((it.second - x).toDouble(), (it.third - y).toDouble()) }!!
        val t = SystemClock.uptimeMillis(); val off = .012f
        for ((i, e) in listOf(0, 2, 2, 1).withIndex()) { val k = minOf(i, 2) / 2f; val m = MotionEvent.obtain(t, t + i * 20, e, (n.second + off + (x - n.second) * k) * w, (n.third + (y - n.third) * k) * w, 0); p.dispatchTouchEvent(m); m.recycle() }
    }
    private fun pads(v: View): PicturePad? { if (v is PicturePad) return v; if (v is ViewGroup) for (i in 0 until v.childCount) pads(v.getChildAt(i))?.let { return it }; return null }
    /** Choosing one, getting it wrong, then opening with it on a pad of another size. */
    @Test @Config(sdk = [34], qualifiers = "w524dp-h524dp-220dpi") fun picturePassword() {
        val c = Codes.room(app, R.style.Launcher); var code = ""; var starts = ""; var jpg = ByteArray(0); var others = 0
        val page = PicturePage(c, false); page.on = object : PicturePage.On { override fun cancel() {}; override fun done(c: String, s: String, j: ByteArray) { code = c; starts = s; jpg = j }; override fun other() { others++ } }
        a.setContentView(page); idle(); shot("pic_choose"); page.findViewsWithText(ArrayList<View>().also { l -> page.findViewsWithText(l, "My photos", View.FIND_VIEWS_WITH_TEXT); l[0].performClick() }, "x", View.FIND_VIEWS_WITH_TEXT); assertEquals(1, others)
        fun says(t: String) { val l = ArrayList<View>(); page.findViewsWithText(l, t, View.FIND_VIEWS_WITH_TEXT); assertTrue(t, l.isNotEmpty()) }
        var p = pads(page)!!; dragNumber(p, 4, .72f, .41f); idle(); says("second number"); assertEquals(1, p.done); dragNumber(p, 4, .73f, .4f); says("different number"); assertEquals(1, p.done); dragNumber(p, 7, .2f, .6f); idle(); says("Do both again"); shot("pic_again")
        dragNumber(p, 4, .72f, .41f); dragNumber(p, 7, .5f, .6f); says("wasn't the same"); assertEquals("", code)
        dragNumber(p, 4, .75f, .38f); dragNumber(p, 7, .22f, .63f); idle(); says("backup code"); shot("pic_backup"); val l = ArrayList<View>(); page.findViewsWithText(l, "written it down", View.FIND_VIEWS_WITH_TEXT); l[0].performClick()
        assertEquals(6, code.length); assertTrue(code[0] == '4' && code[3] == '7'); assertTrue(jpg.size in 10_000..350_000); val back = BitmapFactory.decodeByteArray(jpg, 0, jpg.size); assertEquals(720, back.width); assertEquals(600, back.height)
        val got = ArrayList<String>(); p = PicturePad(c); p.picture = back; p.starts = Picture.starts(starts); p.on = object : PicturePad.On { override fun code(code: String) { got += code }; override fun step(done: Int) {} }
        a.setContentView(android.widget.FrameLayout(a).apply { addView(p, fl(300, 400)) }); idle(); assertEquals(300, p.width); assertEquals(250, p.height)
        repeat(25) { dragNumber(p, 4, .72f + .04f * (it % 3 - 1), .41f + .04f * (it % 2)); dragNumber(p, 7, .2f - .03f * (it % 2), .6f + .03f * (it % 3 - 1)) }; assertEquals(List(25) { code }, got); got.clear()
        dragNumber(p, 7, .2f, .6f); dragNumber(p, 4, .72f, .41f); dragNumber(p, 4, .72f, .41f); dragNumber(p, 8, .2f, .6f); dragNumber(p, 4, .72f, .41f); dragNumber(p, 7, .34f, .6f); assertEquals(3, got.size); assertFalse(code in got)
        val t = SystemClock.uptimeMillis(); for (e in 0..1) p.dispatchTouchEvent(MotionEvent.obtain(t, t + e, e, 100f, 100f, 0)); assertEquals(0, p.done)
        val ask = PicturePage(c, true); ask.ask(back, Picture.starts(starts)!!); a.setContentView(ask); shot("pic_ask")
    }
    /** The number is off, beside the battery or in it, and changes as soon as the setting does. */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h360dp-320dpi") fun batteryNumbers() {
        val was = arrayOf("0"); val p = object : android.content.ContentProvider() { override fun onCreate() = true; override fun getType(u: android.net.Uri) = null; override fun insert(u: android.net.Uri, v: android.content.ContentValues?) = null; override fun delete(u: android.net.Uri, s: String?, a: Array<String>?) = 0; override fun update(u: android.net.Uri, v: android.content.ContentValues?, s: String?, a: Array<String>?) = 0
            override fun query(u: android.net.Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): android.database.Cursor { assertEquals("status_bar_show_battery_percent", u.lastPathSegment); return android.database.MatrixCursor(arrayOf("value")).apply { if (was[0].isNotEmpty()) addRow(arrayOf(was[0])) } } }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("lineagesettings", p); Ui.init(app)
        val strips = List(3) { StatusStrip(a) }; a.setContentView(col(a).apply { setBackgroundColor(0xFF20303A.toInt()); strips.forEach { addView(it, lp(MATCH, 68)) } }); idle()
        for ((i, l) in listOf(100, 62, 9).withIndex()) strips[i].let { s -> StatusStrip::class.java.getDeclaredField("level").apply { isAccessible = true }.setInt(s, l) }
        for ((m, n) in listOf("" to "none", "0" to "off", "2" to "outside", "1" to "inside", "9" to "odd")) { was[0] = m; app.contentResolver.notifyChange(BatteryMark.AT, null); idle(); assertTrue(strips.all { it.says == (m == "1" || m == "2") }); shot("bat_$n") }
    }
    /** Three stops in a row and BrambleOS's parts stay out of it, once. A minute of calm and they're back. */
    @Test fun stepsAside() {
        Care.forget(); app.getSharedPreferences("bramble_care", 0).edit().clear().commit()
        repeat(3) { assertTrue(Care.safe(app)); assertTrue(Care.safe(app)); Care.forget() }; assertFalse(Care.safe(app)); assertFalse(Care.safe(app))
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(61)); Care.forget(); assertTrue(Care.safe(app)); Care.forget()
    }
    private fun lockShots(n: String) {
        fill(); post("Signal", 8, 2) { setCategory(Notification.CATEGORY_MESSAGE); setSmallIcon(R.drawable.i_leaf); setContentTitle("Bank"); setContentText("Your code is 123456"); setVisibility(Notification.VISIBILITY_PRIVATE) }; post("Steam", 12, 2) { setContentTitle("Secret"); setVisibility(Notification.VISIBILITY_SECRET) }
        val ms = android.media.session.MediaSession(app, "m").apply { setMetadata(android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Night Drive").putString("android.media.metadata.ARTIST", "The Band").build()) }
        val v = ContextThemeWrapper(app, R.style.Launcher).let { LockView(it, Look(it)) }; v.paper(picture()); a.setContentView(v); shot("${n}_lock")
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
        val S = Lock.SHOWING; val C = Lock.COVERED; val B = Lock.BOUNCER; val on = ArrayList<LockView>(); var alpha = 1f; val km = shadowOf(app.getSystemService(KeyguardManager::class.java))
        val l = Lock(ContextThemeWrapper(app, R.style.Launcher), { on += it; a.setContentView(it) }, { on -= it }, { _, x -> alpha = x }); l.start(); idle()
        fun up() { val v = on.single(); val w = v.width / 2f; val h = v.height * .9f; t0 = SystemClock.uptimeMillis()
            fun t(act: Int, y: Float, n: Long) { val e = MotionEvent.obtain(t0, t0 + n, act, w, y, 0); v.dispatchTouchEvent(e); e.recycle() }
            t(0, h, 0); for (i in 1..10) t(2, h - v.height * .05f * i, i * 16L); t(1, h - v.height * .5f, 170); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) }
        km.setKeyguardLocked(true); l.state(S); assertEquals(1, on.size); idle()
        // A call or the camera covers the lock, then goes.
        l.state(C); assertEquals(0, on.size); l.state(S); assertEquals(1, on.size); idle(); while (shadowOf(app).nextStartedActivity != null) Unit
        // Up asks Android to unlock. No blink until its PIN screen is there, and back if that's called off.
        up(); assertEquals(UnlockActivity::class.java.name, shadowOf(app).nextStartedActivity.component!!.className)
        l.state(C); assertEquals(1, on.size); val first = on.single()
        // It stays in front while Android's PIN screen fades in, letting touches through, then goes out of sight without being thrown away.
        l.state(S or B); assertEquals(1, on.size); assertTrue(alpha in .99f..<1f); idle(350); assertTrue(alpha > .99f); idle(300); assertEquals(0f, alpha); idle(5000); assertSame(first, on.single())
        // Called off: the same one is back at once, with nothing in between.
        l.state(S); assertEquals(1f, alpha); assertSame(first, on.single()); idle()
        // Called off before it had even gone.
        up(); l.state(S or B); idle(200); l.state(S); assertEquals(1f, alpha); idle(1500); assertEquals(1f, alpha); assertEquals(1, on.size)
        // And tried again straight after: one fade, at its own pace.
        up(); l.state(S or B); idle(100); l.state(S); l.state(S or B); idle(380); assertTrue(alpha > .99f); idle(300); assertEquals(0f, alpha); l.state(S); idle()
        // Unlocked.
        up(); l.state(S or B); idle(1000); l.state(0); assertEquals(0, on.size)
        // Unlocked without a PIN, or by a finger: it fades away over the app.
        l.state(S); alpha = 1f; assertEquals(1, on.size); l.state(Lock.LEAVING or S); assertEquals(1, on.size); l.state(0); idle(400); assertEquals(0, on.size)
        // The screen going off while it's leaving brings it straight back, locked.
        l.state(S); alpha = 1f; idle(); up(); l.state(S or B); idle(1000); assertEquals(0f, alpha); l.screenOff(); l.state(S); assertEquals(1f, alpha); assertEquals(1, on.size); l.state(0); idle(400); assertEquals(0, on.size)
        // A call doesn't wait for a fade.
        l.state(S); l.state(C); assertEquals(0, on.size)
        // An unlock that goes nowhere leaves Android's lock screen usable, until next time.
        l.state(S); idle(); up(); assertEquals(1, on.size); idle(3000); assertEquals(0, on.size); l.state(S); assertEquals(0, on.size); l.screenOff(); assertEquals(1, on.size)
        l.stop(); assertEquals(0, on.size)
    }
    /** In the system, an unlock is asked for without putting anything in front of the lock screen. */
    @Test fun unlockWithoutCoveringTheLock() {
        val km = shadowOf(app.getSystemService(KeyguardManager::class.java)); km.setKeyguardLocked(true); while (shadowOf(app).nextStartedActivity != null) Unit
        val was = Unlock.direct; var answer: ((Boolean) -> Unit)? = null; var ran = 0
        try {
            Unlock.direct = { _, t -> answer = t; true }
            Unlock.run(app) { ran++ }; assertNull("nothing may cover the PIN screen", shadowOf(app).nextStartedActivity); answer!!(false); assertEquals(0, ran); answer!!(true); assertEquals("called off is called off", 0, ran)
            Unlock.run(app) { ran++ }; answer!!(true); assertEquals(1, ran)
            Unlock.direct = { _, _ -> false }; Unlock.run(app) { ran++ }; assertEquals(UnlockActivity::class.java.name, shadowOf(app).nextStartedActivity.component!!.className)
        } finally { Unlock.direct = was; Unlock.done(false) }
        // SystemUI's three answers, as they arrive.
        for ((code, want) in listOf(UnlockAnswer.ERROR to false, UnlockAnswer.SUCCEEDED to true, UnlockAnswer.CANCELLED to false)) {
            var got: Boolean? = null; val b = UnlockAnswer { got = it }; val d = android.os.Parcel.obtain(); d.writeInterfaceToken(UnlockAnswer.FACE); d.setDataPosition(0); assertTrue(b.transact(code, d, null, android.os.IBinder.FLAG_ONEWAY)); idle(); assertEquals(want, got); d.recycle()
        }
        // The names it reaches for are really in Android, in this order.
        val face = Class.forName(UnlockAnswer.FACE); Class.forName("android.view.IWindowManager").getMethod("dismissKeyguard", face, CharSequence::class.java)
        val stub = Class.forName(UnlockAnswer.FACE + "\$Stub"); fun n(m: String) = stub.getDeclaredField("TRANSACTION_$m").apply { isAccessible = true }.getInt(null)
        assertEquals(listOf(UnlockAnswer.ERROR, UnlockAnswer.SUCCEEDED, UnlockAnswer.CANCELLED), listOf(n("onDismissError"), n("onDismissSucceeded"), n("onDismissCancelled")))
        // And the request itself goes out with our answer attached.
        assertFalse(Powers.dismissKeyguard(app) {}); shadowOf(app as android.app.Application).grantPermissions("android.permission.CONTROL_KEYGUARD"); assertTrue(Powers.dismissKeyguard(app) {})
    }
    private fun words(v: View, t: String): View? { val o = ArrayList<View>(); v.findViewsWithText(o, t, View.FIND_VIEWS_WITH_TEXT); return o.firstOrNull() }
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun volumePopupLikeTheQ10() {
        val cover = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).also { GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFFE0448A.toInt(), 0xFF5B2A86.toInt(), 0xFF16213E.toInt())).apply { setBounds(0, 0, 200, 200); draw(Canvas(it)) } }
        val ms = android.media.session.MediaSession(app, "m")
        post("Music", 13, 0, true) { setContentTitle("Night Drive"); setContentText("The Band"); setStyle(Notification.MediaStyle().setMediaSession(ms.sessionToken)) }
        val audio = app.getSystemService(android.media.AudioManager::class.java); audio.setStreamVolume(3, 7, 0); var gone = 0
        val v = VolumeView(ContextThemeWrapper(app, R.style.Launcher), AppSounds(app)) { gone++ }
        a.setContentView(android.widget.FrameLayout(a).apply { background = android.graphics.drawable.BitmapDrawable(resources, picture()); addView(v, android.widget.FrameLayout.LayoutParams(630, -2, android.view.Gravity.CENTER)) })
        v.show(3); (words(v, "Night Drive")!!.parent.parent as ViewGroup).getChildAt(0).let { it as android.widget.ImageView; it.setImageBitmap(cover); it.clearColorFilter(); it.setPadding(0, 0, 0, 0) }; shot("v1_media")
        assertNotNull(words(v, "Media Volume")); v.show(2); assertNotNull(words(v, "Ringtone Volume")); shot("v2_ring"); idle(1500); assertEquals(0, gone); idle(2500); assertEquals(1, gone)
    }
    /** SystemUI's own popup: it opens a window, follows the volume, and goes away again. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun volumePopupInSystemUi() {
        var now = 5; val set = ArrayList<Int>(); val seen = ArrayList<Boolean>()
        val p = VolumePopup(app, 2020, object : Sounds { override fun of(stream: Int) = Loud(now, 0, 15, 2, if (stream > 99) "Living room TV" else null); override fun set(stream: Int, v: Int) { set += v }; override fun playing(): Playing? = null }) { seen += it }
        p.show(3); idle(100); assertTrue(p.showing); assertEquals(listOf(true), seen)
        val v = VolumePopup::class.java.getDeclaredField("view").apply { isAccessible = true }.get(p) as View
        assertTrue(v.contentDescription.endsWith(", 5")); now = 6; p.update(); assertTrue(v.contentDescription.endsWith(", 6"))
        p.show(100); assertNotNull(words(v, "Living room TV")); idle(4000); assertFalse(p.showing); assertEquals(listOf(true, false), seen)
        p.show(3); p.hide(); p.hide(); assertEquals(listOf(true, false, true, false), seen)
    }
    /** Once SystemUI has them, the launcher has to keep its hands off. */
    @Test fun launcherLeavesWhatSystemUiHas() {
        assertFalse(Powers.inSystemUi(app, "top"))
        shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply { packageName = "com.android.systemui"; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.android.systemui"; metaData = android.os.Bundle().apply { putString("ca.itsraiden.bramble.parts", "top volume") } } })
        assertTrue(Powers.inSystemUi(app, "top")); assertTrue(Powers.inSystemUi(app, "volume")); assertFalse(Powers.inSystemUi(app, "lock"))
    }
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun quickSettingsInSystemUi() {
        Settings.Secure.putInt(app.contentResolver, "user_setup_complete", 1)
        val t = SystemEdge(app); t.start(); val f = part<Pulls>(t, "pulls")!!
        t.openQuick(); idle(); assertTrue(f.up); t.toggleQuick(); idle(); assertFalse(f.up); t.toggleQuick(); idle(); assertTrue(f.up)
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF)); idle(); assertFalse(f.up)
    }
    @Suppress("UNCHECKED_CAST") private fun <T> part(o: Any, n: String) = o.javaClass.getDeclaredField(n).apply { isAccessible = true }.get(o) as T?
    /** Something other than the home screen in front, or the home screen. */
    private fun front(p: String) = shadowOf(app.getSystemService(android.app.ActivityManager::class.java)).setTasks(listOf(android.app.ActivityManager.RunningTaskInfo().apply { topActivity = ComponentName(p, "$p.Main"); baseActivity = topActivity }))
    /** SystemUI's own Hub: what was already there is quiet, new ones get a banner, and Android's request for its shade opens it. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun hubInSystemUi() {
        Settings.Secure.putInt(app.contentResolver, "user_setup_complete", 1); NotifStore.reset(emptyList()); front("com.android.chrome")
        val t = SystemEdge(app); t.start(); val alex = android.app.Person.Builder().setName("Alex").build()
        val old = post("Gmail", 2, 25) { setContentTitle("GitHub"); setContentText("Your build finished") }; NotifStore.reset(emptyList())
        t.connect(backend, listOf(old), null); idle(); assertTrue(SystemEdge.hasHub); assertNull(part<Banner>(t, "banner")); assertEquals(1, NotifStore.visible().size)
        val s = post("Messages", 1, 0) { setStyle(Notification.MessagingStyle(alex).addMessage("hey", System.currentTimeMillis(), alex)) }; val i = NotifStore.find(s.key)!!
        NotifStore.arrived(i); idle(); assertEquals(s.key, part<Banner>(t, "banner")!!.item!!.key)
        t.removed(s); idle(); assertNull(part<Banner>(t, "banner")); assertNull(NotifStore.find(s.key))
        t.openHub(); idle(); assertNotNull(part<Peek>(t, "peek")); NotifStore.put(i); NotifStore.arrived(i); idle(); assertNull(part<Banner>(t, "banner"))
        t.toggleHub(); idle(); assertNull(part<Peek>(t, "peek")); t.openHub(); app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF)); idle(); assertNull(part<Peek>(t, "peek"))
        front(Powers.ME); while (shadowOf(app as android.app.Application).nextStartedActivity != null) Unit
        t.openHub(); assertNull(part<Peek>(t, "peek")); assertEquals(Home.HUB, shadowOf(app as android.app.Application).nextStartedActivity.action)
    }
    /** The two copies of the Hub agree on what's been read, whichever one it was read in. */
    @Test fun marksCrossOver() {
        NotifStore.reset(emptyList()); val s = post("Discord", 4, 5) { setContentTitle("#builds"); setContentText("up") }; val i = NotifStore.find(s.key)!!
        val told = ArrayList<Pair<String, List<String>>>(); NotifStore.told = { o, l -> told += o to l }
        NotifStore.markRead(i); NotifStore.markRead(i); NotifStore.toggleMute(i.pkg); NotifStore.toggleMute(i.pkg); NotifStore.togglePriority(i.pkg); NotifStore.markSeen()
        assertEquals(listOf("read", "mute", "unmute", "first", "seen"), told.map { it.first }); told.clear()
        val m = NotifStore.marks; NotifStore.take(mapOf("mute" to listOf("x"))); assertTrue(NotifStore.unread(i)); assertEquals(setOf("x"), NotifStore.muted)
        NotifStore.take(m); assertFalse(NotifStore.unread(i)); assertEquals(setOf(i.pkg), NotifStore.priority); assertTrue(NotifStore.muted.isEmpty())
        NotifStore.hear("unfirst", listOf(i.pkg)); assertTrue(NotifStore.priority.isEmpty()); assertTrue("hearing must not answer back", told.isEmpty()); NotifStore.told = { _, _ -> }
    }
    /** The real call between them: only the system may make it. */
    @Test fun linkAnswersOnlyTheSystem() {
        NotifStore.reset(emptyList()); val s = post("Discord", 4, 5) { setContentTitle("#builds"); setContentText("up") }; val i = NotifStore.find(s.key)!!
        val link = Robolectric.buildContentProvider(HubLink::class.java).create("ca.itsraiden.bramble.hub").get(); val b = android.os.Bundle().apply { putStringArrayList("what", arrayListOf(i.stamp)) }
        assertThrows(SecurityException::class.java) { link.call("read", null, b) }; idle(); assertTrue(NotifStore.unread(i))
        shadowOf(app as android.app.Application).grantPermissions("android.permission.STATUS_BAR_SERVICE")
        assertNull(HubLink.ask(app, HubLink.HUB, "read", with = b)); idle(); assertFalse(NotifStore.unread(i))
        assertEquals(listOf(i.stamp), HubLink.ask(app, HubLink.HUB, "marks")!!.getStringArrayList("read"))
        HubLink.ask(app, HubLink.HUB, "front", with = android.os.Bundle().apply { putStringArrayList("what", arrayListOf("1")) }); idle(); assertTrue(HubLink.front)
        assertNotNull(Robolectric.buildContentProvider(IconsForSystem::class.java).create("ca.itsraiden.bramble.icons").get().call("icon", i.pkg, null)!!.getParcelable<Bitmap>("icon"))
    }
    /** With SystemUI in charge, the launcher starts no edge, banner or shade block of its own. */
    @Test fun launcherStandsAside() {
        shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply { packageName = "com.android.systemui"; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.android.systemui"; metaData = android.os.Bundle().apply { putString("ca.itsraiden.bramble.parts", "top volume hub") } } })
        Settings.Secure.putInt(app.contentResolver, "user_setup_complete", 1)
        val e = Edges(Robolectric.buildService(SwitcherService::class.java).create().get()); e.start(); idle(6000)
        assertNull(part<Any>(e, "watch")); fill(); NotifStore.arrived(NotifStore.visible().first()); idle(); assertNull(part<Banner>(e, "banner")); assertNull(part<Any>(e, "blocked")); e.stop()
    }
    @Test fun heldVolumeKeySkipsOnce() {
        val audio = app.getSystemService(android.media.AudioManager::class.java); val f = MusicKeys.held(app) { true }; audio.setStreamVolume(3, 5, 0)
        repeat(4) { f(KeyEvent(9L, 10L, 0, 24, it)) }
        assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_NEXT), shadowOf(audio).dispatchedMediaKeyEvents.filter { it.action == 0 }.map { it.keyCode })
    }
    private fun people() { People.all = listOf(Person("k1", "Sam Ellis").apply { phones += "902-555-0101" to "Mobile"; phones += "902-555-0102" to "Work"; mails += "sam@example.com" to "Home" }, Person("k2", "Samantha Roy").apply { phones += "902-555-0103" to "Mobile" }, Person("k3", "Mom").apply { phones += "902-555-0104" to "Mobile" }) }
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun typingActs() {
        shadowOf(app as android.app.Application).grantPermissions(android.Manifest.permission.CALL_PHONE); fill(); a.pager.go(2, false); idle()
        a.dispatchKeyEvent(KeyEvent(0, KeyEvent.KEYCODE_C)); idle(); assertTrue(a.search.isOpen); people()
        val box = a.search.findFocus() as android.widget.EditText; assertEquals("c", box.text.toString())
        fun type(t: String) { box.setText(t); box.setSelection(t.length); idle() }
        fun enter() { box.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_GO); idle() }
        fun went() = shadowOf(app as android.app.Application).nextStartedActivity.let { it.action to it.dataString }
        type("call sam"); shot("t1_call"); assertNotNull(words(a.search, "Call Sam Ellis")); assertNotNull(words(a.search, "Call Samantha Roy")); while (shadowOf(app as android.app.Application).nextStartedActivity != null) Unit
        enter(); assertEquals(Intent.ACTION_CALL to "tel:902-555-0101", went())
        fun again(t: String) { a.search.open(); people(); type(t) }
        again("sms mom"); enter(); assertEquals(Intent.ACTION_SENDTO to "smsto:902-555-0104", went())
        again("mail sam"); enter(); assertEquals(Intent.ACTION_SENDTO to "mailto:sam%40example.com", went())
        again("phone 902 555 0199"); enter(); assertEquals("tel:902%20555%200199", went().second)
        // It learns: pick someone after typing "ca" once, and "ca" alone does it from then on. Until then, Enter opens the app.
        again("ca"); assertNotNull(words(a.search, "Calculator")); shot("t2_ca"); words(a.search, "Call Sam Ellis")!!.let { (it.parent.parent as View).performClick() }; idle(); went()
        again("ca"); enter(); assertEquals(Intent.ACTION_CALL to "tel:902-555-0101", went())
        again("sam"); shot("t3_name"); assertNotNull(words(a.search, "Samantha Roy")); again("wifi"); assertNotNull(words(a.search, "Wi-Fi")); again("call nobody"); assertNotNull(words(a.search, "No one by that name has a number"))
    }
    private fun box(v: View): android.widget.EditText? { if (v is android.widget.EditText) return v; if (v is ViewGroup) for (n in 0 until v.childCount) box(v.getChildAt(n))?.let { return it }; return null }
    /** The keys in BlackBerry's own Q10 guide. */
    @Test @Config(sdk = [34], qualifiers = "w358dp-h360dp-xhdpi") fun hubKeys() {
        fill(); a.pager.go(0, false); idle(); fun key(k: Int) { a.dispatchKeyEvent(KeyEvent(0, k)); a.dispatchKeyEvent(KeyEvent(1, k)); idle() }
        key(KeyEvent.KEYCODE_U); assertTrue(a.hub.back()); idle(); key(KeyEvent.KEYCODE_C); assertTrue(a.side.isOpen); a.side.close(); idle()
        a.hub.openItem(NotifStore.visible().first { it.reply != null }); idle(); assertFalse(box(a.hub)!!.hasFocus()); key(KeyEvent.KEYCODE_R); assertTrue(box(a.hub)!!.hasFocus())
        a.hub.back(); idle(); key(KeyEvent.KEYCODE_S); assertTrue(a.search.isOpen)
    }
    @Test fun titanFlashlightUsesItsOwnSwitch() {
        android.provider.Settings.Global.putInt(app.contentResolver, "pocket_torch_available", 1); a.quick.open(); idle()
        find(a.quick, "Flashlight")!!.performClick(); assertEquals(1, android.provider.Settings.Global.getInt(app.contentResolver, "pocket_torch", 0)); idle(); assertNotNull(find(a.quick, "Flashlight, on"))
        find(a.quick, "Flashlight")!!.performClick(); assertEquals(0, android.provider.Settings.Global.getInt(app.contentResolver, "pocket_torch", 1))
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
        NotifStore.clear(NotifStore.visible()); assertTrue(NotifStore.visible().all { it.ongoing })
        post("Signal", 1, 0) { setContentTitle("2 chats"); setGroup("g"); setGroupSummary(true) }; assertEquals(1, NotifStore.visible().count { it.pkg == pkg("Signal") })
        post("Signal", 2, 0) { setContentTitle("Kim"); setContentText("hey"); setGroup("g") }; assertEquals("Kim", NotifStore.visible().single { it.pkg == pkg("Signal") }.title)
    }
}

private fun View.findViewWithText(d: String): View? = ArrayList<View>().also { findViewsWithText(it, d, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION) }.firstOrNull()
