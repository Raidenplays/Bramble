package ca.itsraiden.bramble.mail

import android.app.Activity
import android.app.AlertDialog
import android.content.*
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import ca.itsraiden.bramble.*
import ca.itsraiden.bramble.MenuItem
import ca.itsraiden.bramble.system.R
import java.io.File
import kotlin.concurrent.thread

/** Every page about mail and Bluesky. It has no icon of its own: the Hub opens it, and so does Accounts in Settings. */
class MailActivity : Activity() {
    private lateinit var root: FrameLayout; private lateinit var side: SideMenu; private val pages = ArrayList<Page>(); private val fresh = { pages.lastOrNull()?.fresh(); Unit }
    /** Tests can't draw web pages. */
    val webs get() = android.os.Build.FINGERPRINT != "robolectric"
    private var picked: ((List<Uri>) -> Unit)? = null; private var started: Microsoft.Started? = null

    override fun attachBaseContext(c: Context) { super.attachBaseContext(c); c.roomier()?.let(::applyOverrideConfiguration) }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); if ((c.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) != Ui.dark) recreate() }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Ui.init(this); Ui.follow(this); Post.init(this)
        root = FrameLayout(this); root.setBackgroundColor(Color.BLACK); side = SideMenu(this); val all = FrameLayout(this); all.setBackgroundColor(Color.BLACK); all.addView(root, fl(MATCH, MATCH)); all.addView(side, fl(MATCH, MATCH)); setContentView(all)
        // Nothing goes under the status bar or the keyboard.
        window.setDecorFitsSystemWindows(false); all.setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
        window.insetsController?.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        if (android.os.Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { goBack() }
        take(intent, b != null); Push.start(this)
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); side.close(); take(i, false) }
    override fun onStart() { super.onStart(); Post.listen(fresh); fresh(); Notes.looking = true }
    override fun onStop() { Post.unlisten(fresh); (pages.lastOrNull() as? WritePage)?.keep(); Notes.looking = false; super.onStop() }
    override fun onDestroy() { pages.forEach { (it as? ReadPage)?.leaving() }; super.onDestroy() }

    // ---- what brought us here
    private fun take(i: Intent?, again: Boolean) {
        val a = i?.action; fun only(p: Page) { clear(); go(p) }
        val mails = Post.db.accounts(); val skies = Post.db.skies()
        when {
            a == OPEN -> i.getLongExtra("id", 0).let { id -> if (id < 0) Post.db.note(-id)?.let { only(SkyPage(this, it)) } ?: lost() else Post.db.mail(id)?.let { m -> only(ReadPage(this, m)); when (i.getStringExtra("then")) { "reply" -> answer(m, false); "all" -> answer(m, true) } } ?: lost() }
            a == LIST && mails.isNotEmpty() -> only(ListPage(this, Post.db.folder(i.getLongExtra("account", 0), Role.INBOX) ?: Post.db.inboxes().singleOrNull()))
            a == SKY -> if (skies.isEmpty()) { only(AddPage(this)); go(SkyInPage(this, null)) } else only(SkyWritePage(this, skies[0].id))
            a == ACCOUNTS -> if (mails.isEmpty() && skies.isEmpty()) only(AddPage(this)) else only(AccountsPage(this))
            a == ADD -> only(AddPage(this))
            a == Intent.ACTION_VIEW && i.data?.toString()?.startsWith(Microsoft.BACK) == true -> back(i.data!!)
            a == Intent.ACTION_SENDTO || a == Intent.ACTION_VIEW && i.data?.scheme == "mailto" || a == Intent.ACTION_SEND || a == Intent.ACTION_SEND_MULTIPLE -> if (again && Post.db.drafts().any { it.state == Draft.WRITING }) home() else {
                if (mails.isEmpty() && a != Intent.ACTION_SENDTO && skies.isNotEmpty()) { share(i, null) } else if (mails.isEmpty()) { only(AddPage(this)); toast("Add your email first") } else if (a == Intent.ACTION_SEND && skies.isNotEmpty() && i.type?.let { it.startsWith("image/") || it.startsWith("text/") } == true) { clear(); go(AccountsPage(this)); menu("Share with", listOf(MenuItem(R.drawable.i_mail, "Email") { share(i, true) }, MenuItem(ca.itsraiden.bramble.mail.R.drawable.m_sky, "Bluesky") { share(i, null) })) } else share(i, true)
            }
            pages.isNotEmpty() -> {}
            else -> home()
        }
    }
    private fun lost() { toast("It isn't there any more"); home() }
    private fun home() { clear(); go(if (Post.db.accounts().isNotEmpty()) ListPage(this, Post.db.inboxes().singleOrNull()) else if (Post.db.skies().isNotEmpty()) AccountsPage(this) else AddPage(this)) }
    @Suppress("DEPRECATION") private fun share(i: Intent, mail: Boolean?) {
        clear(); fun extra(k: String) = i.getCharSequenceExtra(k)?.toString().orEmpty()
        fun many(k: String) = i.getStringArrayExtra(k)?.joinToString(", ").orEmpty()
        val files = (if (i.action == Intent.ACTION_SEND_MULTIPLE) i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty() else listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))).filter { it.scheme == "content" && it.authority?.startsWith(packageName) != true }.take(20)
        if (mail == null) { val p = SkyWritePage(this, Post.db.skies()[0].id, null, listOf(extra(Intent.EXTRA_TEXT).ifEmpty { extra(Intent.EXTRA_SUBJECT) }).joinToString("")); go(p); files.take(4).forEach(p::add); return }
        // mailto:someone?subject=...&body=...
        val u = i.data?.takeIf { it.scheme == "mailto" }?.encodedSchemeSpecificPart.orEmpty(); val q = u.substringAfter('?', "").split('&').filter { '=' in it }.groupBy({ it.substringBefore('=').lowercase() }, { Uri.decode(it.substringAfter('=')) }); fun ask(k: String) = q[k]?.joinToString(", ").orEmpty()
        val w = WritePage(this, Draft(to = listOf(Uri.decode(u.substringBefore('?')), ask("to"), many(Intent.EXTRA_EMAIL)).filter { it.isNotBlank() }.joinToString(", "), cc = listOf(ask("cc"), many(Intent.EXTRA_CC)).filter { it.isNotBlank() }.joinToString(", "), bcc = listOf(ask("bcc"), many(Intent.EXTRA_BCC)).filter { it.isNotBlank() }.joinToString(", "), subject = ask("subject").ifEmpty { extra(Intent.EXTRA_SUBJECT) }, body = ask("body").ifEmpty { extra(Intent.EXTRA_TEXT) }))
        go(w); files.forEach(w::attach)
    }

    // ---- getting around
    fun go(p: Page) { hush(); (pages.lastOrNull() as? WritePage)?.keep(); pages.lastOrNull()?.visibility = View.GONE; pages += p; root.addView(p, fl(MATCH, MATCH)) }
    fun swap(p: Page) { close(pages.last(), false); go(p) }
    private fun clear() { pages.forEach { it.leaving() }; pages.clear(); root.removeAllViews() }
    fun close(p: Page, orLeave: Boolean = true) { if (p !in pages) return; hush(); p.leaving(); pages -= p; root.removeView(p); val n = pages.lastOrNull(); if (n == null) { if (orLeave) finish() } else { n.visibility = View.VISIBLE; n.fresh() } }
    fun goBack() { if (side.isOpen) side.close() else { val p = pages.lastOrNull() ?: return finish(); if (!p.back(Unit)) close(p) } }
    @Deprecated("") override fun onBackPressed() = goBack()
    /** The message on show has been deleted. */
    fun gone(p: Page) { root.post { if (p in pages) { if (p === pages.last()) toast("It isn't there any more"); close(p) } } }
    fun hub() { runCatching { startActivity(Intent("${Powers.ME}.HUB").setPackage(Powers.ME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; finish() }
    fun accounts() = go(AccountsPage(this))
    fun read(m: Mail) = go(ReadPage(this, m))
    fun write(d: Draft) = go(WritePage(this, d))
    fun setUp(a: Account) = go(if (a.oauth) OutlookPage(this, a.email) else SignInPage(this, Providers.of(a.kind), a))
    fun signedIn(id: Long) { Accounts.match(this); Push.start(this); clear(); if (id > 0) { go(ListPage(this, Post.db.folder(id, Role.INBOX))); toast("You're signed in") } else { go(AccountsPage(this)); toast("You're signed in. Posts about you go to the Hub.") } }
    fun removed() { if (Post.db.accounts().isEmpty() && Post.db.skies().isEmpty()) finish() else { clear(); go(AccountsPage(this)) } }
    fun beside(m: Mail, by: Int) { val l = pages.filterIsInstance<ListPage>().lastOrNull() ?: return; val n = l.beside(m.id, by) ?: return; close(pages.last()); read(n) }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.action == KeyEvent.ACTION_DOWN && !e.isCtrlPressed && !e.isAltPressed && !side.isOpen && currentFocus !is EditText && pages.lastOrNull()?.key(e) == true) return true; return super.dispatchKeyEvent(e) }

    // ---- what can be done with a message
    fun answer(m: Mail, all: Boolean) {
        val a = Post.db.account(m.account) ?: return; val b = Post.db.body(m.id)
        // Where an answer should go isn't always who it's from, so the server is asked, but not waited on for long.
        var went = false; fun on(to: String) { if (went) return; went = true; write(Words.answer(m, to, b, a, all)) }
        var to = ""; Post.work(m.account, quiet = true, done = { on(to) }) { to = it.replyTo(m) }; root.postDelayed({ on("") }, 2500)
    }
    fun forward(m: Mail) {
        val a = Post.db.account(m.account) ?: return; val parts = Post.db.parts(m.id).filter { it.cid.isEmpty() }; val p = WritePage(this, Words.onward(m, Post.db.body(m.id), a)); go(p)
        parts.forEach { x -> Post.file(m, x) { f, _ -> if (f == null) toast("Couldn't bring ${x.name} along") else thread { val c = runCatching { Post.attach(x.name, x.type) { f.inputStream() } }.getOrNull(); runOnUiThread { if (c != null) p.attach(c) else toast("${x.name} is too big to send") } } } }
    }
    fun bin(m: Mail, then: () -> Unit = {}) { if (Post.forGood(m)) ask("Delete for good?", "It can't be brought back.", "Delete") { Post.delete(listOf(m)); then() } else { then(); Post.delete(listOf(m)); toast("Moved to Trash") } }
    fun mailMenu(m: Mail, open: Boolean = false) {
        root.buzz(); val here = Post.db.folder(m.folder); val l = Post.db.folders(m.account)
        fun to(f: Folder) { if (open) goBack(); Post.move(listOf(m), f); toast("Moved to ${f.name}") }
        menu(m.subject.ifEmpty { m.from.shown }, buildList {
            if (!open) add(MenuItem(ca.itsraiden.bramble.mail.R.drawable.m_reply, "Reply") { answer(m, false) }); add(MenuItem(R.drawable.i_send, "Forward") { forward(m) })
            add(MenuItem(R.drawable.i_mail, if (m.read) "Mark as unread" else "Mark as read") { Post.read(listOf(m), !m.read); if (open) goBack() }); add(MenuItem(R.drawable.i_star, if (m.star) "Remove flag" else "Flag", m.star) { Post.star(m, !m.star) })
            l.firstOrNull { it.role == Role.ARCHIVE && it.id != m.folder }?.let { f -> add(MenuItem(R.drawable.i_folder, "Archive") { to(f) }) }
            if (here?.role == Role.JUNK) l.firstOrNull { it.role == Role.INBOX }?.let { f -> add(MenuItem(R.drawable.i_check, "Not junk") { to(f) }) } else l.firstOrNull { it.role == Role.JUNK }?.let { f -> add(MenuItem(R.drawable.i_cancel, "Junk") { to(f) }) }
            add(MenuItem(R.drawable.i_folder, "Move to\u2026") { root.post { menu("Move to", l.filter { it.id != m.folder }.map { f -> MenuItem(R.drawable.i_folder, f.name) { to(f) } }) } })
            if (!open) add(MenuItem(R.drawable.i_trash, "Delete") { bin(m) })
        })
    }

    // ---- small things the pages need
    fun menu(t: String, l: List<MenuItem>) { hush(); side.show(t, l) }
    fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    fun type(v: View) { v.requestFocus(); getSystemService(InputMethodManager::class.java).showSoftInput(v, 0) }
    fun hush() { currentFocus?.let { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0); it.clearFocus() } }
    fun ask(t: String, more: String?, yes: String, run: () -> Unit) { AlertDialog.Builder(this).setTitle(t).setMessage(more).setPositiveButton(yes) { _, _ -> run() }.setNegativeButton("Cancel", null).show() }
    fun askWords(t: String, was: String, run: (String) -> Unit) { val e = EditText(this).apply { setText(was); maxLines = 4 }; AlertDialog.Builder(this).setTitle(t).setView(FrameLayout(this).apply { setPadding(dp(18), 0, dp(18), 0); addView(e) }).setPositiveButton("Done") { _, _ -> run(e.text.toString()) }.setNegativeButton("Cancel", null).show() }
    /** Only the web, mail and phone numbers. A message can't open anything else on the phone. */
    fun link(u: Uri) { if (u.scheme?.lowercase() == "mailto") { share(Intent(Intent.ACTION_SENDTO, u), true); return }; if (u.scheme?.lowercase() !in setOf("https", "http", "tel")) return; runCatching { startActivity(Intent(if (u.scheme == "tel") Intent.ACTION_DIAL else Intent.ACTION_VIEW, u).addCategory(Intent.CATEGORY_BROWSABLE).also { if (u.scheme == "tel") it.removeCategory(Intent.CATEGORY_BROWSABLE) }) }.onFailure { toast("Nothing here can open that") } }
    fun microsoft(mail: String) { val s = Microsoft.start(mail); getSharedPreferences("signin", 0).edit().putString("secret", s.secret).putString("state", s.state).apply(); link(s.url) }
    private fun back(u: Uri) {
        val k = getSharedPreferences("signin", 0); val secret = k.getString("secret", null); val ok = secret != null && u.getQueryParameter("state") == k.getString("state", null); k.edit().clear().apply(); val code = u.getQueryParameter("code")
        if (pages.lastOrNull() !is OutlookPage) go(OutlookPage(this)); val p = pages.last() as OutlookPage; if (!ok || code == null) { p.say("Microsoft didn't let us in"); return }; p.say("Signing in\u2026")
        thread { val r = runCatching { val key = Microsoft.finish(code, secret!!); key to Microsoft.who(key) }; runOnUiThread { val (key, mail) = r.getOrElse { p.say("Microsoft didn't let us in"); return@runOnUiThread }
            Post.signIn(Account(0, mail, "", Providers.OUTLOOK.id, mail, Providers.OUTLOOK.imap, Providers.OUTLOOK.smtp, "Sent from my Titan Pocket"), key) { id, _ -> if (id != null) signedIn(id) else p.say("Signed in, but Outlook's mail server turned us away. Check that IMAP is on in Outlook's own settings.") } } }
    }
    fun pick(type: String = "*/*", f: (List<Uri>) -> Unit) { picked = f; runCatching { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 1) } }
    @Deprecated("") override fun onActivityResult(r: Int, code: Int, d: Intent?) { val f = picked; picked = null; if (r == 1 && code == RESULT_OK && d != null) f?.invoke(d.clipData?.let { c -> List(c.itemCount) { c.getItemAt(it).uri } } ?: listOfNotNull(d.data)) }
    fun copyIn(u: Uri, f: (Attached?) -> Unit) = thread {
        var big = false; val a = runCatching { val n = contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "File"; Post.attach(n, contentResolver.getType(u) ?: "application/octet-stream") { contentResolver.openInputStream(u) } }.getOrElse { big = it is Post.TooBig; null }
        runOnUiThread { if (a == null) toast(if (big) "That file is too big to email" else "Couldn't read that file"); f(a) }
    }.let { }
    /** Bluesky takes pictures up to about a megabyte. Making it again also leaves out where it was taken. */
    fun picture(u: Uri, f: (Sky.Pic?) -> Unit) = thread {
        val p = runCatching { var b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, u)) { d, i, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val m = maxOf(i.size.width, i.size.height); if (m > 2000) d.setTargetSize(maxOf(1, i.size.width * 2000 / m), maxOf(1, i.size.height * 2000 / m)) }
            if (b.hasAlpha()) b = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(-1); drawBitmap(b, 0f, 0f, null) } }
            var q = 90; var o: java.io.ByteArrayOutputStream; do { o = java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, q, o); q -= 10 } while (o.size() > 950_000 && q > 20); if (o.size() > 950_000) null else Sky.Pic(o.toByteArray(), "image/jpeg", b.width, b.height) }.getOrNull()
        runOnUiThread { f(p) }
    }.let { }
    fun openFile(f: File, p: Part) {
        val u = Files.uri(f); val t = p.type.takeIf { it != "application/octet-stream" } ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: p.type
        runCatching { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, t).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.onFailure { ask("Nothing here opens ${p.name}", null, "Save it") { saveFile(f, p) } }
    }
    fun saveFile(f: File, p: Part) = thread { val ok = runCatching { val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, p.name); put(MediaStore.Downloads.MIME_TYPE, p.type); put(MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS) }; contentResolver.openOutputStream(contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!)!!.use { o -> f.inputStream().use { it.copyTo(o) } } }.isSuccess; runOnUiThread { toast(if (ok) "Saved to Downloads" else "Couldn't save it") } }.let { }

    companion object { const val OPEN = "ca.itsraiden.bramble.mail.OPEN"; const val LIST = "ca.itsraiden.bramble.mail.LIST"; const val SKY = "ca.itsraiden.bramble.mail.SKY"; const val ACCOUNTS = "ca.itsraiden.bramble.mail.ACCOUNTS"; const val ADD = "ca.itsraiden.bramble.mail.ADD" }
}
