package ca.itsraiden.bramble

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.graphics.Canvas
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
import java.util.Calendar
import kotlin.math.abs

/** The Hub: every notification in one list. It only depends on [HubHost], so it isn't tied to the launcher. */
private const val BARH = 54
private const val PEEK = 52

class HubView(ctx: Context, private val host: HubHost) : FrameLayout(ctx) {
    private val title = ctx.label("Hub", if (ctx.square) 17f else 19f, -1, Ui.regular, lines = 1)
    private val count = ctx.label("", 15f, -1, Ui.medium)
    private val list = col(ctx)
    private val scroll = ScrollView(ctx).apply { addView(list, fl(MATCH, WRAP)); isFillViewport = true }
    private val detail = DetailPane(ctx, host) { closeDetail() }
    private val main = col(ctx); private val accounts = col(ctx); private val cover = View(ctx)
    val drawerOpen get() = cover.visibility == VISIBLE
    private var filter: String? = null
    /** 0 everything, 1 unread, 2 priority */
    private var only = 0
    private var dirty = true
    private val onChange = { refresh() }
    val detailOpen get() = detail.visibility == VISIBLE

    init {
        setBackgroundColor(Ui.BG); isClickable = true
        main.addView(row(ctx).apply {
            background = Ui.titleBar(); setPadding(dp(14), 0, 0, 0)
            addView(title, lp(0, WRAP, 1f)); addView(count)
            addView(ctx.icon(R.drawable.i_down, "Show", -1, 13) { pickView() }, lp(dp(46), MATCH))
        }, lp(MATCH, dp(if (ctx.square) 42 else 50)))
        main.addView(scroll, lp(MATCH, 0, 1f))
        main.addView(row(ctx).apply {
            background = Ui.actionBar()
            addView(ctx.icon(R.drawable.i_menu, "Accounts", pad = 14) { if (drawerOpen) closeDrawer() else openDrawer() }, lp(dp(54), MATCH))
            addView(ctx.action(R.drawable.i_hub, "Hub", true) { filter = null; only = 0; scroll.smoothScrollTo(0, 0); rebuild() }, lp(0, MATCH, 1f))
            addView(ctx.action(R.drawable.i_search, "Search") { host.search() }, lp(0, MATCH, 1f))
            addView(ctx.action(R.drawable.i_edit, "Compose") { compose() }, lp(0, MATCH, 1f))
            addView(ctx.icon(R.drawable.i_more, "More", pad = 14) { more() }, lp(dp(54), MATCH))
        }, lp(MATCH, dp(BARH)))
        addView(ScrollView(ctx).apply { setBackgroundColor(0xFF050505.toInt()); addView(accounts, fl(MATCH, WRAP)) }, fl(MATCH, MATCH).apply { marginEnd = dp(PEEK) })
        main.setBackgroundColor(Ui.PAPER); addView(main, fl(MATCH, MATCH))
        cover.setBackgroundColor(0x73000000); cover.setOnClickListener { closeDrawer() }; cover.visibility = GONE; addView(cover, fl(MATCH, MATCH))
        detail.visibility = GONE
        addView(detail, fl(MATCH, MATCH))
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); NotifStore.listen(onChange); refresh() }
    override fun onDetachedFromWindow() { NotifStore.unlisten(onChange); super.onDetachedFromWindow() }

    /** Batches bursts of updates into one rebuild per frame. */
    private fun refresh() { dirty = true; post { if (dirty) { dirty = false; rebuild() } } }

    fun rebuild() {
        val all = NotifStore.visible()
        if (filter != null && all.none { it.pkg == filter }) filter = null
        val shown = all.filter { (filter == null || it.pkg == filter) && (only == 0 || only == 1 && NotifStore.unread(it) || only == 2 && it.pkg in NotifStore.priority) }
        title.text = filter?.let(host::appName) ?: arrayOf("Hub", "Unread", "Priority")[only]
        val n = shown.count(NotifStore::unread)
        count.text = if (n > 0) "$n" else ""; count.contentDescription = "$n unread"
        list.removeAllViews(); order.clear()
        if (!NotifService.allowed(context) && NotifStore.backend == null) { list.addView(setupCard()); return }
        if (shown.isEmpty()) {
            list.gravity = Gravity.CENTER
            list.addView(context.label(if (only == 0) "You're all caught up" else "Nothing here", 18f, Ui.INK2, Ui.light).apply { gravity = Gravity.CENTER })
            return
        }
        list.gravity = Gravity.TOP; list.setPadding(0, 0, 0, dp(16))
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
        list.addView(context.label(name, 13.5f, Ui.INK, Ui.medium).apply { setPadding(dp(14), 0, dp(14), 0); gravity = Gravity.CENTER_VERTICAL }, lp(MATCH, dp(25)))
        list.addView(line(context, Ui.ACCENT), lp(MATCH, dp(2)))
        items.forEach { list.addView(if (it.ongoing) ongoingRow(it) else HubRow(it), lp(MATCH, WRAP)) }
    }

    private fun day(t: Long): String {
        val a = Calendar.getInstance(); val b = Calendar.getInstance().apply { timeInMillis = t }
        fun same() = a[Calendar.YEAR] == b[Calendar.YEAR] && a[Calendar.DAY_OF_YEAR] == b[Calendar.DAY_OF_YEAR]
        if (same()) return "Today"
        a.add(Calendar.DAY_OF_YEAR, -1)
        return if (same()) "Yesterday" else DateUtils.formatDateTime(context, t, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE)
    }

    private fun setupCard() = col(context).apply {
        setPadding(dp(24), dp(40), dp(24), dp(24))
        addView(context.label("Connect the Hub", 24f, Ui.INK, Ui.light))
        addView(context.label("Turn on notification access for Bramble and everything that reaches your phone will land here.\n\nIf the switch is greyed out, open App info, tap the three dots at the top, and choose \"Allow restricted settings\". Then come back and try again.", 15f, Ui.INK2)
            .apply { setPadding(0, dp(12), 0, dp(24)); setLineSpacing(0f, 1.15f) })
        addView(button("Turn on access", true) { host.openNotificationAccess() }, lp(MATCH, dp(48)))
        addView(button("App info", false) { context.startActivity(Sys.appInfo(context.packageName)) }, lp(MATCH, dp(48)).apply { topMargin = dp(10) })
    }

    private fun button(t: String, primary: Boolean, run: () -> Unit) = context.label(t, 16f, if (primary) -1 else Ui.INK, Ui.medium).apply {
        gravity = Gravity.CENTER; background = Ui.pressable(if (primary) Ui.BLUE else 0xFFE2E2E2.toInt(), dp(2).toFloat()); setOnClickListener { run() }
    }

    /** The list slides aside to show which apps are in here. */
    private fun openDrawer() {
        accounts.removeAllViews(); val all = NotifStore.visible()
        fun entry(name: String, icon: (ImageView) -> Unit, n: Int, on: Boolean, p: String?) {
            accounts.addView(row(context).apply {
                background = Ui.pressable(if (on) 0xFF0F9BDC.toInt() else 0); setPadding(0, 0, dp(12), 0)
                addView(col(context).apply {
                    gravity = Gravity.CENTER; addView(ImageView(context).also(icon), lp(dp(26), dp(26)))
                    if (n > 0) addView(context.label("$n", 11f, -1, Ui.medium).apply { setPadding(0, dp(3), 0, 0) }, lp(WRAP, WRAP))
                }, lp(dp(58), MATCH))
                addView(context.label(name, 18f, lines = 1), lp(0, WRAP, 1f))
                setOnClickListener { filter = p; only = 0; rebuild(); closeDrawer() }
            }, lp(MATCH, dp(56)))
            accounts.addView(line(context, 0xFF242424.toInt()), lp(MATCH, 1))
        }
        entry("Hub", { it.setImageResource(R.drawable.i_hub); it.setColorFilter(-1) }, all.count(NotifStore::unread), filter == null, null)
        all.groupBy { it.pkg }.toList().sortedBy { host.appName(it.first).lowercase() }.forEach { (p, l) -> entry(host.appName(p), { it.setImageDrawable(host.appIcon(p)) }, l.count(NotifStore::unread), filter == p, p) }
        cover.visibility = VISIBLE; val x = (width - dp(PEEK)).toFloat()
        main.animate().translationX(x).setDuration(180).setListener(null).start(); cover.translationX = x
    }
    fun closeDrawer() { cover.visibility = GONE; main.animate().translationX(0f).setDuration(160).start() }

    private fun pickView() = host.menu("Show", listOf(
        MenuItem(R.drawable.i_hub, "Everything", only == 0) { only = 0; rebuild() },
        MenuItem(R.drawable.i_bell, "Unread only", only == 1) { only = 1; rebuild() },
        MenuItem(R.drawable.i_star, "Priority only", only == 2) { only = 2; rebuild() }))

    private fun compose() = host.menu("Compose", listOf(
        MenuItem(R.drawable.i_hub, "Text message") { host.start(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))) },
        MenuItem(R.drawable.i_send, "Email") { host.start(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))) },
        MenuItem(R.drawable.i_phone, "Call") { host.start(Intent(Intent.ACTION_DIAL)) }))
    private fun more() = host.menu(title.text.toString(), listOfNotNull(
        MenuItem(R.drawable.i_home, "Home") { host.leaveHub() },
        MenuItem(R.drawable.i_check, "Mark all read") { NotifStore.markAllRead() },
        if (SystemFeed.now != null) null else MenuItem(R.drawable.i_settings, "Notification access") { host.openNotificationAccess() },
        if (!Powers.switcher(context)) null else MusicKeys.on(context).let { on -> MenuItem(R.drawable.i_volume, if (on) "Music shortcuts: on" else "Music shortcuts: off", on) { MusicKeys.set(context, !on) } },
        MenuItem(R.drawable.i_trash, "Clear all") { NotifStore.clear(filter) }))

    private fun itemMenu(i: HubItem) {
        buzz()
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

    private fun openInApp(i: HubItem) { if (NotifStore.open(context, i)) host.opened() else host.launch(i.pkg) }

    fun openItem(i: HubItem) {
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
        background = Ui.pressable(); setPadding(dp(16), dp(10), dp(8), dp(10))
        setOnClickListener { openInApp(i) }; setOnLongClickListener { itemMenu(i); true }
        val mc = i.media?.let { runCatching { MediaController(context, it) }.getOrNull() }
        addView(row(context).apply {
            val art = mc?.metadata?.let { it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART) }
            addView(avatar(i, if (mc != null) 52 else 40).apply { if (art != null) setImageBitmap(art) })
            addView(col(context).apply {
                setPadding(dp(14), 0, dp(8), 0)
                addView(context.label(i.title.ifEmpty { host.appName(i.pkg) }, 16f, Ui.INK, Ui.medium, 1))
                if (i.chronoSince != null) addView(Chronometer(context).apply {
                    base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - i.chronoSince); textSize = 14f; typeface = Ui.regular; setTextColor(Ui.BLUE); start()
                }) else if (i.text.isNotEmpty()) addView(context.label(i.text, 14f, Ui.INK2, lines = 1))
            }, lp(0, WRAP, 1f))
            if (mc != null) mediaButtons(this, mc)
        })
        if (i.progressMax > 0 || i.spinning) addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = i.spinning; max = i.progressMax; progress = i.progress
        }, lp(MATCH, dp(16)).apply { topMargin = dp(4); marginEnd = dp(8) })
        if (mc == null && i.actions.isNotEmpty()) addView(actionStrip(context, i), lp(MATCH, WRAP).apply { topMargin = dp(8) })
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
        private val card = row(context).apply { background = Ui.pressable(Ui.PAPER); setPadding(dp(12), dp(9), dp(12), dp(10)) }
        private var sx = 0f; private var sy = 0f; private var swiping = false
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var vt: VelocityTracker? = null

        init {
            setBackgroundColor(0xFF7A1F19.toInt())
            addView(context.icon(R.drawable.i_trash, "", pad = 0), fl(dp(24), dp(24), Gravity.CENTER_VERTICAL or Gravity.START).apply { marginStart = dp(20) })
            card.addView(ImageView(context).apply { setImageDrawable(host.appIcon(item.pkg)); contentDescription = host.appName(item.pkg) }, lp(dp(34), dp(34)))
            card.addView(col(context).apply {
                setPadding(dp(14), 0, 0, 0)
                addView(row(context).apply {
                    addView(context.label(item.title.ifEmpty { host.appName(item.pkg) }, 16.5f, Ui.INK, if (unread) Ui.medium else Ui.regular, 1), lp(0, WRAP, 1f))
                    addView(context.label(DateFormat.getTimeFormat(context).format(item.time), 12.5f, if (unread) Ui.BLUE else Ui.INK2).apply { setPadding(dp(8), 0, 0, 0) })
                })
                addView(row(context).apply {
                    addView(context.label(item.text, 14f, if (unread) 0xFF3C3C3C.toInt() else Ui.INK2, lines = 1), lp(0, WRAP, 1f))
                }, lp(MATCH, WRAP).apply { topMargin = dp(2) })
            }, lp(0, WRAP, 1f))
            addView(card, fl(MATCH, WRAP))
            addView(View(context).apply { setBackgroundColor(Ui.PLINE) }, fl(MATCH, 1, Gravity.BOTTOM))
            card.setOnClickListener { openItem(item) }
            card.setOnLongClickListener { itemMenu(item); true }
        }

        override fun dispatchDraw(c: Canvas) { super.dispatchDraw(c); if (unread) Ui.spark(c, dp(45).toFloat() + card.translationX, dp(12).toFloat(), dp(7).toFloat()) }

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
                gravity = Gravity.CENTER; setPadding(dp(16), 0, dp(16), 0); background = Ui.pressable(0xFFE8E8E8.toInt(), dp(2).toFloat())
                setOnClickListener { a.actionIntent?.let { p -> NotifStore.markRead(i); NotifStore.fire(c, p) } }
            }, lp(WRAP, dp(40)).apply { marginEnd = dp(8) })
        }
    })
}

/** One conversation or long notification, with replies. Drag right to go back to the list. */
class DetailPane(ctx: Context, private val host: HubHost, private val close: () -> Unit) : FrameLayout(ctx) {
    private val name = ctx.label("", 17f, -1, Ui.regular, 1); private val app = ctx.label("", 12f, 0xD9FFFFFF.toInt(), lines = 1)
    private val body = col(ctx).apply { setPadding(dp(16), dp(16), dp(16), dp(16)) }
    private val scroll = ScrollView(ctx).apply { addView(body, fl(MATCH, WRAP)) }
    private val actions = FrameLayout(ctx).apply { setPadding(dp(16), dp(8), dp(16), dp(8)) }
    private val input = EditText(ctx).apply {
        hint = "Reply"; setHintTextColor(0xFF8A8A8A.toInt()); setTextColor(Ui.INK); typeface = Ui.regular; textSize = 16f; maxLines = 5
        background = Ui.pressable(0xFFE8E8E8.toInt(), dp(2).toFloat()); setPadding(dp(14), dp(10), dp(14), dp(10))
        inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES or EditorInfo.TYPE_TEXT_FLAG_AUTO_CORRECT or EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE
    }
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
            setBackgroundColor(0xFFF1F1F1.toInt()); setPadding(dp(12), dp(8), dp(4), dp(8))
            addView(input, lp(0, WRAP, 1f))
            addView(ctx.icon(R.drawable.i_send, "Send", Ui.BLUE, 12) { send() }, lp(dp(48), dp(48)))
        }
        addView(col(ctx).apply {
            addView(col(ctx).apply { background = Ui.titleBar(); gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), 0, dp(14), 0); addView(name); addView(app) }, lp(MATCH, dp(if (ctx.square) 44 else 54)))
            addView(scroll, lp(MATCH, 0, 1f)); addView(actions, lp(MATCH, WRAP)); addView(replyBar, lp(MATCH, WRAP))
            addView(row(ctx).apply {
                background = Ui.actionBar()
                addView(ctx.icon(R.drawable.i_back, "Back", pad = 12) { close() }, lp(dp(54), MATCH)); addView(Slant(ctx), lp(dp(16), MATCH))
                addView(ctx.action(R.drawable.i_open, "Open") { item?.let { if (NotifStore.open(ctx, it)) host.opened() else host.launch(it.pkg) } }, lp(0, MATCH, 1f))
                addView(ctx.action(R.drawable.i_trash, "Dismiss") { item?.let { NotifStore.dismiss(it) }; close() }, lp(0, MATCH, 1f))
            }, lp(MATCH, dp(if (ctx.square) 46 else 54)))
        }, fl(MATCH, MATCH))
    }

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
            if (!mine && m.sender!!.isNotEmpty() && m.sender != last && m.sender != i.title) body.addView(context.label(m.sender, 12f, Ui.INK2, Ui.medium).apply { setPadding(dp(2), dp(8), 0, dp(2)) })
            last = m.sender
            body.addView(context.label(m.text, 16f, Ui.INK).apply {
                setLineSpacing(0f, 1.1f); setPadding(dp(14), dp(10), dp(14), dp(10)); setTextIsSelectable(true)
                background = android.graphics.drawable.GradientDrawable().apply { setColor(if (mine) 0xFFC5E5F6.toInt() else 0xFFE8E8E8.toInt()); cornerRadius = dp(2).toFloat() }
            }, lp(WRAP, WRAP).apply { gravity = if (mine) Gravity.END else Gravity.START; topMargin = dp(6); if (mine) marginStart = dp(48) else marginEnd = dp(48) })
        }
        actions.removeAllViews(); actions.visibility = if (i.actions.isEmpty()) GONE else VISIBLE
        if (i.actions.isNotEmpty()) actions.addView(actionStrip(context, i))
        replyBar.visibility = if (i.reply != null) VISIBLE else GONE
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
