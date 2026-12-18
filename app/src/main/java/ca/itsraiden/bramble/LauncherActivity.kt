package ca.itsraiden.bramble

import android.app.Activity
import android.app.SearchManager
import android.app.role.RoleManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.view.*
import android.widget.*
import kotlin.math.abs

open class LauncherActivity : Activity(), HubHost {
    lateinit var apps: Apps; lateinit var hub: HubView; lateinit var frames: FramesPage; lateinit var pager: Pager
    lateinit var quick: QuickPanel; lateinit var side: SideMenu; lateinit var folder: FolderView; lateinit var search: SearchView
    lateinit var root: Root; private lateinit var bar: BottomBar
    private val pages = ArrayList<IconPage>()
    private var rows = 0
    private var placed = false
    private val cols get() = if (square) 5 else 4
    private val store = { onStore() }

    override fun attachBaseContext(c: android.content.Context) { super.attachBaseContext(c); c.roomier()?.let(::applyOverrideConfiguration) }
    /** Dark mode went on or off, and the Hub and the frames are painted for the other one. */
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); if ((c.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) != Ui.dark) recreate() }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); NotifStore.init(this); HubPost.start(this); Ui.init(this); Unlock.other = UnlockActivity::ask
        window.setDecorFitsSystemWindows(false)
        apps = Apps(this, loadInBackground())
        pager = Pager(this); hub = HubView(this, this); frames = FramesPage(this, apps, { f, v -> if (!apps.open(f, v)) Toast.makeText(this, "Couldn't open that app", Toast.LENGTH_SHORT).show() }) { go(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        frames.onPlace = { NotifStore.told("frame", listOf(it.left, it.top, it.right, it.bottom).map(Float::toString)) }
        quick = QuickPanel(this); side = SideMenu(this); folder = FolderView(this, apps, this); search = SearchView(this, apps, this)
        bar = BottomBar(this, { pager.go(it) }, { go(Intent(Intent.ACTION_DIAL)) }, { go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) })
        pager.addView(hub); pager.addView(frames)
        root = Root().apply {
            addView(pager, fl(MATCH, MATCH)); addView(counts, fl(dp(52), WRAP, Gravity.TOP).apply { topMargin = dp(if (square) 14 else 70) }); addView(bar, fl(MATCH, dp(Ui.bar(this@LauncherActivity)), Gravity.BOTTOM))
            listOf(folder, search, quick, side).forEach { addView(it, fl(MATCH, MATCH)) }
            clipToPadding = false; clipChildren = false; addView(strip, fl(MATCH, dp(stripDp), Gravity.TOP).apply { topMargin = -dp(this@LauncherActivity.stripDp) })
        }
        setContentView(root); ownStatusBar()
        quick.onMove = { root.strip.setBackgroundColor(android.graphics.Color.argb((it * 3).coerceAtMost(1f), 0f, 0f, 0f)) }
        pager.onScroll = { p ->
            bar.update(pager.childCount, p)
            bar.translationX = ((1 - p).coerceIn(0f, 1f)) * root.width
            root.hubShade = (1 - p).coerceIn(0f, 1f); slideCounts(1 - p)
        }
        pager.onSettle = { page = it; if (it == 0) NotifStore.markSeen() }
        apps.onChange = ::rebuild; apps.start(); NotifStore.listen(store)
    }
    protected open fun loadInBackground() = true

    /** Where Android's bar isn't Bramble's yet, hides it while home is showing and draws one here instead. */
    private val ownBar by lazy { !Powers.inSystemUi(this, "top") }
    private fun ownStatusBar() = if (!ownBar) { root.strip.blank = true } else window.insetsController?.run { systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsets.Type.statusBars()) } ?: Unit
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) { ownStatusBar(); root.strip.invalidate() } }

    override fun onDestroy() { NotifStore.unlisten(store); apps.stop(); super.onDestroy() }
    override fun onResume() { super.onResume(); inFront = true; apps.syncUsage(); frames.rebuild(); frames.place(); frames.refreshShots(); root.postDelayed({ frames.refreshShots() }, 600); hub.rebuild(); quick.refresh(); if (pager.page == 0) NotifStore.markSeen(); askHome() }

    override fun onPause() { inFront = false; super.onPause() }

    private fun askHome() {
        val p = getSharedPreferences("home", MODE_PRIVATE); if (p.getBoolean("asked", false)) return
        p.edit().putBoolean("asked", true).apply()
        val r = getSystemService(RoleManager::class.java) ?: return
        if (r.isRoleAvailable(RoleManager.ROLE_HOME) && !r.isRoleHeld(RoleManager.ROLE_HOME)) @Suppress("DEPRECATION") startActivityForResult(r.createRequestRoleIntent(RoleManager.ROLE_HOME), 1)
    }

    /** Unread counts ride along the Hub's edge while it's being pulled in, and fade once it arrives or leaves. */
    private fun slideCounts(hub: Float) {
        val c = root.counts
        if (hub <= .02f || hub >= .98f) { c.visibility = View.INVISIBLE; frames.translationX = 0f; return }
        if (c.visibility != View.VISIBLE) {
            c.removeAllViews()
            Kinds.groups(this, NotifStore.visible().filter(NotifStore::unread)).sortedByDescending { it.items.size }.take(if (square) 4 else 6).forEach { g ->
                val l = g.items; c.addView(ImageView(this).apply { Kinds.draw(this, l.first(), flat = -1) }, lp(c.dp(28), c.dp(28)))
                c.addView(label("${l.size}", 13f, -1, Ui.medium).apply { gravity = Gravity.CENTER; setPadding(0, dp(3), 0, dp(12)) }, lp(WRAP, WRAP))
            }
            c.visibility = View.VISIBLE
        }
        val ease = (hub * 5).coerceAtMost(1f)
        c.translationX = hub * root.width + c.dp(2); c.alpha = ease
        // The frames step aside to make room.
        frames.translationX = if (c.childCount > 0) ease * c.dp(52) else 0f
    }

    private fun onStore() {
        if (pager.page == 0 && hasWindowFocus()) NotifStore.markSeen()
        pages.forEach { p -> for (i in 0 until p.childCount) p.getChildAt(i).invalidate() }
        frames.rebuild(); bar.update(pager.childCount, pager.position); root.strip.invalidate()
    }

    /** Home goes to Active Frames when there are any, then to the first app page. */
    private fun homePage() = if (apps.frames().isEmpty()) 2 else 1
    public override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (act(i.action)) return
        if (!i.hasCategory(Intent.CATEGORY_HOME) && i.action != Intent.ACTION_MAIN) return
        val covered = side.isOpen || quick.isOpen || folder.isOpen || search.isOpen
        side.close(); quick.close(); folder.close(); search.close(); hub.shut()
        if (!covered && pager.page == homePage() && hasWindowFocus()) pager.go(if (pager.page == 1) 2 else 1) else pager.go(homePage())
    }
    /** Requests from the switcher service. */
    private fun act(a: String?): Boolean {
        if (a != FRAMES && a != SEARCH && a != HUB) return false
        val onHub = pager.page == 0 && !wasAway && !search.isOpen && !quick.isOpen
        side.close(); quick.close(); folder.close(); hub.shut()
        if (a == SEARCH) { pager.go(2, false); search.open() } else if (a == HUB) {
            // The Fn key: the Hub from anywhere, and pressed again there, back home.
            search.close(); pager.go(if (onHub) homePage() else 0, !wasAway)
        } else { search.close(); frames.scrollTo(0, 0); pager.go(1, !wasAway) }
        return true
    }
    private val wasAway get() = !hasWindowFocus()

    companion object {
        const val FRAMES = Home.FRAMES; const val SEARCH = Home.SEARCH; const val HUB = Home.HUB
        var inFront = false; private set(v) { field = v; tell() }
        private var page = -1; set(v) { field = v; tell() }
        /** SystemUI shows no banners over the Hub. */
        private fun tell() = NotifStore.told("front", listOf(if (hubInFront) "1" else "0"))
        val hubInFront get() = inFront && page == 0
        fun showFrames(c: android.content.Context) = Home.frames(c)
        /** The app switch key: Active Frames, and from there back to the last app. */
        fun toggleFrames(c: android.content.Context) {
            if (inFront && page == 1) Powers.recent(c, 1).firstOrNull()?.let { Powers.resume(it.id); return }
            showFrames(c)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            side.isOpen -> side.close(); hub.drawerOpen && pager.page == 0 -> hub.closeDrawer(); quick.isOpen -> quick.close(); search.isOpen -> search.close(); folder.isOpen -> folder.close()
            pager.page == 0 && hub.back() -> {}
            pager.page != homePage() -> pager.go(homePage())
        }
    }

    /** With a hardware keyboard, typing anywhere on the home screen starts a search. */
    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        val ch = e.unicodeChar
        if (pager.page == 0 && !side.isOpen && !search.isOpen && !quick.isOpen && hub.key(e)) return true
        // Numbers sit on the Alt layer of a keyboard phone.
        val typed = ch > 32 && ch and KeyCharacterMap.COMBINING_ACCENT == 0 && !e.isCtrlPressed && (!e.isAltPressed || ch.toChar().isDigit() || ch.toChar() in "+*#")
        if (search.isOpen && !side.isOpen) {
            if (typed || ch == 32) { search.type(ch.toChar().toString()); return true }
            if (code == KeyEvent.KEYCODE_DEL) { search.erase(); return true }
        } else if (typed && pager.page > 0 && !folder.renaming) {
            quick.close(); folder.close(); side.close(); search.open(ch.toChar().toString()); return true
        }
        return super.onKeyDown(code, e)
    }

    fun rebuild() {
        frames.rebuild(); folder.refresh()
        if (rows == 0) return
        pages.forEach { pager.removeView(it) }; pages.clear()
        apps.slots.withIndex().chunked(cols * rows).forEach { chunk ->
            pages += IconPage(this, cols, rows).also { p -> chunk.forEach { (i, s) -> p.addView(cell(s, i)) }; pager.addView(p) }
        }
        if (!placed && pages.isNotEmpty()) { placed = true; pager.go(homePage(), false); act(intent?.action) }
        else if (pager.page >= pager.childCount) pager.go(pager.childCount - 1, false) else bar.update(pager.childCount, pager.position)
    }

    private fun cell(s: Slot, i: Int) = Cell(this, apps, s, i).apply {
        setOnClickListener { if (s.folder != null) folder.open(s) else open(s.apps.first(), it) }
        setOnLongClickListener { buzz(); root.lift(this); true }
    }

    private fun slotMenu(c: Cell) {
        val s = c.slot
        if (s.folder == null) appMenu(s.apps.first()) else menu(s.folder!!, listOf(
            MenuItem(R.drawable.i_open, "Open") { folder.open(s) }, MenuItem(R.drawable.i_edit, "Rename") { folder.open(s, true) },
            MenuItem(R.drawable.i_folder, "Ungroup") { apps.ungroup(s) }))
    }
    fun appMenu(key: String, extra: MenuItem? = null) {
        val a = apps.all[key] ?: return
        menu(a.label, listOfNotNull(MenuItem(R.drawable.i_open, "Open") { open(key) }, extra,
            MenuItem(R.drawable.i_info, "App info") { go(Sys.appInfo(a.pkg)) },
            MenuItem(R.drawable.i_bell, "Notification settings") { go(Sys.notifSettings(a.pkg)) },
            runCatching { packageManager.getApplicationInfo(a.pkg, 0) }.getOrNull()?.takeIf { IconPack.chosen(this).isNotEmpty() && !IconPack.ours(this, it) }?.let { IconPack.plain(this, a.pkg) }?.let { own ->
                MenuItem(R.drawable.i_frames, if (own) "Match the other icons" else "Use its own icon") { IconPack.setPlain(this, a.pkg, !own); apps.load() } },
            if (Drawn.has(a.pkg) && IconPack.chosen(this) == IconPack.TILES && !IconPack.plain(this, a.pkg)) { val now = IconPack.symbol(this, a.pkg)
                MenuItem(R.drawable.i_edit, if (now) "Use Bramble's drawing" else "Use its symbol") { IconPack.setSymbol(this, a.pkg, !now); apps.load() } } else null,
            MenuItem(R.drawable.i_star, "Icons") { root.post { iconMenu() } },
            MenuItem(R.drawable.i_rotate, "Wallpaper") { wallpaper() },
            MenuItem(R.drawable.i_trash, "Uninstall") { go(Sys.uninstall(a.pkg)) }))
    }

    /** Which icons downloaded apps wear. */
    fun iconMenu() {
        val on = IconPack.chosen(this); val packs = IconPack.installed(this)
        fun pick(p: String) { IconPack.choose(this, p); apps.load(); Toast.makeText(this, if (p.isEmpty()) "Apps have their own icons back" else "Changing icons", Toast.LENGTH_SHORT).show() }
        menu("Icons", listOf(MenuItem(R.drawable.i_leaf, "Bramble tiles", on == IconPack.TILES) { pick(IconPack.TILES) }, MenuItem(R.drawable.i_frames, "Each app's own", on.isEmpty()) { pick("") }) +
            packs.map { (p, n) -> MenuItem(R.drawable.i_star, n, p == on) { pick(p) } } +
            listOfNotNull(if (on.isEmpty() || on == IconPack.TILES) null else IconPack.everywhere(this).let { all -> MenuItem(R.drawable.i_leaf, if (all) "Built-in apps: icon pack" else "Built-in apps: Bramble", all) { IconPack.setEverywhere(this, !all); apps.load() } },
                MenuItem(R.drawable.i_search, "Find icon packs") { go(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=icon%20pack&c=apps"))) }))
    }

    fun open(key: String, v: View? = null) { if (!apps.launch(key, v)) Toast.makeText(this, "Couldn't open that app", Toast.LENGTH_SHORT).show() }
    private fun wallpaper() = go(Intent(this, WallpaperActivity::class.java))
    private fun go(i: Intent) { runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Toast.makeText(this, "No app can do that", Toast.LENGTH_SHORT).show() } }
    fun web(q: String) {
        runCatching { startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { go(Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(q)))) }
    }
    fun showInHub(i: HubItem) { pager.go(0); hub.openItem(i) }

    // HubHost
    override fun leaveHub() = pager.go(homePage())
    override fun menu(title: String, items: List<MenuItem>) = side.show(title, items)
    override fun launch(pkg: String) { apps.forPkg(pkg)?.let { open(it.key) } ?: packageManager.getLaunchIntentForPackage(pkg)?.let(::go) }
    private val names = HashMap<String, String>(); private val icons = HashMap<String, Drawable?>()
    override fun appName(pkg: String) = names.getOrPut(pkg) { runCatching { packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(apps.forPkg(pkg)?.label ?: pkg) }
    override fun appIcon(pkg: String): Drawable? = apps.forPkg(pkg)?.let { BitmapDrawable(resources, it.icon) } ?: icons.getOrPut(pkg) { runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull() }?.constantState?.newDrawable()
    override fun search() = search.open()
    override fun start(i: Intent) = go(i)
    /** Something typed as a command, such as "call sam". */
    fun act(d: Deed) = go(d.verb.intent(d.to, checkSelfPermission(android.Manifest.permission.CALL_PHONE) == android.content.pm.PackageManager.PERMISSION_GRANTED))
    override fun access() = if (SystemFeed.now != null) null else NotifService.allowed(this)
    override fun openNotificationAccess() = go(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, NotifService.me(this).flattenToString()))

    /** Window root: insets, the pull-down gesture, and picking icons up. */
    inner class Root : FrameLayout(this) {
        var hubShade = 0f; set(v) { field = v; invalidate() }
        private var sx = 0f; private var sy = 0f; private var pulling = false; private var asked = false
        private var vt: VelocityTracker? = null
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var held: Cell? = null; private var moved = false; private var fx = 0f; private var fy = 0f
        private var ghost: Bitmap? = null; private var target: Pair<Cell, Int>? = null
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val turn = object : Runnable { override fun run() {
            val to = pager.page + if (fx < width / 2) -1 else 1
            if (held != null && to in 2 until pager.childCount) { buzz(); pager.go(to) }
            postDelayed(this, 750)
        } }
        private var edge = false

        val strip = StatusStrip(context)
        val counts = col(context).apply { gravity = Gravity.CENTER_HORIZONTAL; visibility = INVISIBLE }
        init { setWillNotDraw(false) }
        override fun onApplyWindowInsets(i: WindowInsets): WindowInsets {
            val b = i.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); val k = i.getInsets(WindowInsets.Type.ime())
            val top = maxOf(b.top, dp(context.stripDp))
            setPadding(b.left, top, b.right, maxOf(b.bottom, k.bottom)); keys = k.bottom > 0
            strip.cutout = i.displayCutout?.boundingRectTop?.takeIf { !it.isEmpty }
            (strip.layoutParams as? LayoutParams)?.let { it.height = top; it.topMargin = -top; strip.layoutParams = it }
            return WindowInsets.CONSUMED
        }
        private var keys = false
        override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(ch, l, t, r, b)
            // Don't reflow icons just because the keyboard opened.
            // Square keyboard phones get tighter rows so a page holds fifteen apps.
            val room = pager.height - dp(Ui.bar(this@LauncherActivity)) - dp(16)
            val n = if (square) 3 else (room / dp(112)).coerceIn(4, 6)
            if (!keys && pager.height > 0 && n != rows) { rows = n; post { rebuild() } }
        }
        override fun onDraw(c: Canvas) { if (hubShade > 0) c.drawColor(((hubShade * 255).toInt() shl 24) or (Ui.BG and 0xFFFFFF)) }

        fun lift(v: Cell) {
            held = v; moved = false; sx = fx; sy = fy
            ghost = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        }
        private fun page() = pager.getChildAt(pager.page) as? IconPage

        override fun dispatchTouchEvent(e: MotionEvent): Boolean {
            fx = e.x; fy = e.y
            val h = held ?: return super.dispatchTouchEvent(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && Math.hypot((fx - sx).toDouble(), (fy - sy).toDouble()) > slop) { moved = true; h.alpha = .25f; cancelChildren(e) }
                    if (moved) {
                        val p = page(); pages.forEach { it.clearMarks() }
                        target = p?.hit(fx - paddingLeft, fy - paddingTop)?.takeIf { it.first !== h }
                        target?.let { (c, m) -> c.mark = if (m == 3 && h.slot.folder != null && c.slot.folder == null) 2 else m }
                        val near = fx < dp(28) || fx > width - dp(28)
                        if (near && !edge) postDelayed(turn, 500) else if (!near) removeCallbacks(turn)
                        edge = near; invalidate()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(turn); edge = false
                    val t = target; val m = t?.first?.mark ?: 0
                    if (!moved) cancelChildren(e)
                    held = null; target = null; ghost = null; h.alpha = 1f; pages.forEach { it.clearMarks() }; invalidate()
                    if (e.actionMasked == MotionEvent.ACTION_UP) {
                        if (!moved) slotMenu(h) else if (t != null) when (m) {
                            1 -> apps.move(h.index, t.first.index); 2 -> apps.move(h.index, t.first.index + 1); 3 -> apps.combine(h.index, t.first.index)
                        }
                    }
                }
            }
            return true
        }
        private fun cancelChildren(e: MotionEvent) { val x = MotionEvent.obtain(e); x.action = MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(x); x.recycle() }
        override fun dispatchDraw(c: Canvas) {
            super.dispatchDraw(c)
            val g = ghost; if (moved && g != null) { val w = g.width * .58f; val h = g.height * .58f; c.drawBitmap(g, null, RectF(fx - w, fy - h * 1.2f, fx + w, fy + h * .8f), paint) }
        }

        private fun canPull() = pager.page > 0 && !folder.isOpen && !search.isOpen && !side.isOpen && !quick.isOpen && !(pager.page == 1 && frames.canScrollVertically(-1))
        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { sx = e.x; sy = e.y; pulling = false; asked = false; vt?.recycle(); vt = VelocityTracker.obtain() }
            vt?.addMovement(e)
            if (e.actionMasked == MotionEvent.ACTION_MOVE && canPull() && e.y - sy > slop && e.y - sy > abs(e.x - sx) * 1.5f) {
                // There's one quick settings, and it's the system's. It takes the finger from here.
                if (!ownBar) { if (!asked) { asked = true; NotifStore.told("pull", emptyList()) }; return false }
                pulling = true; sy = e.y; return true
            }
            // Up from an app page opens search.
            if (e.actionMasked == MotionEvent.ACTION_MOVE && canPull() && pager.page > 1 && sy - e.y > slop * 3 && sy - e.y > abs(e.x - sx) * 1.5f) { search.open(); return true }
            return false
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (!pulling) return super.onTouchEvent(e)
            vt?.addMovement(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> quick.drag(e.y - sy)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { pulling = false; vt?.computeCurrentVelocity(1000); quick.release(vt?.yVelocity ?: 0f) }
            }
            return true
        }
    }
}
