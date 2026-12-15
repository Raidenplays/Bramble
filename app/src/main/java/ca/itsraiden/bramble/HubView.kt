package ca.itsraiden.bramble

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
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
class HubView(ctx: Context, private val host: HubHost) : FrameLayout(ctx) {
    private val title = ctx.label("Hub", 24f, face = Ui.light, lines = 1)
    private val count = ctx.label("", 14f, Ui.ACCENT, Ui.medium)
    private val list = col(ctx)
    private val scroll = ScrollView(ctx).apply { addView(list, fl(MATCH, WRAP)); isFillViewport = true }
    private val detail = DetailPane(ctx, host) { closeDetail() }
    private var filter: String? = null
    private var dirty = true
    private val onChange = { refresh() }
    val detailOpen get() = detail.visibility == VISIBLE

    init {
        setBackgroundColor(Ui.BG); isClickable = true
        val main = col(ctx)
        main.addView(row(ctx).apply {
            setPadding(dp(16), 0, dp(16), 0)
            addView(title, lp(0, WRAP, 1f)); addView(count)
        }, lp(MATCH, dp(60)))
        main.addView(View(ctx).apply { setBackgroundColor(Ui.ACCENT) }, lp(MATCH, dp(2)))
        main.addView(scroll, lp(MATCH, 0, 1f))
        main.addView(row(ctx).apply {
            setBackgroundColor(Ui.SURFACE)
            addView(ctx.icon(R.drawable.i_menu, "Filter by app") { pickFilter() }, lp(0, dp(Ui.BAR), 1f))
            addView(ctx.icon(R.drawable.i_check, "Mark all read") { NotifStore.markAllRead() }, lp(0, dp(Ui.BAR), 1f))
            addView(ctx.icon(R.drawable.i_clear, "Clear all") { NotifStore.clear(filter) }, lp(0, dp(Ui.BAR), 1f))
            addView(ctx.icon(R.drawable.i_home, "Home") { host.leaveHub() }, lp(0, dp(Ui.BAR), 1f))
        }, lp(MATCH, dp(Ui.BAR)))
        addView(main, fl(MATCH, MATCH))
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
        val shown = all.filter { filter == null || it.pkg == filter }
        title.text = filter?.let(host::appName) ?: "Hub"
        val n = shown.count(NotifStore::unread)
        count.text = if (n > 0) "$n unread" else ""
        list.removeAllViews()
        if (!NotifService.allowed(context) && NotifStore.backend == null) { list.addView(setupCard()); return }
        if (shown.isEmpty()) {
            list.gravity = Gravity.CENTER
            list.addView(context.label("You're all caught up", 18f, Ui.DIM, Ui.light).apply { gravity = Gravity.CENTER })
            return
        }
        list.gravity = Gravity.TOP
        section("Ongoing", shown.filter { it.ongoing })
        val rest = shown.filter { !it.ongoing }
        section("Priority", rest.filter { it.pkg in NotifStore.priority })
        rest.filter { it.pkg !in NotifStore.priority }.groupBy { day(it.time) }.forEach { (d, l) -> section(d, l) }
        if (detailOpen) detail.sync()
    }

    private fun section(name: String, items: List<HubItem>) {
        if (items.isEmpty()) return
        list.addView(context.label(name, 13f, Ui.DIM, Ui.medium).apply {
            setPadding(dp(16), 0, dp(16), 0); gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Ui.SURFACE)
        }, lp(MATCH, dp(30)))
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
        addView(context.label("Connect the Hub", 24f, face = Ui.light))
        addView(context.label("Turn on notification access for Bramble and everything that reaches your phone will land here.\n\nIf the switch is greyed out, open App info, tap the three dots at the top, and choose \"Allow restricted settings\". Then come back and try again.", 15f, Ui.DIM)
            .apply { setPadding(0, dp(12), 0, dp(24)); setLineSpacing(0f, 1.15f) })
        addView(button("Turn on access", true) { host.openNotificationAccess() }, lp(MATCH, dp(48)))
        addView(button("App info", false) { context.startActivity(Sys.appInfo(context.packageName)) }, lp(MATCH, dp(48)).apply { topMargin = dp(10) })
    }

    private fun button(t: String, primary: Boolean, run: () -> Unit) = context.label(t, 16f, face = Ui.medium).apply {
        gravity = Gravity.CENTER; background = Ui.pressable(if (primary) 0xFF0A7FB0.toInt() else Ui.RAISED, dp(4).toFloat()); setOnClickListener { run() }
    }

    private fun pickFilter() {
        val all = NotifStore.visible()
        host.menu("Show in Hub", listOf(MenuItem(R.drawable.i_hub, "Everything", filter == null) { filter = null; rebuild() }) +
            all.groupBy { it.pkg }.toList().sortedBy { host.appName(it.first).lowercase() }.map { (p, l) ->
                val n = l.count(NotifStore::unread)
                MenuItem(if (p in NotifStore.priority) R.drawable.i_star else if (p in NotifStore.muted) R.drawable.i_mute else R.drawable.i_bell,
                    host.appName(p) + if (n > 0) "  ($n)" else "", filter == p) { filter = p; rebuild() }
            })
    }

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

    private fun openInApp(i: HubItem) { if (!NotifStore.open(context, i)) host.launch(i.pkg) }

    fun openItem(i: HubItem) {
        // Anything with more to read or reply to opens here. The rest goes straight to its app.
        if (i.reply == null && i.messages.size < 2 && i.text.length < 60 && i.bigPicture == null && i.actions.isEmpty()) { openInApp(i); return }
        NotifStore.markRead(i); detail.show(i)
        detail.visibility = VISIBLE; detail.translationX = width.toFloat()
        detail.animate().translationX(0f).setDuration(200).setListener(null).start()
    }

    fun closeDetail() {
        if (!detailOpen) return
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
        detail.animate().translationX(width.toFloat()).setDuration(160).setListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(a: Animator) { detail.visibility = GONE }
        }).start()
    }

    fun shut() { detail.animate().cancel(); detail.visibility = GONE; filter = null; scroll.scrollTo(0, 0); refresh() }

    private fun avatar(i: HubItem, size: Int) = ImageView(context).apply {
        val d = runCatching { i.picture?.loadDrawable(context) }.getOrNull() ?: host.appIcon(i.pkg)
        setImageDrawable(d); scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(4).toFloat()) }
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
                addView(context.label(i.title.ifEmpty { host.appName(i.pkg) }, 16f, lines = 1))
                if (i.chronoSince != null) addView(Chronometer(context).apply {
                    base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - i.chronoSince); textSize = 14f; setTextColor(Ui.ACCENT); start()
                }) else if (i.text.isNotEmpty()) addView(context.label(i.text, 14f, Ui.DIM, lines = 1))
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
        r.addView(context.icon(R.drawable.i_prev, "Previous", pad = 10) { t.skipToPrevious() }, lp(dp(44), dp(48)))
        val pp = context.icon(if (playing) R.drawable.i_pause else R.drawable.i_play, "Play or pause", pad = 8) { if (playing) t.pause() else t.play() }
        r.addView(pp, lp(dp(44), dp(48)))
        r.addView(context.icon(R.drawable.i_next, "Next", pad = 10) { t.skipToNext() }, lp(dp(44), dp(48)))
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
        private val card = row(context).apply { background = Ui.pressable(Ui.BG); setPadding(dp(16), dp(12), dp(16), dp(12)) }
        private var sx = 0f; private var sy = 0f; private var swiping = false
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var vt: VelocityTracker? = null

        init {
            setBackgroundColor(0xFF7A1F19.toInt())
            addView(context.icon(R.drawable.i_trash, "", pad = 0), fl(dp(24), dp(24), Gravity.CENTER_VERTICAL or Gravity.START).apply { marginStart = dp(20) })
            card.addView(avatar(item, 40))
            card.addView(col(context).apply {
                setPadding(dp(14), 0, 0, 0)
                addView(row(context).apply {
                    addView(context.label(item.title.ifEmpty { host.appName(item.pkg) }, 16f, face = if (unread) Typeface.DEFAULT_BOLD else Typeface.DEFAULT, lines = 1), lp(0, WRAP, 1f))
                    addView(context.label(DateFormat.getTimeFormat(context).format(item.time), 12f, if (unread) Ui.ACCENT else Ui.DIM).apply { setPadding(dp(8), 0, 0, 0) })
                })
                addView(row(context).apply {
                    addView(context.label(item.text, 14f, if (unread) 0xFFD5DADD.toInt() else Ui.DIM, lines = 1), lp(0, WRAP, 1f))
                    addView(ImageView(context).apply { setImageDrawable(host.appIcon(item.pkg)); contentDescription = host.appName(item.pkg) }, lp(dp(16), dp(16)).apply { marginStart = dp(8) })
                }, lp(MATCH, WRAP).apply { topMargin = dp(2) })
            }, lp(0, WRAP, 1f))
            addView(card, fl(MATCH, WRAP))
            addView(View(context).apply { setBackgroundColor(Ui.LINE) }, fl(MATCH, 1, Gravity.BOTTOM))
            card.setOnClickListener { openItem(item) }
            card.setOnLongClickListener { itemMenu(item); true }
        }

        override fun dispatchDraw(c: Canvas) { super.dispatchDraw(c); if (unread) Ui.spark(c, dp(8).toFloat() + card.translationX, dp(20).toFloat(), dp(4).toFloat()) }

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
            addView(c.label(a.title ?: "", 14f, Ui.ACCENT, Ui.medium, 1).apply {
                gravity = Gravity.CENTER; setPadding(dp(16), 0, dp(16), 0); background = Ui.pressable(Ui.RAISED, dp(4).toFloat())
                setOnClickListener { a.actionIntent?.let { p -> NotifStore.markRead(i); NotifStore.fire(c, p) } }
            }, lp(WRAP, dp(40)).apply { marginEnd = dp(8) })
        }
    })
}

/** One conversation or long notification, with replies. Drag right to go back to the list. */
class DetailPane(ctx: Context, private val host: HubHost, private val close: () -> Unit) : FrameLayout(ctx) {
    private val name = ctx.label("", 18f, lines = 1); private val app = ctx.label("", 13f, Ui.DIM, lines = 1)
    private val body = col(ctx).apply { setPadding(dp(16), dp(16), dp(16), dp(16)) }
    private val scroll = ScrollView(ctx).apply { addView(body, fl(MATCH, WRAP)) }
    private val actions = FrameLayout(ctx).apply { setPadding(dp(16), dp(8), dp(16), dp(8)) }
    private val input = EditText(ctx).apply {
        hint = "Reply"; setHintTextColor(Ui.DIM); setTextColor(Ui.TEXT); textSize = 16f; maxLines = 5
        background = Ui.pressable(Ui.RAISED, dp(4).toFloat()); setPadding(dp(14), dp(10), dp(14), dp(10))
        inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES or EditorInfo.TYPE_TEXT_FLAG_AUTO_CORRECT or EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE
    }
    private val replyBar = row(ctx)
    private var item: HubItem? = null
    private val sent = ArrayList<Msg>()
    private var sx = 0f; private var sy = 0f; private var onActions = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    init {
        setBackgroundColor(Ui.BG); isClickable = true
        replyBar.apply {
            setBackgroundColor(Ui.SURFACE); setPadding(dp(12), dp(8), dp(4), dp(8))
            addView(input, lp(0, WRAP, 1f))
            addView(ctx.icon(R.drawable.i_send, "Send", Ui.ACCENT, 12) { send() }, lp(dp(48), dp(48)))
        }
        addView(col(ctx).apply {
            addView(row(ctx).apply {
                setBackgroundColor(Ui.SURFACE)
                addView(ctx.icon(R.drawable.i_back, "Back") { close() }, lp(dp(56), dp(60)))
                addView(col(ctx).apply { addView(name); addView(app) }, lp(0, WRAP, 1f))
                addView(ctx.icon(R.drawable.i_open, "Open in app") { item?.let { if (!NotifStore.open(ctx, it)) host.launch(it.pkg) } }, lp(dp(56), dp(60)))
                addView(ctx.icon(R.drawable.i_trash, "Dismiss") { item?.let { NotifStore.dismiss(it) }; close() }, lp(dp(56), dp(60)))
            }, lp(MATCH, dp(60)))
            addView(scroll, lp(MATCH, 0, 1f)); addView(actions, lp(MATCH, WRAP)); addView(replyBar, lp(MATCH, WRAP))
        }, fl(MATCH, MATCH))
    }

    fun show(i: HubItem) { if (item?.key != i.key) { sent.clear(); input.setText("") }; item = i; render() }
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
            if (!mine && m.sender!!.isNotEmpty() && m.sender != last && m.sender != i.title) body.addView(context.label(m.sender, 12f, Ui.DIM, Ui.medium).apply { setPadding(dp(2), dp(8), 0, dp(2)) })
            last = m.sender
            body.addView(context.label(m.text, 16f).apply {
                setLineSpacing(0f, 1.1f); setPadding(dp(14), dp(10), dp(14), dp(10)); setTextIsSelectable(true)
                background = android.graphics.drawable.GradientDrawable().apply { setColor(if (mine) 0xFF0B668F.toInt() else Ui.RAISED); cornerRadius = dp(4).toFloat() }
            }, lp(WRAP, WRAP).apply { gravity = if (mine) Gravity.END else Gravity.START; topMargin = dp(6); if (mine) marginStart = dp(48) else marginEnd = dp(48) })
        }
        actions.removeAllViews(); actions.visibility = if (i.actions.isEmpty()) GONE else VISIBLE
        if (i.actions.isNotEmpty()) actions.addView(actionStrip(context, i))
        replyBar.visibility = if (i.reply != null) VISIBLE else GONE
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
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
