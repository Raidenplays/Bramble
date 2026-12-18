package ca.itsraiden.bramble.mail

import android.text.Html
import java.text.DateFormat
import java.util.Date
import javax.mail.BodyPart
import javax.mail.Multipart
import javax.mail.internet.ContentType
import javax.mail.internet.MimePart
import javax.mail.internet.MimeUtility

/** What's inside a message: its words, and the files that came with it. */
class Inside(val text: String, val html: String, val parts: List<Part>)

object Words {
    private const val MOST = 1_500_000
    fun look(m: MimePart): Inside {
        val text = StringBuilder(); val html = StringBuilder(); val files = ArrayList<Part>()
        fun walk(p: MimePart, at: String, pick: Boolean) {
            val type = runCatching { ContentType(p.contentType) }.getOrNull(); val kind = type?.baseType?.lowercase() ?: "application/octet-stream"
            val name = runCatching { p.fileName }.getOrNull()?.let { runCatching { MimeUtility.decodeText(it) }.getOrDefault(it) }
            val attached = p.disposition.equals("attachment", true)
            when {
                kind.startsWith("multipart/") && !attached -> { val c = runCatching { p.content as? Multipart }.getOrNull() ?: return; for (i in 0 until minOf(c.count, 200)) (c.getBodyPart(i) as? MimePart)?.let { walk(it, if (at.isEmpty()) "$i" else "$at.$i", kind == "multipart/alternative") } }
                kind == "text/plain" && !attached && name == null -> { if (text.isNotEmpty()) text.append("\n\n"); text.append(read(p, type)) }
                kind == "text/html" && !attached && name == null -> { if (html.isNotEmpty()) html.append("<hr>"); html.append(read(p, type)) }
                else -> {
                    val cid = runCatching { p.contentID }.getOrNull()?.trim('<', '>', ' ').orEmpty()
                    // A calendar invitation is often there twice, once as another way of showing the words.
                    if (pick && kind == "text/calendar" && name == null) return
                    files += Part(0, 0, clean(name ?: if (kind == "message/rfc822") "Message.eml" else "File"), kind, p.size.coerceAtLeast(0).let { if (runCatching { p.encoding }.getOrNull().equals("base64", true)) it / 4 * 3 else it }, at, if (attached) "" else cid)
                }
            }
        }
        walk(m, "", false)
        // A picture the words never mention would go missing, so it's listed as a file.
        val h = html.toString(); return Inside(text.toString(), h, files.map { if (it.cid.isNotEmpty() && !h.contains("cid:" + it.cid)) it.copy(cid = "") else it })
    }
    /** Some mail names an alphabet nobody has heard of. It still gets read, as well as it can be. */
    private fun read(p: MimePart, type: ContentType?): String {
        val set = type?.getParameter("charset")?.let { runCatching { charset(MimeUtility.javaCharset(it)) }.getOrNull() }
        val b = p.inputStream.use { s -> val o = java.io.ByteArrayOutputStream(); val x = ByteArray(16384); while (o.size() < MOST) { val n = s.read(x); if (n < 0) break; o.write(x, 0, n) }; o.toByteArray() }
        val s = if (set != null && set != Charsets.US_ASCII) String(b, set) else String(b, Charsets.UTF_8).let { if ('\uFFFD' in it) String(b, charset("windows-1252")) else it }
        return s.replace("\r\n", "\n").replace("\u0000", "")
    }
    fun find(m: MimePart, path: String): MimePart { var p = m; if (path.isNotEmpty()) for (i in path.split('.')) p = (p.content as Multipart).getBodyPart(i.toInt()) as MimePart; return p }
    /** A name that's safe to save under. */
    fun clean(n: String) = n.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").replace(Regex("\\s+"), " ").trim().trimStart('.').takeLast(120).ifEmpty { "File" }

    private val HIDE = Regex("(?is)<(style|script|head|title)\\b.*?</\\1\\s*>|<!--.*?-->"); private val BREAK = Regex("(?i)<br\\s*/?>|</(p|div|tr|h[1-6]|li|table)>"); private val TAG = Regex("<[^>]{0,5000}>")
    /** A web page's words without the page. */
    fun plain(html: String) = entities(html.take(400_000).replace(HIDE, " ").replace(Regex("\\s+"), " ").replace(BREAK, "\n").replace(TAG, "")).replace(Regex("[ \\u00A0\\u200B-\\u200F\\u034F\\u00AD\\uFEFF]+"), " ").replace(Regex(" ?\n ?"), "\n").replace(Regex("\n{3,}"), "\n\n").trim()
    private fun entities(s: String) = Regex("&(#?\\w{1,10});").replace(s) { m -> Html.fromHtml(m.value, Html.FROM_HTML_MODE_LEGACY).toString() }
    fun preview(text: String, html: String) = text.ifBlank { plain(html) }.lineSequence().filter { !it.trimStart().startsWith(">") }.joinToString(" ").replace(Regex("\\s+"), " ").trim().take(160)
    fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun re(s: String) = if (s.startsWith("Re:", true)) s else "Re: $s"
    fun fwd(s: String) = if (s.startsWith("Fwd:", true) || s.startsWith("Fw:", true)) s else "Fwd: $s"
    private fun said(m: Mail, b: Body) = b.text.ifBlank { plain(b.html) }.trimEnd().take(60_000)
    private fun on(t: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t))
    fun quote(m: Mail, b: Body) = "On ${on(m.time)}, ${m.from.shown} wrote:\n" + said(m, b).lines().joinToString("\n") { if (it.startsWith(">")) ">$it" else "> $it" }
    fun pass(m: Mail, b: Body) = "---------- Forwarded message ----------\nFrom: ${m.from}\nDate: ${on(m.time)}\nSubject: ${m.subject}\nTo: ${m.to}" + (if (m.cc.isBlank()) "" else "\nCc: ${m.cc}") + "\n\n" + said(m, b)
    /** An answer to [m], to whoever sent it or to everybody who got it. */
    fun answer(m: Mail, replyTo: String, b: Body, me: Account, everyone: Boolean): Draft {
        val to = Address.list(replyTo).ifEmpty { listOf(m.from) }; val mine = m.from.mail.equals(me.email, true)
        val first = if (mine) Address.list(m.to) else to
        val also = if (!everyone) emptyList() else ((if (mine) emptyList() else Address.list(m.to)) + Address.list(m.cc)).filter { a -> !a.mail.equals(me.email, true) && first.none { it.mail.equals(a.mail, true) } }.distinctBy { it.mail.lowercase() }
        return Draft(account = me.id, to = first.joinToString(", "), cc = also.joinToString(", "), subject = re(m.subject), body = "\n\n" + sign(me) + quote(m, b), inReplyTo = m.messageId, refs = (m.refs + " " + m.messageId).trim(), replied = m.id)
    }
    fun onward(m: Mail, b: Body, me: Account) = Draft(account = me.id, subject = fwd(m.subject), body = "\n\n" + sign(me) + pass(m, b), forward = m.id)
    fun sign(a: Account) = if (a.signature.isBlank()) "" else a.signature.trim() + "\n\n"
}
