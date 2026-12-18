package ca.itsraiden.bramble.mail

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/** Everything the app knows, kept on the phone so it's all there without a connection. */
class Store(c: Context, name: String? = "mail.db") : SQLiteOpenHelper(c.applicationContext, name, null, 1) {
    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        for (s in """
            CREATE TABLE account(id INTEGER PRIMARY KEY AUTOINCREMENT, email TEXT, name TEXT, kind TEXT, user TEXT, ih TEXT, ip INT, il TEXT, sh TEXT, sp INT, sl TEXT, secret TEXT, signature TEXT DEFAULT '', notify INT DEFAULT 1, trouble TEXT DEFAULT '');
            CREATE TABLE folder(id INTEGER PRIMARY KEY AUTOINCREMENT, account INT REFERENCES account(id) ON DELETE CASCADE, path TEXT, name TEXT, role TEXT, validity INT DEFAULT 0, done INT DEFAULT 0, told INT DEFAULT 0, UNIQUE(account, path));
            CREATE TABLE mail(id INTEGER PRIMARY KEY AUTOINCREMENT, folder INT REFERENCES folder(id) ON DELETE CASCADE, account INT, uid INT, mid TEXT, refs TEXT, fname TEXT, faddr TEXT, too TEXT, cc TEXT, subject TEXT, time INT, preview TEXT DEFAULT '', read INT, star INT, answered INT, files INT, extra INT DEFAULT 0, whole INT DEFAULT 0, text TEXT DEFAULT '', html TEXT DEFAULT '', UNIQUE(folder, uid));
            CREATE INDEX mail_time ON mail(folder, extra, time);
            CREATE TABLE part(id INTEGER PRIMARY KEY AUTOINCREMENT, mail INT REFERENCES mail(id) ON DELETE CASCADE, name TEXT, type TEXT, size INT, path TEXT, cid TEXT);
            CREATE INDEX part_mail ON part(mail);
            CREATE TABLE draft(id INTEGER PRIMARY KEY AUTOINCREMENT, account INT REFERENCES account(id) ON DELETE CASCADE, state TEXT, time INT, json TEXT);
            CREATE TABLE todo(id INTEGER PRIMARY KEY AUTOINCREMENT, account INT REFERENCES account(id) ON DELETE CASCADE, path TEXT, uid INT, what TEXT, dest TEXT DEFAULT '');
            CREATE TABLE sky(id INTEGER PRIMARY KEY AUTOINCREMENT, did TEXT UNIQUE, handle TEXT, name TEXT, host TEXT, pass TEXT, renew TEXT, likes INT DEFAULT 1, notify INT DEFAULT 1, trouble TEXT DEFAULT '', first INT DEFAULT 1);
            CREATE TABLE note(id INTEGER PRIMARY KEY AUTOINCREMENT, sky INT REFERENCES sky(id) ON DELETE CASCADE, uri TEXT, cid TEXT, kind TEXT, did TEXT, handle TEXT, name TEXT, text TEXT, rooturi TEXT, rootcid TEXT, about TEXT, time INT, read INT, liked INT DEFAULT 0, UNIQUE(sky, uri))
        """.split(";")) db.execSQL(s.trim())
    }
    override fun onUpgrade(db: SQLiteDatabase, a: Int, b: Int) {}

    private fun <T> all(q: String, vararg a: Any, f: (Cursor) -> T): List<T> = readableDatabase.rawQuery(q, a.map { it.toString() }.toTypedArray()).use { c -> ArrayList<T>(c.count).apply { while (c.moveToNext()) add(f(c)) } }
    private fun <T> one(q: String, vararg a: Any, f: (Cursor) -> T): T? = all(q, *a, f = f).firstOrNull()
    private fun num(q: String, vararg a: Any) = one(q, *a) { it.getLong(0) } ?: 0
    private fun set(t: String, where: String, vararg a: Any, v: ContentValues.() -> Unit) = writableDatabase.update(t, ContentValues().apply(v), where, a.map { it.toString() }.toTypedArray())
    private fun gone(t: String, where: String, vararg a: Any) = writableDatabase.delete(t, where, a.map { it.toString() }.toTypedArray())
    fun <T> together(f: () -> T): T { val db = writableDatabase; db.beginTransaction(); try { return f().also { db.setTransactionSuccessful() } } finally { db.endTransaction() } }

    // ---- accounts
    private val acc: (Cursor) -> Account = { c -> Account(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), Server(c.getString(5), c.getInt(6), Lock.valueOf(c.getString(7))), Server(c.getString(8), c.getInt(9), Lock.valueOf(c.getString(10))), c.getString(11), c.getInt(12) == 1, c.getString(13)) }
    private val ACC = "SELECT id, email, name, kind, user, ih, ip, il, sh, sp, sl, signature, notify, trouble FROM account"
    fun accounts() = all("$ACC ORDER BY id", f = acc)
    fun account(id: Long) = one("$ACC WHERE id=?", id, f = acc)
    fun secret(id: Long) = one("SELECT secret FROM account WHERE id=?", id) { it.getString(0) }?.let(Safe::open)
    fun secret(id: Long, s: String) { set("account", "id=?", id) { put("secret", Safe.shut(s)) } }
    /** Adds an account, or signs one back in that's already here. */
    fun save(a: Account, secret: String): Long {
        val v = ContentValues().apply {
            put("email", a.email); put("name", a.name); put("kind", a.kind); put("user", a.user); put("ih", a.imap.host); put("ip", a.imap.port); put("il", a.imap.lock.name); put("sh", a.smtp.host); put("sp", a.smtp.port); put("sl", a.smtp.lock.name)
            put("secret", Safe.shut(secret)); put("trouble", "")
        }
        val was = one("SELECT id FROM account WHERE email=? COLLATE NOCASE", a.email) { it.getLong(0) }
        if (was != null) { writableDatabase.update("account", v, "id=?", arrayOf("$was")); return was }
        v.put("signature", a.signature); v.put("notify", a.notify); return writableDatabase.insertOrThrow("account", null, v)
    }
    fun change(id: Long, name: String, signature: String, notify: Boolean) { set("account", "id=?", id) { put("name", name); put("signature", signature); put("notify", notify) } }
    fun trouble(id: Long, t: String) = set("account", "id=? AND trouble<>?", id, t) { put("trouble", t) } > 0
    fun remove(id: Long) { gone("account", "id=?", id) }

    // ---- folders
    private val fol: (Cursor) -> Folder = { c -> Folder(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), Role.valueOf(c.getString(4)), c.getInt(5)) }
    private val FOL = "SELECT id, account, path, name, role, (SELECT count(*) FROM mail WHERE folder=folder.id AND read=0 AND extra=0) FROM folder"
    fun folders(account: Long) = all("$FOL WHERE account=?", account, f = fol).sortedWith(compareBy({ it.role }, { it.name.lowercase() }))
    fun folder(id: Long) = one("$FOL WHERE id=?", id, f = fol)
    fun folder(account: Long, r: Role) = one("$FOL WHERE account=? AND role=? ORDER BY id LIMIT 1", account, r.name, f = fol)
    fun inboxes() = all("$FOL WHERE role='INBOX' ORDER BY account", f = fol)
    fun folders(account: Long, now: List<Triple<String, String, Role>>) = together {
        val had = folders(account).associateBy { it.path }
        for ((p, n, r) in now) if (p in had) set("folder", "account=? AND path=?", account, p) { put("name", n); put("role", r.name) } else writableDatabase.insertOrThrow("folder", null, ContentValues().apply { put("account", account); put("path", p); put("name", n); put("role", r.name) })
        val still = now.mapTo(HashSet()) { it.first }; for (f in had.values) if (f.path !in still) gone("folder", "id=?", f.id)
    }
    fun validity(f: Long) = num("SELECT validity FROM folder WHERE id=?", f)
    /** The server has numbered this folder again from scratch, so nothing here matches any more. */
    fun restart(f: Long, validity: Long) = together { gone("mail", "folder=?", f); set("folder", "id=?", f) { put("validity", validity); put("done", 0); put("told", 0) } }
    /** Whether it has ever been read through, and whether there's nothing older left to fetch (2). */
    fun done(f: Long) = num("SELECT done FROM folder WHERE id=?", f).toInt()
    fun done(f: Long, v: Int) { set("folder", "id=?", f) { put("done", v) } }
    /** The newest message a notification has been shown for. */
    fun told(f: Long) = num("SELECT told FROM folder WHERE id=?", f)
    fun told(f: Long, uid: Long) { set("folder", "id=?", f) { put("told", uid) } }

    // ---- mail
    private val MAIL = "SELECT id, folder, account, uid, mid, refs, fname, faddr, too, cc, subject, time, preview, read, star, answered, files FROM mail"
    private val mai: (Cursor) -> Mail = { c -> Mail(c.getLong(0), c.getLong(1), c.getLong(2), c.getLong(3), c.getString(4), c.getString(5), Address(c.getString(6), c.getString(7)), c.getString(8), c.getString(9), c.getString(10), c.getLong(11), c.getString(12), c.getInt(13) == 1, c.getInt(14) == 1, c.getInt(15) == 1, c.getInt(16) == 1) }
    fun mails(folders: Collection<Long>, most: Int = 600) = all("$MAIL WHERE folder IN (${folders.joinToString(",")}) AND extra=0 ORDER BY time DESC, uid DESC LIMIT $most", f = mai)
    /** What's on the phone that has every one of these words in it, found on the server or not. */
    fun search(folders: Collection<Long>, words: String): List<Mail> {
        val w = words.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(8); if (w.isEmpty()) return emptyList()
        val like = w.joinToString(" AND ") { "(fname LIKE ? ESCAPE '\\' OR faddr LIKE ? ESCAPE '\\' OR subject LIKE ? ESCAPE '\\' OR too LIKE ? ESCAPE '\\' OR text LIKE ? ESCAPE '\\' OR preview LIKE ? ESCAPE '\\')" }
        val a = w.flatMap { x -> val v = "%" + x.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"; List(6) { v } }
        return all("$MAIL WHERE folder IN (${folders.joinToString(",")}) AND $like ORDER BY time DESC LIMIT 300", *a.toTypedArray(), f = mai)
    }
    /** People who have written, the ones who write most first. */
    fun wrote(s: String): List<Address> { val w = "%" + s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"; return all("SELECT fname, faddr FROM mail WHERE (fname LIKE ? ESCAPE '\\' OR faddr LIKE ? ESCAPE '\\') AND faddr NOT LIKE '%no%reply%' GROUP BY lower(faddr) ORDER BY count(*) DESC LIMIT 8", w, w) { Address(it.getString(0), it.getString(1)) } }
    fun mail(id: Long) = one("$MAIL WHERE id=?", id, f = mai)
    fun mail(folder: Long, uid: Long) = one("$MAIL WHERE folder=? AND uid=?", folder, uid, f = mai)
    class Known(val id: Long, val uid: Long, val read: Boolean, val star: Boolean, val answered: Boolean, val extra: Boolean)
    fun known(f: Long) = all("SELECT id, uid, read, star, answered, extra FROM mail WHERE folder=?", f) { Known(it.getLong(0), it.getLong(1), it.getInt(2) == 1, it.getInt(3) == 1, it.getInt(4) == 1, it.getInt(5) == 1) }
    fun add(m: Mail, extra: Boolean = false): Long = writableDatabase.insertWithOnConflict("mail", null, ContentValues().apply {
        put("folder", m.folder); put("account", m.account); put("uid", m.uid); put("mid", m.messageId); put("refs", m.refs); put("fname", m.from.name); put("faddr", m.from.mail); put("too", m.to); put("cc", m.cc)
        put("subject", m.subject); put("time", m.time); put("preview", m.preview); put("read", m.read); put("star", m.star); put("answered", m.answered); put("files", m.files); put("extra", extra)
    }, SQLiteDatabase.CONFLICT_IGNORE)
    fun flags(id: Long, read: Boolean, star: Boolean, answered: Boolean) { set("mail", "id=?", id) { put("read", read); put("star", star); put("answered", answered) } }
    fun read(id: Long, v: Boolean) { set("mail", "id=?", id) { put("read", v) } }
    fun star(id: Long, v: Boolean) { set("mail", "id=?", id) { put("star", v) } }
    fun answered(id: Long) { set("mail", "id=?", id) { put("answered", 1) } }
    fun drop(id: Long) { gone("mail", "id=?", id) }
    fun keep(id: Long) { set("mail", "id=?", id) { put("extra", 0) } }
    fun count(f: Long) = num("SELECT count(*) FROM mail WHERE folder=? AND extra=0", f).toInt()
    /** Lets go of the oldest, so a busy inbox doesn't fill the phone. They're still on the server. */
    fun trim(f: Long, most: Int) = gone("mail", "folder=? AND extra=0 AND id NOT IN (SELECT id FROM mail WHERE folder=? AND extra=0 ORDER BY uid DESC LIMIT $most)", f, f) > 0
    fun body(id: Long) = one("SELECT substr(text, 1, 400000), substr(html, 1, 600000), whole FROM mail WHERE id=?", id) { Body(it.getString(0), it.getString(1), it.getInt(2) == 1) } ?: Body("", "", false)
    fun body(id: Long, text: String, html: String, preview: String, parts: List<Part>) = together {
        if (set("mail", "id=?", id) { put("text", text); put("html", html); put("preview", preview); put("whole", 1); put("files", parts.any { it.cid.isEmpty() }) } > 0) {
            gone("part", "mail=?", id); for (p in parts) writableDatabase.insertOrThrow("part", null, ContentValues().apply { put("mail", id); put("name", p.name); put("type", p.type); put("size", p.size); put("path", p.path); put("cid", p.cid) })
        }
    }
    fun bare(f: Long, most: Int) = all("$MAIL WHERE folder=? AND whole=0 AND extra=0 ORDER BY uid DESC LIMIT $most", f, f = mai)
    private val par: (Cursor) -> Part = { Part(it.getLong(0), it.getLong(1), it.getString(2), it.getString(3), it.getInt(4), it.getString(5), it.getString(6)) }
    fun parts(mail: Long) = all("SELECT id, mail, name, type, size, path, cid FROM part WHERE mail=? ORDER BY id", mail, f = par)
    fun part(id: Long) = one("SELECT id, mail, name, type, size, path, cid FROM part WHERE id=?", id, f = par)

    // ---- being written, and waiting to go
    fun save(d: Draft): Draft {
        val t = if (d.time > 0) d.time else System.currentTimeMillis()
        val j = JSONObject().put("to", d.to).put("cc", d.cc).put("bcc", d.bcc).put("subject", d.subject).put("body", d.body).put("inReplyTo", d.inReplyTo).put("refs", d.refs).put("forward", d.forward).put("replied", d.replied).put("why", d.why).put("mid", d.messageId)
            .put("files", JSONArray().apply { d.files.forEach { put(JSONObject().put("name", it.name).put("type", it.type).put("file", it.file).put("size", it.size)) } })
        val v = ContentValues().apply { put("account", d.account); put("state", d.state); put("time", t); put("json", j.toString()) }
        if (d.id > 0 && writableDatabase.update("draft", v, "id=?", arrayOf("${d.id}")) > 0) return d.copy(time = t)
        return d.copy(id = writableDatabase.insertOrThrow("draft", null, v), time = t)
    }
    private val dra: (Cursor) -> Draft = { c ->
        val j = JSONObject(c.getString(4)); val f = j.getJSONArray("files")
        Draft(c.getLong(0), c.getLong(1), j.getString("to"), j.getString("cc"), j.getString("bcc"), j.getString("subject"), j.getString("body"), j.getString("inReplyTo"), j.getString("refs"),
            List(f.length()) { i -> f.getJSONObject(i).let { Attached(it.getString("name"), it.getString("type"), it.getString("file"), it.getLong("size")) } }, j.optLong("forward"), j.optLong("replied"), c.getString(2), j.optString("why"), j.optString("mid"), c.getLong(3))
    }
    fun drafts(account: Long? = null) = all("SELECT id, account, state, time, json FROM draft ${if (account == null) "" else "WHERE account=$account"} ORDER BY time DESC", f = dra)
    fun draft(id: Long) = one("SELECT id, account, state, time, json FROM draft WHERE id=?", id, f = dra)
    fun dropDraft(id: Long) { gone("draft", "id=?", id) }

    // ---- what was done here and the server hasn't heard yet
    class Todo(val id: Long, val path: String, val uid: Long, val what: String, val dest: String)
    fun todo(account: Long, path: String, uid: Long, what: String, dest: String = "") {
        // Read and then unread again: only the last one counts.
        val pair = setOf("read", "unread").takeIf { what in it } ?: setOf("star", "unstar").takeIf { what in it }
        if (pair != null) gone("todo", "account=? AND path=? AND uid=? AND what IN (${pair.joinToString(",") { "'$it'" }})", account, path, uid)
        writableDatabase.insertOrThrow("todo", null, ContentValues().apply { put("account", account); put("path", path); put("uid", uid); put("what", what); put("dest", dest) })
    }
    fun todos(account: Long) = all("SELECT id, path, uid, what, dest FROM todo WHERE account=? ORDER BY id", account) { Todo(it.getLong(0), it.getString(1), it.getLong(2), it.getString(3), it.getString(4)) }
    fun did(id: Long) { gone("todo", "id=?", id) }

    // ---- Bluesky
    private val sk: (Cursor) -> Sky.Me = { Sky.Me(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getInt(5) == 1, it.getInt(6) == 1, it.getString(7), it.getInt(8) == 1) }
    private val SK = "SELECT id, did, handle, name, host, likes, notify, trouble, first FROM sky"
    fun skies() = all("$SK ORDER BY id", f = sk)
    fun sky(id: Long) = one("$SK WHERE id=?", id, f = sk)
    fun skyKeys(id: Long) = one("SELECT pass, renew FROM sky WHERE id=?", id) { Pair(Safe.open(it.getString(0)), Safe.open(it.getString(1))) }
    fun skyKeys(id: Long, pass: String, renew: String) { set("sky", "id=?", id) { put("pass", Safe.shut(pass)); put("renew", Safe.shut(renew)) } }
    fun saveSky(did: String, handle: String, name: String, host: String, pass: String, renew: String): Long {
        val v = ContentValues().apply { put("did", did); put("handle", handle); put("name", name); put("host", host); put("pass", Safe.shut(pass)); put("renew", Safe.shut(renew)); put("trouble", "") }
        val was = one("SELECT id FROM sky WHERE did=?", did) { it.getLong(0) }; if (was != null) { writableDatabase.update("sky", v, "id=?", arrayOf("$was")); return was }
        return writableDatabase.insertOrThrow("sky", null, v)
    }
    fun changeSky(id: Long, likes: Boolean, notify: Boolean) { set("sky", "id=?", id) { put("likes", likes); put("notify", notify) } }
    fun skyTrouble(id: Long, t: String) = set("sky", "id=? AND trouble<>?", id, t) { put("trouble", t) } > 0
    fun skyBegun(id: Long) { set("sky", "id=?", id) { put("first", 0) } }
    fun removeSky(id: Long) { gone("sky", "id=?", id) }
    private val no: (Cursor) -> Sky.Note = { Sky.Note(it.getLong(0), it.getLong(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getString(6), it.getString(7), it.getString(8), it.getString(9), it.getString(10), it.getString(11), it.getLong(12), it.getInt(13) == 1, it.getInt(14) == 1) }
    private val NO = "SELECT id, sky, uri, cid, kind, did, handle, name, text, rooturi, rootcid, about, time, read, liked FROM note"
    fun notes(sky: Long, most: Int = 60) = all("$NO WHERE sky=? ORDER BY time DESC LIMIT $most", sky, f = no)
    fun note(id: Long) = one("$NO WHERE id=?", id, f = no)
    fun add(n: Sky.Note): Long = writableDatabase.insertWithOnConflict("note", null, ContentValues().apply { put("sky", n.sky); put("uri", n.uri); put("cid", n.cid); put("kind", n.kind); put("did", n.did); put("handle", n.handle); put("name", n.name); put("text", n.text); put("rooturi", n.rootUri); put("rootcid", n.rootCid); put("about", n.about); put("time", n.time); put("read", n.read) }, SQLiteDatabase.CONFLICT_IGNORE)
    fun readNote(id: Long) { set("note", "id=?", id) { put("read", 1) } }
    fun readNotes(sky: Long, upTo: Long) = set("note", "sky=? AND read=0 AND time<=?", sky, upTo) { put("read", 1) }
    fun likedNote(id: Long) { set("note", "id=?", id) { put("liked", 1) } }
    fun trimNotes(sky: Long) { gone("note", "sky=? AND id NOT IN (SELECT id FROM note WHERE sky=? ORDER BY time DESC LIMIT 200)", sky, sky) }
}
