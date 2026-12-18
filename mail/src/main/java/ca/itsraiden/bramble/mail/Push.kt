package ca.itsraiden.bramble.mail

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import javax.mail.event.MessageCountAdapter
import javax.mail.event.MessageCountEvent

/** Keeps a line open to each inbox, so mail arrives the moment it's sent, as it did on a BlackBerry. Bluesky is asked every few minutes. */
class Push : Service() {
    private val waits = HashMap<Long, Wait>(); private val ui = Handler(Looper.getMainLooper())
    private val net = object : ConnectivityManager.NetworkCallback() { override fun onAvailable(n: Network) { ui.post { waits.values.forEach { it.again() }; Post.checkAll(true) } } }
    private val sky = object : Runnable { override fun run() { if (getSystemService(PowerManager::class.java).isInteractive) Sky.checkAll(); ui.postDelayed(this, 3 * 60_000L) } }
    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); Post.init(this); Notes.start(this); runCatching { getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(net) }; ui.postDelayed(sky, 20_000) }
    override fun onDestroy() { ui.removeCallbacks(sky); runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(net) }; waits.values.forEach { it.end() }; waits.clear(); super.onDestroy() }
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        Notes.channels(this); val n = Notification.Builder(this, Notes.LINE).setSmallIcon(R.drawable.m_open).setOngoing(true).setShowWhen(false).setContentTitle("Waiting for new mail").setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MailActivity::class.java).setAction(MailActivity.LIST), PendingIntent.FLAG_IMMUTABLE)).build()
        if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(3, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(3, n)
        val now = Post.db.accounts(); if (now.isEmpty() && Post.db.skies().isEmpty()) { stopSelf(); return START_NOT_STICKY }
        val want = now.filter { it.trouble != "password" }.map { it.id }; (waits.keys - want.toSet()).forEach { waits.remove(it)?.end() }; want.forEach { a -> waits.getOrPut(a) { Wait(this, a).also { it.start() } } }
        if (i?.action == TICK) { waits.values.forEach { it.poke() }; Post.checkAll(true); Sky.checkAll() }
        tick(this); return START_STICKY
    }
    companion object {
        private const val TICK = "tick"
        fun start(c: Context) { Post.init(c); Notes.start(c); if (Post.db.accounts().isNotEmpty() || Post.db.skies().isNotEmpty()) runCatching { c.startForegroundService(Intent(c, Push::class.java)) } }
        /** The network forgets about a quiet line after a while, and a sleeping phone doesn't notice. So now and then it's tried. */
        private fun tick(c: Context) = c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + 14 * 60_000L, PendingIntent.getForegroundService(c, 1, Intent(c, Push::class.java).setAction(TICK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }
}
class Boot : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Push.start(c) }

/** One open line. Without IDLE on the other end it looks every few minutes instead. */
class Wait(c: Context, private val account: Long) : Thread("wait-$account") {
    private val awake = c.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bramble:mail").apply { setReferenceCounted(false) }
    @Volatile private var on = true; @Volatile private var store: IMAPStore? = null; @Volatile private var box: IMAPFolder? = null; private val bell = Object()
    init { isDaemon = true }
    fun end() { on = false; again(); val s = store; Thread { runCatching { s?.close() } }.start() }
    /** Stops waiting between tries. */
    fun again() = synchronized(bell) { bell.notifyAll() }
    /** Breaks off and starts listening again, which also shows whether the line still works. */
    fun poke() { val f = box ?: return again(); Thread { runCatching { f.doCommand { p -> p.simpleCommand("NOOP", null); null } }.onFailure { runCatching { store?.close() } } }.start() }
    private fun look() { awake.acquire(60_000); Post.check(account, quiet = true) { runCatching { awake.release() } } }
    override fun run() {
        var fails = 0
        while (on) {
            try {
                val s = Post.desk(account).line.another(); store = s; val f = s.getFolder("INBOX") as IMAPFolder; f.open(javax.mail.Folder.READ_ONLY); box = f; fails = 0
                f.addMessageCountListener(object : MessageCountAdapter() { override fun messagesAdded(e: MessageCountEvent) = look(); override fun messagesRemoved(e: MessageCountEvent) = look() })
                // Something may have come in while nobody was listening.
                look(); if (!s.hasCapability("IDLE")) { while (on && f.isOpen) { pause(5 * 60_000L); f.messageCount } } else while (on && f.isOpen) f.idle(true)
            } catch (e: Throwable) { if (Post.refused(e)) { Post.db.trouble(account, "password"); Post.changed(); Notes.password(account); on = false } }
            box = null; runCatching { store?.close() }; store = null
            if (on) pause(minOf(10 * 60_000L, 5_000L shl minOf(fails++, 7)))
        }
    }
    private fun pause(ms: Long) = synchronized(bell) { if (on) bell.wait(ms) }
}
