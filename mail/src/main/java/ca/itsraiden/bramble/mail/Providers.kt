package ca.itsraiden.bramble.mail

/**
 * One of the big mail services, so nobody has to type in a server. [how] is what to do when it wants a password made for this app,
 * and [page] is where that's done.
 */
class Provider(val id: String, val name: String, val domains: List<String>, val imap: Server, val smtp: Server, val page: String = "", val how: List<String> = emptyList(), val keepsSent: Boolean = false)

object Providers {
    private fun ssl(h: String, p: Int) = Server(h, p, Lock.SSL)
    private fun own(site: String, where: String) = listOf("Open $site below and sign in.", where, "Type a name like Bramble. It shows you a password. Type that in here, not your usual one.")
    val AOL = Provider("aol", "AOL", listOf("aol.com", "aim.com", "netscape.net", "verizon.net", "aol.ca", "aol.co.uk"), ssl("imap.aol.com", 993), ssl("smtp.aol.com", 465),
        "https://login.aol.com/account/security", own("AOL's security page", "Tap Create app password."))
    val GMAIL = Provider("gmail", "Gmail", listOf("gmail.com", "googlemail.com"), ssl("imap.gmail.com", 993), ssl("smtp.gmail.com", 465),
        "https://myaccount.google.com/apppasswords", own("Google's page", "It only works once 2-Step Verification is on, under Security."), keepsSent = true)
    val OUTLOOK = Provider("outlook", "Outlook", listOf("outlook.com", "hotmail.com", "live.com", "msn.com", "hotmail.ca", "live.ca", "outlook.ca", "passport.com"), ssl("outlook.office365.com", 993), Server("smtp-mail.outlook.com", 587, Lock.STARTTLS), keepsSent = true)
    val YAHOO = Provider("yahoo", "Yahoo", listOf("yahoo.com", "yahoo.ca", "ymail.com", "rocketmail.com", "myyahoo.com", "yahoo.co.uk"), ssl("imap.mail.yahoo.com", 993), ssl("smtp.mail.yahoo.com", 465),
        "https://login.yahoo.com/account/security", own("Yahoo's security page", "Tap Create app password."))
    val ICLOUD = Provider("icloud", "iCloud", listOf("icloud.com", "me.com", "mac.com"), ssl("imap.mail.me.com", 993), Server("smtp.mail.me.com", 587, Lock.STARTTLS),
        "https://account.apple.com/account/manage", own("Apple's page", "Tap App-Specific Passwords, then +."))
    val OTHER = Provider("other", "Other", emptyList(), ssl("", 993), ssl("", 465))
    val all = listOf(AOL, GMAIL, OUTLOOK, YAHOO, ICLOUD, OTHER)

    fun of(id: String) = all.firstOrNull { it.id == id } ?: OTHER
    fun forMail(mail: String) = mail.substringAfterLast('@').trim().lowercase().let { d -> all.firstOrNull { d in it.domains } }
    /** They show it in groups of four, and the spaces aren't part of it. */
    fun tidy(p: Provider, password: String) = if (p.page.isNotEmpty() && password.replace(" ", "").length == 16) password.replace(" ", "") else password

    /** Reads the settings a mail service publishes for mail apps: the format Thunderbird started and most use. */
    fun parse(xml: String, mail: String): Triple<Server, Server, String>? {
        fun block(tag: String, type: String) = Regex("""<$tag\s+type="$type".*?</$tag>""", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.value }.toList()
        fun String.tag(t: String) = Regex("<$t>\\s*([^<]+?)\\s*</$t>").find(this)?.groupValues?.get(1).orEmpty()
        fun server(b: String): Server? { val l = when (b.tag("socketType")) { "SSL" -> Lock.SSL; "STARTTLS" -> Lock.STARTTLS; else -> return null }; return Server(b.tag("hostname").lowercase().ifEmpty { return null }.also { if (!Regex("[a-z0-9.-]+").matches(it)) return null }, b.tag("port").toIntOrNull()?.takeIf { it in 1..65535 } ?: return null, l) }
        val i = block("incomingServer", "imap").firstNotNullOfOrNull { b -> server(b)?.let { it to b } } ?: return null; val o = block("outgoingServer", "smtp").firstNotNullOfOrNull(::server) ?: return null
        val user = i.second.tag("username").replace("%EMAILADDRESS%", mail).replace("%EMAILLOCALPART%", mail.substringBefore('@')).replace("%EMAILDOMAIN%", mail.substringAfter('@')).ifEmpty { mail }
        return Triple(i.first, o, user)
    }
    /** Looks for those settings: at the service itself, then in Mozilla's list. Only the part after the @ is sent. Not for the main thread. */
    fun find(mail: String): Triple<Server, Server, String>? {
        val d = mail.substringAfterLast('@').trim().lowercase(); if (!Regex("[a-z0-9.-]+\\.[a-z0-9-]+").matches(d)) return null
        for (u in listOf("https://autoconfig.$d/mail/config-v1.1.xml", "https://$d/.well-known/autoconfig/mail/config-v1.1.xml", "https://autoconfig.thunderbird.net/v1.1/$d"))
            runCatching { Web.get(u, 200_000) }.getOrNull()?.let { x -> parse(x, mail)?.let { return it } }
        return null
    }
}
