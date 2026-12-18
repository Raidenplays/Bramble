package ca.itsraiden.bramble

import ca.itsraiden.bramble.system.R
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import kotlin.math.abs

/** The Hub: every notification in one list. It only depends on [HubHost], so it isn't tied to the launcher. */
/** How much of the list still shows beside the side menu. */
private val Context.peek get() = if (square) 116 else 52

class HubView(ctx: Context, private val host: HubHost) : FrameLayout(ctx) {
    init { Ui.follow(ctx) }
    private val title = ctx.label(NAME, 17f, Ui.INK, Ui.medium, lines = 1)
    private val list = col(ctx)
    private val scroll = ScrollView(ctx).apply { addView(list, fl(MATCH, WRAP)); isFillViewport = true }
    private val detail = DetailPane(ctx, host) { closeDetail() }
    private val main = col(ctx); private val accounts = col(ctx); private val cover = View(ctx)
    val drawerOpen get() = cover.visibility == VISIBLE
    /** An app, or one of [Kinds]' own names. */
    private var filter: String? = null
    /** 0 everything, 1 unread, 2 priority */
    private var only = 0
    private var dirty = true
    private val onChange = { refresh() }
    val detailOpen get() = detail.visibility == VISIBLE

    init {
        setBackgroundColor(Ui.BG); isClickable = true
        main.addView(row(ctx).apply {
            background = Ui.titleBar(ctx); setPadding(dp(8), 0, 0, dp(2))
            addView(title, lp(0, WRAP, 1f))
            addView(ctx.icon(R.drawable.i_down, "Show", Ui.INK, 11) { pickView() }, lp(dp(46), MATCH))
            addView(line(ctx, Ui.EDGE), lp(1, MATCH).apply { topMargin = dp(7); bottomMargin = dp(5) })
            addView(ctx.icon(R.drawable.i_readall, "Mark all read", Ui.INK, 9) { NotifStore.markAllRead() }, lp(dp(57), MATCH))
        }, lp(MATCH, dp(if (ctx.square) 40 else 50)))
        main.addView(FrameLayout(ctx).apply {
            addView(scroll, fl(MATCH, MATCH))
            addView(ActionBar(ctx, ctx.icon(R.drawable.i_menu, "Accounts", Ui.INK, 14) { if (drawerOpen) closeDrawer() else openDrawer() },
                ctx.action(R.drawable.i_bell, "Unread") { only = if (only == 1) 0 else 1; scroll.scrollTo(0, 0); rebuild() }, R.drawable.i_edit, "Compose",
                ctx.action(R.drawable.i_search, "Search") { host.search() }, ctx.icon(R.drawable.i_more, "More", Ui.INK, 12) { more() }) { compose() },
                fl(MATCH, dp(ActionBar.HEIGHT + ActionBar.RISE), Gravity.BOTTOM))
        }, lp(MATCH, 0, 1f))
        addView(ScrollView(ctx).apply { setBackgroundColor(Ui.BG); addView(accounts, fl(MATCH, WRAP)) }, fl(MATCH, MATCH).apply { marginEnd = dp(context.peek) })
        main.setBackgroundColor(Ui.PAPER); addView(main, fl(MATCH, MATCH))
        cover.setBackgroundColor(0x73000000); cover.setOnClickListener { closeDrawer() }; cover.visibility = GONE; addView(cover, fl(MATCH, MATCH))
        detail.visibility = GONE
        addView(detail, fl(MATCH, MATCH))
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); NotifStore.listen(onChange); refresh() }
    override fun onDetachedFromWindow() { NotifStore.unlisten(onChange); super.onDetachedFromWindow() }

    private companion object { const val NAME = "Bramble Hub" }

    /** Batches bursts of updates into one rebuild per frame. */
    private fun refresh() { dirty = true; post { if (dirty) { dirty = false; rebuild() } } }

    fun rebuild() {
        val all = NotifStore.visible()
        fun here(i: HubItem) = when (val f = filter) { null -> true; Kinds.PRIORITY -> i.pkg in NotifStore.priority; Kinds.BELLS -> Kinds.of(context, i) == Kind.BELL && !i.ongoing; else -> if (f.startsWith("@")) i.kept != null && "@${i.kept.account}" == f else i.pkg == f && i.kept == null }
        val mine = filter?.takeIf { it.startsWith("@") }?.let { f -> HubPost.accounts.find { "@${it.id}" == f } }
        if (filter != null && filter != Kinds.PRIORITY && mine == null && all.none(::here)) filter = null
        val shown = all.filter { here(it) && (only == 0 || only == 1 && NotifStore.unread(it) || only == 2 && it.pkg in NotifStore.priority) }
        title.text = when (val f = filter) { null -> arrayOf(NAME, "Unread", "Priority Hub")[only]; Kinds.PRIORITY -> "Priority Hub"; Kinds.BELLS -> "Notifications"; else -> mine?.name ?: host.appName(f) }
        list.removeAllViews(); order.clear()
        if (host.access() == false && NotifStore.backend == null) { list.addView(setupCard()); return }
        if (shown.isEmpty()) {
            list.gravity = Gravity.CENTER
            list.addView(context.label(if (only == 0) "You're all caught up" else "Nothing here", 18f, Ui.INK2, Ui.light).apply { gravity = Gravity.CENTER })
            return
        }
        list.gravity = Gravity.TOP; list.setPadding(0, 0, 0, dp(ActionBar.HEIGHT + ActionBar.RISE))
        if (mine?.trouble == true) list.addView(button("${mine.name} needs its password again", true) { host.start(HubPost.page("ACCOUNTS")) }, lp(MATCH, dp(36)))
        section("Ongoing", shown.filter { it.ongoing })
        val rest = shown.filter { !it.ongoing }
        section("Priority", rest.filter { it.pkg in NotifStore.priority })
        rest.filter { it.pkg !in NotifStore.priority }.groupBy { day(it.time) }.forEach { (d, l) -> section(d, l) }
        if (detailOpen) detail.sync()
    }

    /** Messages in the order they're listed, for moving between them with the keyboard. */
    private val order = ArrayList<HubItem>()
    /** BlackBerry's own Hub keys, from the Q10 guide. Answers whether the key did something. */
    fun key(e: android.view.KeyEvent): Boolean {
        if (e.isCtrlPressed || e.isAltPressed || drawerOpen) return false
        val k = e.keyCode; val page = scroll.height * 9 / 10
        if (detailOpen) return detail.key(e) { by -> val i = order.indexOfFirst { it.key == detail.current?.key }; order.getOrNull(i + by)?.takeIf { i >= 0 }?.let(::openItem); true }
        when (k) {
            android.view.KeyEvent.KEYCODE_C -> compose(); android.view.KeyEvent.KEYCODE_S -> host.search()
            android.view.KeyEvent.KEYCODE_U -> order.firstOrNull(NotifStore::unread)?.let(::openItem)
            android.view.KeyEvent.KEYCODE_T -> scroll.smoothScrollTo(0, 0); android.view.KeyEvent.KEYCODE_B -> scroll.smoothScrollTo(0, list.height)
            android.view.KeyEvent.KEYCODE_SPACE -> scroll.smoothScrollBy(0, if (e.isShiftPressed) -page else page)
            else -> return false
        }
        return true
    }

    private fun section(name: String, items: List<HubItem>) {
        if (items.isEmpty()) return
        order += items.filter { !it.ongoing }
        list.addView(context.label(name, 11.5f, Ui.HEAD, Ui.medium).apply { setPadding(dp(8), 0, dp(8), 0); gravity = Gravity.CENTER_VERTICAL }, lp(MATCH, dp(19)))
        list.addView(line(context, Ui.RULE), lp(MATCH, dp(1)))
        items.forEach { list.addView(if (it.ongoing) ongoingRow(it) else HubRow(it), lp(MATCH, WRAP)) }
    }

    /** The whole date, as BB10 heads them. */
    private fun day(t: Long) = DateUtils.formatDateTime(context, t, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR)

    private fun setupCard() = col(context).apply {
        setPadding(dp(24), dp(40), dp(24), dp(24))
        addView(context.label("Connect the Hub", 24f, Ui.INK, Ui.light))
        addView(context.label("Turn on notification access for Bramble and everything that reaches your phone will land here.\n\nIf the switch is greyed out, open App info, tap the three dots at the top, and choose \"Allow restricted settings\". Then come back and try again.", 15f, Ui.INK2)
            .apply { setPadding(0, dp(12), 0, dp(24)); setLineSpacing(0f, 1.15f) })
        addView(button("Turn on access", true) { host.openNotificationAccess() }, lp(MATCH, dp(48)))
        addView(button("App info", false) { context.startActivity(Sys.appInfo(context.packageName)) }, lp(MATCH, dp(48)).apply { topMargin = dp(10) })
    }

    private fun button(t: String, primary: Boolean, run: () -> Unit) = context.label(t, 16f, if (primary) -1 else Ui.INK, Ui.medium).apply {
        gravity = Gravity.CENTER; background = Ui.pressable(if (primary) Ui.BLUE else Ui.KEY, dp(2).toFloat()); setOnClickListener { run() }
    }

    /** The list slides aside to show what's in here: everything, priority, the bells together, then each app that brings messages. */
    private fun openDrawer() {
        accounts.removeAllViews(); accounts.setPadding(0, dp(if (context.square) 10 else 0), 0, 0); val all = NotifStore.visible(); val high = dp(if (context.square) 44 else 56)
        fun entry(name: String, n: Int, key: String?, icon: (ImageView) -> Unit) {
            accounts.addView(row(context).apply {
                background = Ui.pressable(if (filter == key) Ui.DEEP else 0); setPadding(0, 0, dp(12), 0); contentDescription = if (n > 0) "$name, $n unread" else name
                addView(col(context).apply {
                    gravity = Gravity.CENTER; addView(ImageView(context).also(icon), lp(dp(24), dp(24)))
                    if (n > 0) addView(context.label("$n", 9.5f, -1), lp(WRAP, WRAP))
                }, lp(dp(48), MATCH))
                addView(context.label(name, if (context.square) 15.5f else 18f, lines = 1), lp(0, WRAP, 1f))
                setOnClickListener { filter = key; only = 0; rebuild(); closeDrawer() }
            }, lp(MATCH, high))
            accounts.addView(line(context, 0xFF242424.toInt()), lp(MATCH, 1))
        }
        fun flat(res: Int): (ImageView) -> Unit = { it.setImageResource(res); it.setColorFilter(-1) }
        fun count(l: List<HubItem>) = l.count(NotifStore::unread)
        entry("Hub", count(all), null, flat(R.drawable.i_hub))
        all.filter { it.pkg in NotifStore.priority }.let { if (NotifStore.priority.isNotEmpty()) entry("Priority Hub", count(it), Kinds.PRIORITY, flat(R.drawable.i_up)) }
        for (a in HubPost.accounts) entry(a.name, all.count { it.kept?.account == a.id && NotifStore.unread(it) }, "@${a.id}", flat(if (a.sky) R.drawable.i_sky else R.drawable.i_mail))
        val groups = Kinds.groups(context, all.filter { !it.ongoing && it.kept == null })
        groups.find { it.key == Kinds.BELLS }?.let { entry("Notifications", count(it.items), it.key, flat(R.drawable.i_bell)) }
        groups.filter { it.key != Kinds.BELLS }.sortedWith(compareBy({ it.kind != Kind.TEXT }, { host.appName(it.key).lowercase() })).forEach { g -> entry(host.appName(g.key), count(g.items), g.key) { v -> Kinds.draw(v, g.items.first(), flat = -1) } }
        if (HubPost.here(context)) accounts.addView(row(context).apply { background = Ui.pressable(); contentDescription = "Add an account"; addView(context.icon(R.drawable.i_settings, "", Ui.DIM, 12), lp(dp(48), MATCH)); addView(context.label(if (HubPost.accounts.isEmpty()) "Add email or Bluesky" else "Accounts", if (context.square) 15.5f else 18f, Ui.DIM, lines = 1), lp(0, WRAP, 1f)); setOnClickListener { host.start(HubPost.page("ACCOUNTS")); closeDrawer() } }, lp(MATCH, high))
        cover.visibility = VISIBLE; val x = (width - dp(context.peek)).toFloat()
        main.animate().translationX(x).setDuration(180).setListener(null).start(); cover.translationX = x
    }
    fun closeDrawer() { cover.visibility = GONE; main.animate().translationX(0f).setDuration(160).start() }

    private fun pickView() = host.menu("Show", listOf(
        MenuItem(R.drawable.i_hub, "Everything", only == 0) { only = 0; rebuild() },
        MenuItem(R.drawable.i_bell, "Unread only", only == 1) { only = 1; rebuild() },
        MenuItem(R.drawable.i_star, "Priority only", only == 2) { only = 2; rebuild() }))

    private fun compose() = host.menu("Compose", listOfNotNull(
        MenuItem(R.drawable.i_hub, "Text message") { host.start(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))) },
        MenuItem(R.drawable.i_send, "Email") { host.start(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))) },
        if (HubPost.accounts.any { it.sky }) MenuItem(R.drawable.i_sky, "Bluesky post") { host.start(HubPost.page("SKY")) } else null,
        MenuItem(R.drawable.i_phone, "Call") { host.start(Intent(Intent.ACTION_DIAL)) }))
    private fun more() = host.menu(title.text.toString(), listOfNotNull(
        HubPost.accounts.filter { !it.sky }.let { l -> l.find { "@${it.id}" == filter } ?: l.singleOrNull()?.takeIf { filter == null } }?.let { a -> MenuItem(R.drawable.i_folder, if (filter == null) "${a.name} folders" else "Folders and search") { host.start(HubPost.page("LIST", a.id)) } },
        MenuItem(R.drawable.i_home, "Home") { host.leaveHub() },
        MenuItem(R.drawable.i_check, "Mark all read") { NotifStore.markAllRead() },
        if (host.access() == null) null else MenuItem(R.drawable.i_settings, "Notification access") { host.openNotificationAccess() },
        if (!Powers.switcher(context)) null else MusicKeys.on(context).let { on -> MenuItem(R.drawable.i_volume, if (on) "Music shortcuts: on" else "Music shortcuts: off", on) { MusicKeys.set(context, !on) } },
        MenuItem(R.drawable.i_open, "Take the tour") { host.start(Intent("${Powers.ME}.TOUR").setPackage(Powers.ME)) },
        MenuItem(R.drawable.i_trash, "Clear all") { NotifStore.clear(order.toList()) }))

    private fun itemMenu(i: HubItem) {
        buzz(); i.kept?.let { return postMenu(i, it) }
        host.menu(i.title.ifEmpty { host.appName(i.pkg) }, buildList {
            add(MenuItem(R.drawable.i_open, "Open in app") { openInApp(i) })
            if (NotifStore.unread(i)) add(MenuItem(R.drawable.i_check, "Mark as read") { NotifStore.markRead(i) })
            if (!i.ongoing) {
                add(MenuItem(R.drawable.i_snooze, "Snooze 15 minutes") { NotifStore.snooze(i, 15 * 60_000L) })
                add(MenuItem(R.drawable.i_snooze, "Snooze 1 hour") { NotifStore.snooze(i, 60 * 60_000L) })
            }
            val p = i.pkg in NotifStore.priority; val m = i.pkg in NotifStore.muted
            add(MenuItem(R.drawable.i_star, if (p) "Remove from Priority" else "Add app to Priority", p) { NotifStore.togglePriority(i.pkg) })
            add(MenuItem(R.drawable.i_mute, if (m) "Unmute app in Hub" else "Mute app in Hub", m) { NotifStore.toggleMute(i.pkg) })
            add(MenuItem(R.drawable.i_settings, "App notification settings") { context.startActivity(Sys.notifSettings(i.pkg)) })
            if (i.clearable) add(MenuItem(R.drawable.i_trash, "Dismiss") { NotifStore.dismiss(i) })
        })
    }

    private fun postMenu(i: HubItem, k: HubPost.Kept) = host.menu(i.title, buildList {
        fun tell(what: String) = HubPost.tell(what, listOf(k.id))
        add(MenuItem(R.drawable.i_open, "Open") { openItem(i) })
        if (!k.sky) { add(MenuItem(R.drawable.i_send, "Reply") { host.start(HubPost.open(k.id, "reply")) }); add(MenuItem(R.drawable.i_star, if (k.star) "Remove flag" else "Flag", k.star) { tell("star") }) }
        if (!k.read) add(MenuItem(R.drawable.i_check, "Mark as read") { NotifStore.markRead(i) }) else if (!k.sky) add(MenuItem(R.drawable.i_mail, "Mark as unread") { tell("unread") })
        if (k.sky && k.talk) add(MenuItem(R.drawable.i_star, "Like") { tell("like") })
        add(MenuItem(R.drawable.i_settings, "Accounts") { host.start(HubPost.page("ACCOUNTS")) })
        // It goes to the trash, so it can still be brought back.
        if (!k.sky) add(MenuItem(R.drawable.i_trash, "Delete") { tell("delete") })
    })

    private fun openInApp(i: HubItem) { if (NotifStore.open(context, i)) host.opened() else host.launch(i.pkg) }

    fun openItem(i: HubItem) {
        i.kept?.let { NotifStore.markRead(i); host.start(HubPost.open(it.id)); return }
        // Anything with more to read or reply to opens here. The rest goes straight to its app.
        if (i.reply == null && i.messages.size < 2 && i.text.length < 60 && i.bigPicture == null && i.actions.isEmpty()) { openInApp(i); return }
        NotifStore.markRead(i); detail.show(i)
        detail.visibility = VISIBLE; detail.translationX = width.toFloat()
        detail.animate().translationX(0f).setDuration(200).setListener(null).start()
    }

    /** Steps back inside the Hub. False when there's nothing left to step back from. */
    fun back(): Boolean { if (drawerOpen) closeDrawer() else if (detailOpen) closeDetail() else return false; return true }

    fun closeDetail() {
        if (!detailOpen) return
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
        detail.animate().translationX(width.toFloat()).setDuration(160).setListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(a: Animator) { detail.visibility = GONE }
        }).start()
    }

    fun shut() { detail.animate().cancel(); detail.visibility = GONE; cover.visibility = GONE; main.animate().cancel(); main.translationX = 0f; filter = null; only = 0; scroll.scrollTo(0, 0); refresh() }

    private fun avatar(i: HubItem, size: Int) = ImageView(context).apply {
        val d = runCatching { i.picture?.loadDrawable(context) }.getOrNull() ?: host.appIcon(i.pkg)
        setImageDrawable(d); scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(3).toFloat()) }
        clipToOutline = true; layoutParams = lp(dp(size), dp(size))
    }

    /** Music, calls, navigation, downloads, timers. */
    private fun ongoingRow(i: HubItem): View = col(context).apply {
        val sq = context.square; background = Ui.pressable(); setPadding(dp(12), dp(if (sq) 5 else 7), dp(6), dp(if (sq) 5 else 7))
        setOnClickListener { openInApp(i) }; setOnLongClickListener { itemMenu(i); true }
        val mc = i.media?.let { runCatching { MediaController(context, it) }.getOrNull() }
        addView(row(context).apply {
            val art = mc?.metadata?.let { it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART) }
            addView(avatar(i, if (mc != null) (if (sq) 40 else 48) else if (sq) 25 else 34).apply { if (art != null) setImageBitmap(art) })
            addView(col(context).apply {
                setPadding(dp(10), 0, dp(8), 0)
                addView(context.label(i.title.ifEmpty { host.appName(i.pkg) }, if (sq) 15.5f else 16f, Ui.INK, Ui.medium, 1))
                if (i.chronoSince != null) addView(Chronometer(context).apply {
                    base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - i.chronoSince!!); textSize = if (sq) 12.8f else 14f; typeface = Ui.regular; setTextColor(Ui.BLUE); start()
                }) else if (i.text.isNotEmpty()) addView(context.label(i.text, if (sq) 12.8f else 14f, Ui.INK2, lines = 1))
            }, lp(0, WRAP, 1f))
            if (mc != null) mediaButtons(this, mc)
        })
        if (i.progressMax > 0 || i.spinning) addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = i.spinning; max = i.progressMax; progress = i.progress
        }, lp(MATCH, dp(if (sq) 10 else 16)).apply { topMargin = dp(if (sq) 2 else 4); marginEnd = dp(8) })
        if (mc == null && i.actions.isNotEmpty()) addView(actionStrip(context, i), lp(MATCH, WRAP).apply { topMargin = dp(if (sq) 4 else 8); marginStart = dp(if (sq) 35 else 0) })
    }

    private fun mediaButtons(r: LinearLayout, mc: MediaController) {
        val t = mc.transportControls
        var playing = mc.playbackState?.state == PlaybackState.STATE_PLAYING
        r.addView(context.icon(R.drawable.i_prev, "Previous", Ui.INK, 10) { t.skipToPrevious() }, lp(dp(44), dp(48)))
        val pp = context.icon(if (playing) R.drawable.i_pause else R.drawable.i_play, "Play or pause", Ui.BLUE, 8) { if (playing) t.pause() else t.play() }
        r.addView(pp, lp(dp(44), dp(48)))
        r.addView(context.icon(R.drawable.i_next, "Next", Ui.INK, 10) { t.skipToNext() }, lp(dp(44), dp(48)))
        val cb = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(s: PlaybackState?) { playing = s?.state == PlaybackState.STATE_PLAYING; pp.setImageResource(if (playing) R.drawable.i_pause else R.drawable.i_play) }
        }
        pp.addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = mc.registerCallback(cb)
            override fun onViewDetachedFromWindow(v: View) = mc.unregisterCallback(cb)
        })
    }

    /** A notification. Swipe right to dismiss; left is left alone so it still takes you home. */
    inner class HubRow(val item: HubItem) : FrameLayout(context) {
        private val unread = NotifStore.unread(item)
        private val card = row(context).apply { background = Ui.pressable(Ui.PAPER); setPadding(0, 0, dp(10), 0); minimumHeight = dp(if (context.square) 44 else 56) }
        private var sx = 0f; private var sy = 0f; private var swiping = false
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var vt: VelocityTracker? = null

        init {
            setBackgroundColor(0xFF7A1F19.toInt())
            addView(context.icon(R.drawable.i_trash, "", pad = 0), fl(dp(24), dp(24), Gravity.CENTER_VERTICAL or Gravity.START).apply { marginStart = dp(20) })
            val kind = Kinds.of(context, item); val app = host.appName(item.pkg); val big = !context.square
            // A bell says nothing about who rang it, so the app's name leads, as it did on BB10.
            val lead = if (kind == Kind.BELL) app else item.title.ifEmpty { app }
            val rest = if (kind == Kind.BELL && item.title.isNotEmpty() && item.title != app) listOf(item.title, item.text).filter { it.isNotEmpty() }.joinToString(": ") else item.text
            card.addView(ImageView(context).apply { Kinds.draw(this, item, read = !unread); contentDescription = app; val p = dp(if (kind == Kind.BELL) 2 else 0); setPadding(p, p, p, p) }, lp(dp(if (big) 28 else 25), dp(if (big) 28 else 25)).apply { marginStart = dp(12); marginEnd = dp(10) })
            card.addView(col(context).apply {
                addView(row(context).apply {
                    addView(context.label(lead, if (big) 17f else 15.5f, Ui.INK, if (unread) Ui.medium else Ui.regular, 1), lp(0, WRAP, 1f))
                    addView(context.label(DateFormat.getTimeFormat(context).format(item.time), if (big) 12f else 11f, Ui.INK3).apply { setPadding(dp(8), 0, 0, 0) })
                })
                addView(context.label(rest, if (big) 14f else 12.8f, Ui.INK3, lines = 1), lp(MATCH, WRAP).apply { topMargin = dp(2) })
            }, lp(0, WRAP, 1f))
            addView(card, fl(MATCH, WRAP))
            addView(View(context).apply { setBackgroundColor(Ui.PLINE) }, fl(MATCH, 1, Gravity.BOTTOM))
            card.setOnClickListener { openItem(item) }
            card.setOnLongClickListener { itemMenu(item); true }
        }


        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; swiping = false; vt?.recycle(); vt = VelocityTracker.obtain() }
                MotionEvent.ACTION_MOVE -> if (item.clearable && e.rawX - sx > slop && e.rawX - sx > abs(e.rawY - sy) * 1.5f) {
                    swiping = true; parent.requestDisallowInterceptTouchEvent(true); return true
                }
            }
            return false
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (!swiping) return super.onTouchEvent(e)
            vt?.addMovement(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> { card.translationX = (e.rawX - sx - slop).coerceAtLeast(0f); invalidate() }
                MotionEvent.ACTION_UP -> {
                    vt?.computeCurrentVelocity(1000)
                    if (card.translationX > width * .4f || (vt?.xVelocity ?: 0f) > dp(800) && card.translationX > dp(40))
                        card.animate().translationX(width.toFloat()).setDuration(130).withEndAction { NotifStore.dismiss(item) }.start()
                    else settle()
                }
                MotionEvent.ACTION_CANCEL -> settle()
            }
            return true
        }
        private fun settle() { swiping = false; card.animate().translationX(0f).setDuration(150).setUpdateListener { invalidate() }.start() }
    }
}

fun actionStrip(c: Context, i: HubItem) = HorizontalScrollView(c).apply {
    isHorizontalScrollBarEnabled = false
    addView(row(c).apply {
        i.actions.forEach { a ->
            addView(c.label(a.title ?: "", 14f, Ui.BLUE, Ui.medium, 1).apply {
                gravity = Gravity.CENTER; setPadding(dp(16), 0, dp(16), 0); background = Ui.pressable(Ui.KEY, dp(2).toFloat())
                setOnClickListener { a.actionIntent?.let { p -> NotifStore.markRead(i); NotifStore.fire(c, p) } }
            }, lp(WRAP, dp(if (c.square) 32 else 40)).apply { marginEnd = dp(8) })
        }
    })
}

/** One conversation or long notification, with replies. Drag right to go back to the list. */
class DetailPane(ctx: Context, private val host: HubHost, private val close: () -> Unit) : FrameLayout(ctx) {
    private val name = ctx.label("", 16f, Ui.INK, Ui.medium, 1); private val app = ctx.label("", 11f, Ui.INK2, lines = 1)
    private val body = col(ctx).apply { setPadding(dp(10), dp(10), dp(10), dp(10)) }
    private val scroll = ScrollView(ctx).apply { setBackgroundColor(Ui.SKY); addView(body, fl(MATCH, WRAP)) }
    private val actions = FrameLayout(ctx).apply { setPadding(dp(10), dp(6), dp(10), dp(6)); setBackgroundColor(Ui.BAND) }
    private val input = EditText(ctx).apply {
        hint = "Enter a message"; setHintTextColor(Ui.INK3); setTextColor(Ui.INK); typeface = Ui.regular; textSize = 16f; maxLines = 5
        setBackgroundColor(Ui.PAPER); setPadding(dp(10), dp(8), dp(10), dp(8))
        inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES or EditorInfo.TYPE_TEXT_FLAG_AUTO_CORRECT or EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE
    }
    /** For anything that can't be answered from here. */
    private val bar: ActionBar by lazy { ActionBar(ctx, ctx.icon(R.drawable.i_back, "Back", Ui.INK, 14) { close() }, null, R.drawable.i_open, "Open", ctx.action(R.drawable.i_trash, "Dismiss") { dismiss() }, null) { open() } }
    private val replyBar = row(ctx)
    val current get() = item
    /** Until it's tapped or R is pressed, keys are shortcuts rather than a reply. */
    private fun typing(on: Boolean) { input.isFocusable = on; input.isFocusableInTouchMode = on; if (on) { input.requestFocus(); context.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(input, 0) } }
    fun key(e: android.view.KeyEvent, move: (Int) -> Boolean): Boolean {
        if (input.hasFocus()) return false
        val page = scroll.height * 9 / 10
        when (e.keyCode) {
            android.view.KeyEvent.KEYCODE_R -> if (item?.reply != null) typing(true) else return false
            android.view.KeyEvent.KEYCODE_N -> return move(1); android.view.KeyEvent.KEYCODE_P -> return move(-1)
            android.view.KeyEvent.KEYCODE_W -> { item?.let { NotifStore.dismiss(it) }; close() }
            android.view.KeyEvent.KEYCODE_T -> scroll.smoothScrollTo(0, 0); android.view.KeyEvent.KEYCODE_B -> scroll.smoothScrollTo(0, body.height)
            android.view.KeyEvent.KEYCODE_SPACE -> scroll.smoothScrollBy(0, if (e.isShiftPressed) -page else page)
            else -> return false
        }
        return true
    }
    private var item: HubItem? = null
    private val sent = ArrayList<Msg>()
    private var sx = 0f; private var sy = 0f; private var onActions = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    init {
        setBackgroundColor(Ui.PAPER); isClickable = true
        input.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_DOWN && !input.isFocusable) typing(true); false }
        replyBar.apply {
            setBackgroundColor(Ui.PAPER); minimumHeight = dp(ActionBar.HEIGHT)
            addView(ctx.icon(R.drawable.i_back, "Back", Ui.INK, 6) { close() }.apply { setBackgroundColor(Ui.BAND) }, lp(dp(36), MATCH))
            addView(input, lp(0, WRAP, 1f))
            addView(ctx.icon(R.drawable.i_send, "Send", Ui.ACCENT, 11) { send() }, lp(dp(48), MATCH))
            addView(ctx.icon(R.drawable.i_more, "More", Ui.INK, 7) { more() }.apply { setBackgroundColor(Ui.BAND) }, lp(dp(36), MATCH))
        }
        addView(col(ctx).apply {
            addView(col(ctx).apply { background = Ui.titleBar(ctx); gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), 0, dp(8), dp(2)); addView(name); addView(app) }, lp(MATCH, dp(if (ctx.square) 45 else 54)))
            addView(scroll, lp(MATCH, 0, 1f)); addView(actions, lp(MATCH, WRAP)); addView(replyBar, lp(MATCH, WRAP))
        }, fl(MATCH, MATCH))
        addView(bar, fl(MATCH, dp(ActionBar.HEIGHT + ActionBar.RISE), Gravity.BOTTOM))
    }
    private fun open() { item?.let { if (NotifStore.open(context, it)) host.opened() else host.launch(it.pkg) } }
    private fun dismiss() { item?.let { NotifStore.dismiss(it) }; close() }
    private fun more() = host.menu(name.text.toString(), listOf(MenuItem(R.drawable.i_open, "Open in app") { open() }, MenuItem(R.drawable.i_trash, "Dismiss") { dismiss() }))

    fun show(i: HubItem) { typing(false); if (item?.key != i.key) { sent.clear(); input.setText("") }; item = i; render() }
    /** Pulls in new messages that arrive while the conversation is open. */
    fun sync() {
        val old = item ?: return; val now = NotifStore.find(old.key) ?: return
        if (now.stamp != old.stamp) {
            item = now
            if (now.messages.any { m -> sent.any { it.text.toString() == m.text.toString() } }) sent.removeAll { s -> now.messages.any { it.text.toString() == s.text.toString() } }
            render(); NotifStore.markRead(now)
        }
    }

    private fun render() {
        val i = item ?: return
        name.text = i.title.ifEmpty { host.appName(i.pkg) }; app.text = host.appName(i.pkg)
        body.removeAllViews()
        i.bigPicture?.let { b -> body.addView(ImageView(context).apply { setImageBitmap(b); adjustViewBounds = true }, lp(MATCH, WRAP).apply { bottomMargin = dp(12) }) }
        var last: String? = null
        (i.messages + sent).forEach { m ->
            val mine = m.sender == null
            if (!mine && !m.sender.isNullOrEmpty() && m.sender != last && m.sender != i.title) body.addView(context.label(m.sender!!, 12f, Ui.INK2, Ui.medium).apply { setPadding(dp(2), dp(8), 0, dp(2)) })
            last = m.sender
            body.addView(context.label(m.text, 16f, Ui.INK).apply {
                setLineSpacing(0f, 1.1f); setPadding(dp(14), dp(10), dp(14), dp(10)); setTextIsSelectable(true)
                background = android.graphics.drawable.GradientDrawable().apply { setColor(if (mine) Ui.MINE else Ui.THEIRS); cornerRadius = dp(2).toFloat() }
            }, lp(WRAP, WRAP).apply { gravity = if (mine) Gravity.END else Gravity.START; topMargin = dp(6); if (mine) marginStart = dp(48) else marginEnd = dp(48) })
        }
        actions.removeAllViews(); actions.visibility = if (i.actions.isEmpty()) GONE else VISIBLE
        if (i.actions.isNotEmpty()) actions.addView(actionStrip(context, i))
        val answer = i.reply != null; replyBar.visibility = if (answer) VISIBLE else GONE; bar.visibility = if (answer) GONE else VISIBLE
        body.setPadding(dp(10), dp(10), dp(10), dp(if (answer) 10 else ActionBar.HEIGHT + ActionBar.RISE + 6))
        // Not fullScroll: that also moves the cursor out of the reply box, and typing would go nowhere.
        scroll.post { scroll.scrollTo(0, body.height) }
    }

    private fun send() {
        val i = item ?: return; val t = input.text.toString().trim(); if (t.isEmpty()) return
        if (NotifStore.reply(context, i, t)) { sent += Msg(null, t, System.currentTimeMillis()); input.setText(""); render() }
        else Toast.makeText(context, "That app closed the reply. Open it to send.", Toast.LENGTH_LONG).show()
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { sx = e.rawX; sy = e.rawY; onActions = actions.visibility == VISIBLE && e.y >= actions.top && e.y <= actions.bottom }
        // Claim every sideways drag so the launcher doesn't change pages underneath an open message.
        return e.actionMasked == MotionEvent.ACTION_MOVE && abs(e.rawX - sx) > slop && abs(e.rawX - sx) > abs(e.rawY - sy) * 1.5f && !onActions
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> { parent.requestDisallowInterceptTouchEvent(true); translationX = (e.rawX - sx - slop).coerceAtLeast(0f) }
            MotionEvent.ACTION_UP -> if (translationX > width * .3f) close() else animate().translationX(0f).setDuration(140).setListener(null).start()
            MotionEvent.ACTION_CANCEL -> animate().translationX(0f).setDuration(140).setListener(null).start()
        }
        return true
    }
}
