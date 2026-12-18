package ca.itsraiden.bramble.mail

import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.text.BreakIterator
import java.time.Instant
import java.util.concurrent.Executors

/** Bluesky, the way BlackBerry had Twitter: an account of its own, with what people say to you in the Hub, and posting from it. */
object Sky {
    data class Me(val id: Long, val did: String, val handle: String, val name: String, val host: String, val likes: Boolean, val notify: Boolean, val trouble: String, val first: Boolean)
    /** Something that happened: a reply, mention, quote, like, repost or follow. [about] is your own post that it's about. */
    data class Note(val id: Long, val sky: Long, val uri: String, val cid: String, val kind: String, val did: String, val handle: String, val name: String, val text: String, val rootUri: String, val rootCid: String, val about: String, val time: Long, val read: Boolean, val liked: Boolean) {
        /** Somebody said something, so it can be answered. */
        val talk get() = kind == "reply" || kind == "mention" || kind == "quote"
        val who get() = name.ifBlank { "@$handle" }
        val did_ get() = when (kind) { "reply" -> "Replied to you"; "mention" -> "Mentioned you"; "quote" -> "Quoted you"; "like" -> "Liked your post"; "repost" -> "Reposted you"; "follow" -> "Followed you"; else -> "Bluesky" }
        val line get() = if (talk) text.ifBlank { did_ } else if (about.isBlank()) did_ else "$did_: $about"
        val link get() = Uri.parse(if (talk) "https://bsky.app/profile/$did/post/${uri.substringAfterLast('/')}" else "https://bsky.app/profile/$did")
    }
    class Pic(val bytes: ByteArray, val type: String, val w: Int, val h: Int, val alt: String = "")
    const val MOST = 300; const val PASSWORDS = "https://bsky.app/settings/app-passwords"
    private const val HOME = "https://bsky.social"
    private val line = Executors.newSingleThreadExecutor { Thread(it, "sky").apply { isDaemon = true } }; private val main = Handler(Looper.getMainLooper())
    /** Tests stand in for Bluesky here: address, pass, and what's sent, or null to only ask. */
    var call: (String, String?, ByteArray?, String) -> String = { u, t, b, k -> if (b == null) Web.get(u, 3_000_000, t) else Web.post(u, b, k, t) }
    var arrived: (List<Note>) -> Unit = {}
    private val db get() = Post.db

    fun <T> work(done: (T?, Throwable?) -> Unit = { _, _ -> }, f: () -> T) = line.execute { val r = runCatching(f); Post.changed(); main.post { done(r.getOrNull(), r.exceptionOrNull()) } }
    private fun JSONObject.bytes() = toString().toByteArray()
    private const val JSON = "application/json"

    // ---- signing in
    private fun home(s: JSONObject): String {
        val l = s.optJSONObject("didDoc")?.optJSONArray("service") ?: return HOME
        for (i in 0 until l.length()) l.getJSONObject(i).let { if (it.optString("id").endsWith("#atproto_pds")) return it.optString("serviceEndpoint").trimEnd('/').takeIf { u -> u.startsWith("https://") } ?: HOME }
        return HOME
    }
    /** Their usual password works too, but it's the one that can change everything, so only one made for an app is taken. */
    fun appPassword(p: String) = Regex("[a-z0-9]{4}(-[a-z0-9]{4}){3}").matches(p.trim())
    fun name(h: String) = h.trim().removePrefix("@").let { if ('.' in it || '@' in it) it else "$it.bsky.social" }
    fun signIn(handle: String, password: String, done: (Long?, Throwable?) -> Unit) = work(done) {
        val s = JSONObject(call("$HOME/xrpc/com.atproto.server.createSession", null, JSONObject().put("identifier", name(handle)).put("password", password.trim()).bytes(), JSON))
        val did = s.getString("did"); val host = home(s)
        val name = runCatching { JSONObject(call("$host/xrpc/app.bsky.actor.getProfile?actor=${Uri.encode(did)}", s.getString("accessJwt"), null, JSON)).optString("displayName") }.getOrDefault("")
        db.saveSky(did, s.getString("handle"), name, host, s.getString("accessJwt"), s.getString("refreshJwt")).also { id -> main.post { check(id) } }
    }
    fun remove(id: Long) { val keys = db.skyKeys(id); val host = db.sky(id)?.host; db.removeSky(id); Post.changed(); if (keys?.second != null) work<Unit> { runCatching { call("$host/xrpc/com.atproto.server.deleteSession", keys.second, ByteArray(0), JSON) } } }

    /** Asks for something, getting a fresh pass first if the old one has run out. */
    private fun ask(id: Long, what: String, body: ByteArray? = null, type: String = JSON): JSONObject {
        val me = db.sky(id) ?: throw IllegalStateException("Account removed"); val (pass, renew) = db.skyKeys(id)!!; val u = "${me.host}/xrpc/$what"
        val said = try { call(u, pass, body, type) } catch (e: Web.Refused) {
            if (e.code != 401 && "ExpiredToken" !in e.said) throw e
            val s = try { JSONObject(call("${me.host}/xrpc/com.atproto.server.refreshSession", renew, ByteArray(0), JSON)) } catch (x: Web.Refused) { if (x.code in 400..401) db.skyTrouble(id, "password"); throw x }
            db.skyKeys(id, s.getString("accessJwt"), s.getString("refreshJwt")); call(u, s.getString("accessJwt"), body, type)
        }
        db.skyTrouble(id, ""); return if (said.isBlank()) JSONObject() else JSONObject(said)
    }

    // ---- what people say
    fun checkAll(done: () -> Unit = {}) { val l = db.skies(); if (l.isEmpty()) done(); var n = l.size; l.forEach { check(it.id) { if (--n == 0) done() } } }
    fun check(id: Long, done: () -> Unit = {}) = work({ new: List<Note>?, _ -> if (!new.isNullOrEmpty()) arrived(new); done() }) {
        val me = db.sky(id) ?: return@work emptyList(); val l = ask(id, "app.bsky.notification.listNotifications?limit=50").getJSONArray("notifications")
        val mine = about(id, l); val new = ArrayList<Note>()
        for (i in l.length() - 1 downTo 0) { val n = runCatching { note(id, l.getJSONObject(i), mine) }.getOrNull() ?: continue; if (!me.likes && (n.kind == "like" || n.kind == "repost")) continue
            val k = db.add(n); if (k > 0) { if (!me.first && !n.read) new += n.copy(id = k) } else if (n.read) db.notes(id, 200).firstOrNull { it.uri == n.uri && !it.read }?.let { db.readNote(it.id) } }
        db.trimNotes(id); if (me.first) db.skyBegun(id)
        if (me.notify) new else emptyList()
    }
    /** The words of your own posts that were liked or reposted, as Bluesky only gives their addresses. */
    private fun about(id: Long, l: JSONArray): Map<String, String> {
        val want = (0 until l.length()).map { l.getJSONObject(it) }.filter { it.optString("reason") in setOf("like", "repost") }.map { it.optString("reasonSubject") }.filter { "/app.bsky.feed.post/" in it }.distinct().take(25); if (want.isEmpty()) return emptyMap()
        return runCatching { val p = ask(id, "app.bsky.feed.getPosts?" + want.joinToString("&") { "uris=" + Uri.encode(it) }).getJSONArray("posts"); (0 until p.length()).associate { p.getJSONObject(it).let { x -> x.getString("uri") to x.getJSONObject("record").optString("text") } } }.getOrDefault(emptyMap())
    }
    private fun note(id: Long, j: JSONObject, mine: Map<String, String>): Note? {
        val kind = j.getString("reason"); if (kind !in setOf("reply", "mention", "quote", "like", "repost", "follow")) return null
        val a = j.getJSONObject("author"); val r = j.optJSONObject("record"); val root = r?.optJSONObject("reply")?.optJSONObject("root"); val uri = j.getString("uri"); val cid = j.getString("cid")
        return Note(0, id, uri, cid, kind, a.getString("did"), a.getString("handle"), a.optString("displayName"), if (kind in setOf("reply", "mention", "quote")) r?.optString("text").orEmpty() else "", root?.optString("uri") ?: uri, root?.optString("cid") ?: cid, mine[j.optString("reasonSubject")].orEmpty(), runCatching { Instant.parse(j.getString("indexedAt")).toEpochMilli() }.getOrDefault(System.currentTimeMillis()), j.optBoolean("isRead"), false)
    }
    /** Bluesky only keeps how far you've read, so reading one marks the older ones too when it's all of them. */
    fun read(l: List<Note>) { l.forEach { db.readNote(it.id) }; Post.changed(); Post.left(l.map { -it.id }); for (s in l.map { it.sky }.distinct()) if (db.notes(s, 200).all { it.read }) work<Unit> { ask(s, "app.bsky.notification.updateSeen", JSONObject().put("seenAt", Instant.now().toString()).bytes()) } }

    // ---- posting
    /** Letters as people count them, so a flag or a family is one. */
    fun count(s: String): Int { val b = BreakIterator.getCharacterInstance(); b.setText(s); var n = 0; while (b.next() != BreakIterator.DONE) n++; return n }
    private val LINK = Regex("""(?<![\w@/.])(https?://[^\s<>"]+|(?:[a-z0-9-]+\.)+(?:com|ca|org|net|io|dev|app|social|co|uk|tv|gg|me|info)(?:/[^\s<>"]*)?)""", RegexOption.IGNORE_CASE); private val AT = Regex("""(?<![\w.@])@((?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,})"""); private val TAG = Regex("""(?<!\S)#(\S*[^\s\p{Punct}\d]\S*?)(?=[\p{Punct}]*(?:\s|$))""")
    /** Marks links, people and tags. Bluesky counts in bytes, not letters. */
    fun facets(t: String, who: (String) -> String?): JSONArray {
        val out = JSONArray(); fun at(i: Int) = t.substring(0, i).toByteArray().size
        fun add(a: Int, b: Int, f: JSONObject) { out.put(JSONObject().put("index", JSONObject().put("byteStart", at(a)).put("byteEnd", at(b))).put("features", JSONArray().put(f))) }
        for (m in LINK.findAll(t)) { val s = m.value.trimEnd('.', ',', ';', ':', '!', '?', '\'', '"').let { if (it.endsWith(")") && '(' !in it) it.dropLast(1) else it }; add(m.range.first, m.range.first + s.length, JSONObject().put("\$type", "app.bsky.richtext.facet#link").put("uri", if (s.startsWith("http", true)) s else "https://$s")) }
        for (m in AT.findAll(t)) who(m.groupValues[1])?.let { add(m.range.first, m.range.last + 1, JSONObject().put("\$type", "app.bsky.richtext.facet#mention").put("did", it)) }
        for (m in TAG.findAll(t)) add(m.range.first, m.range.first + 1 + m.groupValues[1].length, JSONObject().put("\$type", "app.bsky.richtext.facet#tag").put("tag", m.groupValues[1]))
        return out
    }
    private fun record(id: Long, kind: String, r: JSONObject) = ask(id, "com.atproto.repo.createRecord", JSONObject().put("repo", db.sky(id)!!.did).put("collection", kind).put("record", r.put("\$type", kind).put("createdAt", Instant.now().toString())).bytes())
    private fun ref(uri: String, cid: String) = JSONObject().put("uri", uri).put("cid", cid)
    fun post(id: Long, text: String, pics: List<Pic> = emptyList(), to: Note? = null, done: (Throwable?) -> Unit = {}) = work({ _: Unit?, e -> done(e) }) {
        val r = JSONObject().put("text", text).put("langs", JSONArray().put(java.util.Locale.getDefault().language))
        facets(text) { h -> runCatching { ask(id, "com.atproto.identity.resolveHandle?handle=${Uri.encode(h)}").getString("did") }.getOrNull() }.let { if (it.length() > 0) r.put("facets", it) }
        if (to != null) r.put("reply", JSONObject().put("root", ref(to.rootUri, to.rootCid)).put("parent", ref(to.uri, to.cid)))
        if (pics.isNotEmpty()) r.put("embed", JSONObject().put("\$type", "app.bsky.embed.images").put("images", JSONArray().apply { pics.take(4).forEach { p -> put(JSONObject().put("alt", p.alt).put("image", ask(id, "com.atproto.repo.uploadBlob", p.bytes, p.type).getJSONObject("blob")).put("aspectRatio", JSONObject().put("width", p.w).put("height", p.h))) } }))
        record(id, "app.bsky.feed.post", r); Unit
    }
    fun like(n: Note, done: (Throwable?) -> Unit = {}) = work({ _: Unit?, e -> done(e) }) { record(n.sky, "app.bsky.feed.like", JSONObject().put("subject", ref(n.uri, n.cid))); db.likedNote(n.id) }
    fun repost(n: Note, done: (Throwable?) -> Unit = {}) = work({ _: Unit?, e -> done(e) }) { record(n.sky, "app.bsky.feed.repost", JSONObject().put("subject", ref(n.uri, n.cid))); Unit }
    fun follow(n: Note, done: (Throwable?) -> Unit = {}) = work({ _: Unit?, e -> done(e) }) { record(n.sky, "app.bsky.graph.follow", JSONObject().put("subject", n.did)); Unit }
    fun why(e: Throwable?) = when { e == null -> ""; e is Web.Refused && e.code == 401 -> "That name or password wasn't right"; e is Web.Refused && e.code == 429 -> "Bluesky says to wait a bit and try again"; e is Web.Refused -> runCatching { JSONObject(e.said).optString("message") }.getOrNull()?.ifEmpty { null } ?: "Bluesky turned it down"; else -> "Couldn't reach Bluesky" }
}
