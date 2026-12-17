package ca.itsraiden.bramble.messenger

import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.graphics.drawable.Icon
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import org.json.JSONObject
import org.mozilla.geckoview.*
import org.mozilla.geckoview.GeckoSession.NavigationDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import kotlin.concurrent.thread

/** What's on screen, as look.js reports it. */
data class Screen(val name: String = "other", val title: String = "", val canSend: Boolean = false) {
    val linked get() = name in setOf("list", "chat", "new")
}

/**
 * The one page behind Messenger. It outlives the screen: with the app closed it stays open in the background, which is how
 * messages keep arriving. Google links it to your phone itself, exactly as it would a browser on a computer.
 */
@SuppressLint("StaticFieldLeak") // the application context only
object Link {
    const val MESSAGES = "messages"; const val STATUS = "link"; private const val TAG = "Messenger"
    private lateinit var app: Context
    private var runtime: GeckoRuntime? = null
    var session: GeckoSession? = null; private set
    var screen = Screen(); private set
    var here: String? = null; private set
    private var canBack = false
    private var port: WebExtension.Port? = null
    private var showing = false
    /** The screen, while there is one. */
    var host: Host? = null
    private val main = Handler(Looper.getMainLooper())
    private val shown = HashMap<String, WebNotification>()

    interface Host {
        fun changed(s: Screen)
        fun loading(on: Boolean)
        fun failed(on: Boolean)
        /** The page was replaced, so the view has to take the new one. */
        fun attach(s: GeckoSession)
        fun pickFiles(many: Boolean, types: Array<String>, done: (List<android.net.Uri>) -> Unit)
        fun ask(title: String?, text: String?, done: (Boolean) -> Unit)
    }

    fun start(c: Context) {
        if (runtime != null) { if (session == null) open(); return }
        app = c.applicationContext
        val r = GeckoRuntime.create(app, GeckoRuntimeSettings.Builder().consoleOutput(false).remoteDebuggingEnabled(false).aboutConfigEnabled(false)
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_LIGHT).build())
        runtime = r
        r.webNotificationDelegate = object : WebNotificationDelegate {
            override fun onShowNotification(n: WebNotification) = post(n)
            override fun onCloseNotification(n: WebNotification) { main.post { shown.remove(n.tag); notes().cancel(n.tag, 1) } }
        }
        r.webExtensionController.ensureBuiltIn("resource://android/assets/look/", "look@messenger.bramble").accept(
            { e -> main.post { e?.setMessageDelegate(talk, "messenger"); open() } },
            { x -> Log.e(TAG, "The look did not load", x); main.post { open() } })
    }

    private val talk = object : WebExtension.MessageDelegate {
        override fun onConnect(p: WebExtension.Port) {
            port = p
            p.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(m: Any, from: WebExtension.Port) {
                    val j = m as? JSONObject ?: return
                    set(Screen(j.optString("screen", "other"), j.optString("title"), j.optBoolean("canSend")))
                }
                override fun onDisconnect(from: WebExtension.Port) { if (port === from) port = null }
            })
        }
    }

    private fun set(s: Screen) {
        if (s == screen) return
        val was = screen; screen = s
        app.getSharedPreferences("link", 0).edit().putBoolean("linked", if (s.linked) true else if (s.name == "signin" || s.name == "pairing") false else wasLinked(app)).apply()
        if (s.linked != was.linked) LinkService.update(app)
        host?.changed(s)
    }
    fun wasLinked(c: Context) = c.getSharedPreferences("link", 0).getBoolean("linked", false)

    private fun open() {
        val s = GeckoSession(GeckoSessionSettings.Builder()
            // Messages for web is for computers: this is Firefox's ordinary "Desktop site" switch, kept to the phone's own width.
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP).viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .suspendMediaWhenInactive(true).allowJavascript(true).build())
        s.navigationDelegate = object : NavigationDelegate {
            override fun onLocationChange(g: GeckoSession, url: String?, perms: MutableList<ContentPermission>, user: Boolean) {
                here = url
                if (url != null && Places.isSignIn(url)) set(Screen("google"))
            }
            override fun onCanGoBack(g: GeckoSession, can: Boolean) { canBack = can }
            override fun onLoadRequest(g: GeckoSession, r: NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
                if (r.target != NavigationDelegate.TARGET_WINDOW_NEW && Places.stays(r.uri, here)) return GeckoResult.allow()
                if (r.hasUserGesture) outside(r.uri)
                return GeckoResult.deny()
            }
            override fun onNewSession(g: GeckoSession, uri: String): GeckoResult<GeckoSession>? { outside(uri); return null }
            override fun onLoadError(g: GeckoSession, uri: String?, e: WebRequestError): GeckoResult<String>? { host?.failed(true); retryLater(); return null }
        }
        s.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(g: GeckoSession, url: String) { host?.loading(true); host?.failed(false) }
            override fun onPageStop(g: GeckoSession, ok: Boolean) { host?.loading(false); if (ok) tries = 0 }
        }
        s.permissionDelegate = object : PermissionDelegate {
            override fun onContentPermissionRequest(g: GeckoSession, p: ContentPermission): GeckoResult<Int> {
                val ok = Places.isMessages(p.uri) && p.permission in setOf(PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION, PermissionDelegate.PERMISSION_PERSISTENT_STORAGE)
                return GeckoResult.fromValue(if (ok) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY)
            }
        }
        s.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCrash(g: GeckoSession) = renew()
            override fun onKill(g: GeckoSession) = renew()
            override fun onExternalResponse(g: GeckoSession, r: WebResponse) = save(r)
        }
        s.promptDelegate = Prompts
        s.open(runtime!!); session = s
        s.setPriorityHint(GeckoSession.PRIORITY_HIGH); visible(showing)
        host?.attach(s); s.loadUri(Places.HOME)
    }

    /** Android or a crash took the page away. Put it back. */
    private fun renew() = main.post { runCatching { session?.close() }; session = null; port = null; screen = Screen(); open() }.let { }
    private var tries = 0
    private fun retryLater() { main.postDelayed({ if (!showing) session?.reload() }, minOf(15 * 60_000L, 20_000L shl minOf(tries++, 6))) }

    /** Hidden, the page knows it: that's what makes it send notifications instead of assuming you're reading. */
    fun visible(on: Boolean) { showing = on; session?.run { setActive(on); setFocused(on) }; if (on) { shown.keys.forEach { notes().cancel(it, 1) } } }
    fun press(what: String) { port?.postMessage(JSONObject().put("press", what)) }
    fun signIn() { session?.loadUri(Places.SIGN_IN) }
    fun reload() { session?.let { if (here == null || !Places.isMessages(here!!)) it.loadUri(Places.HOME) else it.reload() } }
    /** Answers whether there was anywhere to go back to inside the page. */
    fun back(): Boolean {
        if (screen.name == "list" || screen.name == "signin" || !canBack) return false
        session?.goBack(); return true
    }

    fun outside(url: String) {
        if (!Places.opensOutside(url)) return
        try { app.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {}
    }

    private fun notes() = app.getSystemService(NotificationManager::class.java)
    fun channels(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
        NotificationChannel(MESSAGES, c.getString(R.string.channel_messages), NotificationManager.IMPORTANCE_HIGH),
        NotificationChannel(STATUS, c.getString(R.string.channel_link), NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) }))

    /** A message came in. The Hub shows it like any other. */
    private fun post(n: WebNotification) { main.post {
        if (n.source?.let { Places.isMessages(it) } == false) return@post
        if (shown.size > 40) shown.clear()
        shown[n.tag] = n; channels(app)
        val who = Person.Builder().setName(n.title?.ifBlank { null } ?: app.getString(R.string.app)).build()
        notes().notify(n.tag, 1, Notification.Builder(app, MESSAGES).setSmallIcon(R.drawable.ic_note).setColor(0xFF0092CC.toInt())
            .setStyle(Notification.MessagingStyle(Person.Builder().setName("Me").build()).addMessage(n.text.orEmpty(), System.currentTimeMillis(), who))
            .setCategory(Notification.CATEGORY_MESSAGE).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(app, n.tag.hashCode(), Intent(app, MessengerActivity::class.java).setAction("open").putExtra("tag", n.tag), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
    } }
    /** Opens the chat a notification was about, by letting the page handle the tap itself. */
    fun opened(tag: String) { shown.remove(tag)?.click() }

    private fun save(r: WebResponse) {
        val body = r.body ?: return
        if (r.uri.let { !Places.isMessages(it) && !it.startsWith("blob:https://messages.google.com") }) { body.close(); return }
        thread {
            val name = Regex("""filename\*?="?(?:UTF-8'')?([^";]+)""").find(r.headers["Content-Disposition"] ?: r.headers["content-disposition"] ?: "")?.groupValues?.get(1) ?: "Message attachment"
            val type = r.headers["Content-Type"] ?: r.headers["content-type"]
            val ok = runCatching {
                val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, name.replace(Regex("""[\\/:*?"<>|]"""), " ").takeLast(120)); if (type != null) put(MediaStore.Downloads.MIME_TYPE, type.substringBefore(';').trim()); put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS) }
                val to = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
                body.use { i -> app.contentResolver.openOutputStream(to)!!.use { i.copyTo(it) } }
            }.isSuccess
            main.post { Toast.makeText(app, if (ok) R.string.saved else R.string.not_saved, Toast.LENGTH_SHORT).show() }
        }
    }

    /** What the page asks for through the browser: files to attach, and yes-or-no questions. */
    private object Prompts : GeckoSession.PromptDelegate {
        override fun onFilePrompt(g: GeckoSession, p: GeckoSession.PromptDelegate.FilePrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
            val h = host ?: return GeckoResult.fromValue(p.dismiss()); val out = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            h.pickFiles(p.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE, p.mimeTypes ?: emptyArray()) { l -> out.complete(if (l.isEmpty()) p.dismiss() else p.confirm(app, l.toTypedArray())) }
            return out
        }
        override fun onAlertPrompt(g: GeckoSession, p: GeckoSession.PromptDelegate.AlertPrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
            val h = host ?: return GeckoResult.fromValue(p.dismiss()); val out = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            h.ask(p.title, p.message) { out.complete(p.dismiss()) }; return out
        }
        override fun onButtonPrompt(g: GeckoSession, p: GeckoSession.PromptDelegate.ButtonPrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
            val h = host ?: return GeckoResult.fromValue(p.dismiss()); val out = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            h.ask(p.title, p.message) { yes -> out.complete(p.confirm(if (yes) GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE else GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE)) }; return out
        }
    }
}

/** Keeps the page open while Messenger is closed, and says whether the phone is linked. */
class LinkService : Service() {
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        Link.channels(this); startForeground(7, note(this)); Link.start(this); return START_STICKY
    }
    companion object {
        private fun note(c: Context): Notification = Notification.Builder(c, Link.STATUS).setSmallIcon(R.drawable.ic_note).setOngoing(true).setShowWhen(false)
            .setContentTitle(c.getString(if (Link.screen.linked) R.string.status_on else if (Link.wasLinked(c)) R.string.status_wait else R.string.status_off))
            .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MessengerActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
        /** Only worth running once a phone has been linked. */
        fun update(c: Context) {
            val i = Intent(c, LinkService::class.java)
            if (Link.wasLinked(c)) runCatching { c.startForegroundService(i) } else c.stopService(i)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (Link.wasLinked(c)) LinkService.update(c) }
}
