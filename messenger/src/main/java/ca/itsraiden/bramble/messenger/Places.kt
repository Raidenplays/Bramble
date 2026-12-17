package ca.itsraiden.bramble.messenger

import java.net.URI

/** Where the page inside Messenger may go. Everything else opens in the browser. */
object Places {
    const val HOME = "https://messages.google.com/web/conversations"
    const val SIGN_IN = "https://messages.google.com/web/welcome"
    private val country = Regex("""(www|accounts)\.google\.(com|[a-z]{2}|co\.[a-z]{2}|com\.[a-z]{2})""")

    private fun host(url: String) = runCatching { URI(url) }.getOrNull()?.takeIf { it.scheme == "https" }?.host?.lowercase()
    fun isMessages(url: String) = host(url) == "messages.google.com"
    /** Google's own sign-in pages, which hop through a few of its addresses. */
    fun isSignIn(url: String): Boolean { val h = host(url) ?: return false; return country.matches(h) || h == "accounts.youtube.com" || h == "myaccount.google.com" }
    fun stays(url: String, from: String?): Boolean =
        url == "about:blank" || isMessages(url) && !url.startsWith("https://messages.google.com/intl") ||
            isSignIn(url) && (from == null || from == "about:blank" || isSignIn(from) || host(url)?.startsWith("accounts.") == true)
    /** A link in a message can lead anywhere, so only ordinary kinds are passed on. */
    fun opensOutside(url: String) = runCatching { URI(url).scheme?.lowercase() }.getOrNull() in setOf("https", "http", "mailto", "tel", "geo", "sms")
}
