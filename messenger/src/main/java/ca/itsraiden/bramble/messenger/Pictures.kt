package ca.itsraiden.bramble.messenger

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream

/** Faces and pictures, asked for from the page when they're about to be seen, and kept in memory only. */
object Pictures {
    const val FACE = 96; const val SHOT = 720
    private val have = object : LruCache<String, Bitmap>(24 shl 20) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount }
    private val waiting = HashMap<String, MutableList<(Bitmap) -> Unit>>()
    private var whole: Pair<String, (ByteArray?, String) -> Unit>? = null; private val bytes = ByteArrayOutputStream()

    fun get(pic: String, side: Int, done: (Bitmap) -> Unit) {
        have.get(pic)?.let { return done(it) }
        val w = waiting[pic]; if (w != null) { w += done; return }
        waiting[pic] = mutableListOf(done); Link.job("picture") { put("pic", pic); put("side", side) }
    }
    /** The whole file, to look at closely or save. */
    fun whole(pic: String, done: (ByteArray?, String) -> Unit) { bytes.reset(); whole = pic to done; Link.job("picture") { put("pic", pic); put("whole", true) } }
    fun came(pic: String, data: String, full: Boolean, type: String, last: Boolean) {
        val raw = if (data.isEmpty()) ByteArray(0) else runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrDefault(ByteArray(0))
        if (!full) { val done = waiting.remove(pic) ?: return; val b = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return; have.put(pic, b); done.forEach { it(b) }; return }
        val w = whole ?: return; if (w.first != pic) return
        bytes.write(raw); if (last) { whole = null; val all = bytes.toByteArray(); bytes.reset(); w.second(all.takeIf { it.isNotEmpty() }, type) }
    }
    fun clear() { have.evictAll(); waiting.clear(); whole = null; bytes.reset() }
}
