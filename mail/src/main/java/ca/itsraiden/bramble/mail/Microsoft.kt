package ca.itsraiden.bramble.mail

import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Microsoft takes no passwords from mail apps, only its own sign-in page. That opens in the browser and hands back a key,
 * which is swapped for a fresh pass every hour. Sending goes through Microsoft's web service, as it blocks SMTP on new accounts.
 */
object Microsoft {
    const val BACK = "ca.itsraiden.bramble.mail://signin"
    private const val AT = "https://login.microsoftonline.com/common/oauth2/v2.0"
    private const val READ = "https://outlook.office.com/IMAP.AccessAsUser.All offline_access"; private const val SEND = "https://graph.microsoft.com/Mail.Send offline_access"
    /** Whether Microsoft has been told about this app. */
    val ready get() = BuildConfig.MICROSOFT.isNotEmpty()
    class Started(val url: Uri, val secret: String, val state: String)
    private fun random() = ByteArray(32).also { SecureRandom().nextBytes(it) }.let { Base64.encodeToString(it, URL) }
    private const val URL = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING

    fun start(mail: String): Started {
        val secret = random(); val state = random()
        val hash = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(secret.toByteArray()), URL)
        return Started(Uri.parse("$AT/authorize").buildUpon().appendQueryParameter("client_id", BuildConfig.MICROSOFT).appendQueryParameter("response_type", "code").appendQueryParameter("redirect_uri", BACK)
            .appendQueryParameter("scope", "openid email profile https://graph.microsoft.com/Mail.Send $READ").appendQueryParameter("state", state).appendQueryParameter("code_challenge", hash).appendQueryParameter("code_challenge_method", "S256")
            .apply { if (mail.isNotBlank()) appendQueryParameter("login_hint", mail) }.build(), secret, state)
    }
    /** The long-lasting key, from what the sign-in page handed back. Not for the main thread. */
    fun finish(code: String, secret: String): String = JSONObject(Web.form("$AT/token", "client_id" to BuildConfig.MICROSOFT, "grant_type" to "authorization_code", "code" to code, "redirect_uri" to BACK, "code_verifier" to secret, "scope" to READ)).getString("refresh_token")

    /** Whose key it is, as Microsoft knows better than whoever typed it. */
    fun who(key: String): String = JSONObject(Web.form("$AT/token", "client_id" to BuildConfig.MICROSOFT, "grant_type" to "refresh_token", "refresh_token" to key, "scope" to "openid email profile offline_access")).getString("id_token").split('.')[1].let { JSONObject(String(Base64.decode(it, URL))) }.let { it.optString("email").ifEmpty { it.getString("preferred_username") } }

    private val passes = HashMap<String, Pair<String, Long>>()
    /** A pass that's good for an hour. Microsoft now and then gives a new key along with it, which [kept] has to store. */
    @Synchronized private fun pass(key: String, scope: String, who: Long, kept: (String) -> Unit): String {
        val id = "$who $scope"; passes[id]?.let { (p, until) -> if (System.currentTimeMillis() < until) return p }
        val j = JSONObject(Web.form("$AT/token", "client_id" to BuildConfig.MICROSOFT, "grant_type" to "refresh_token", "refresh_token" to key, "scope" to scope))
        j.optString("refresh_token").let { if (it.isNotEmpty() && it != key) kept(it) }
        return j.getString("access_token").also { passes[id] = it to System.currentTimeMillis() + (j.optLong("expires_in", 3600) - 300) * 1000 }
    }
    @Synchronized fun forget(who: Long) { passes.keys.removeAll { it.startsWith("$who ") } }
    fun toRead(key: String, who: Long, kept: (String) -> Unit) = pass(key, READ, who, kept)
    fun send(key: String, who: Long, message: ByteArray, kept: (String) -> Unit) { Web.post("https://graph.microsoft.com/v1.0/me/sendMail", Base64.encode(message, Base64.NO_WRAP), "text/plain", pass(key, SEND, who, kept)) }
}
