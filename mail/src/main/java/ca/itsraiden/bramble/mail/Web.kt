package ca.itsraiden.bramble.mail

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The little the app needs from the web itself. */
object Web {
    class Refused(val code: Int, val said: String) : IOException("HTTP $code")
    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 20_000 }
    private fun read(c: HttpURLConnection, most: Int): String {
        val ok = c.responseCode in 200..299; val o = ByteArrayOutputStream()
        (if (ok) c.inputStream else c.errorStream)?.use { s -> val b = ByteArray(8192); while (true) { val n = s.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > most) throw IOException("Too long") } }
        if (!ok) throw Refused(c.responseCode, o.toString("UTF-8")); return o.toString("UTF-8")
    }
    fun get(url: String, most: Int, token: String? = null) = open(url).let { c -> try { if (token != null) c.setRequestProperty("Authorization", "Bearer $token"); read(c, most) } finally { c.disconnect() } }
    fun form(url: String, vararg f: Pair<String, String>) = post(url, f.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }.toByteArray(), "application/x-www-form-urlencoded")
    fun post(url: String, body: ByteArray, type: String, token: String? = null) = open(url).let { c ->
        try {
            c.requestMethod = "POST"; if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            if (body.isNotEmpty()) { c.doOutput = true; c.setRequestProperty("Content-Type", type); c.setFixedLengthStreamingMode(body.size); c.outputStream.use { it.write(body) } }; read(c, 500_000)
        } finally { c.disconnect() }
    }
}
