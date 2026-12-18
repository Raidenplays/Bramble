package ca.itsraiden.bramble.mail

/** How a connection is kept private. Plain is only there for a server on your own network. */
enum class Lock { SSL, STARTTLS, PLAIN }
data class Server(val host: String, val port: Int, val lock: Lock)

data class Account(
    val id: Long, val email: String, val name: String, val kind: String, val user: String, val imap: Server, val smtp: Server,
    val signature: String = "", val notify: Boolean = true, val trouble: String = "",
) { val oauth get() = kind == Providers.OUTLOOK.id }

/** What a folder is for, whatever the server calls it. */
enum class Role { INBOX, DRAFTS, SENT, ARCHIVE, JUNK, TRASH, OTHER }
data class Folder(val id: Long, val account: Long, val path: String, val name: String, val role: Role, val unread: Int = 0)

data class Address(val name: String, val mail: String) {
    val shown get() = name.ifBlank { mail }
    override fun toString() = if (name.isBlank()) mail else if (name.any { it in ",;<>\"@" }) "\"${name.replace("\"", "'")}\" <$mail>" else "$name <$mail>"
    companion object {
        private val ONE = Regex("""\s*(?:"([^"]*)"|([^<>,;"]*?))\s*<([^<>\s]+)>\s*|\s*([^\s,;<>"]+)\s*""")
        /** Reads what someone typed in To: names with addresses, or addresses alone, split by commas or semicolons. */
        fun list(s: String): List<Address> = ONE.findAll(s).map { m -> Address((m.groupValues[1] + m.groupValues[2]).trim(), m.groupValues[3] + m.groupValues[4]) }.filter { it.mail.isNotEmpty() }.toList()
        fun ok(s: String) = Regex("""[^\s@<>,;"]+@[^\s@<>,;"]+\.[^\s@<>,;".]{2,}""").matches(s)
    }
}

data class Mail(
    val id: Long, val folder: Long, val account: Long, val uid: Long, val messageId: String, val refs: String, val from: Address, val to: String, val cc: String,
    val subject: String, val time: Long, val preview: String, val read: Boolean, val star: Boolean, val answered: Boolean, val files: Boolean,
)
/** Everything that's inside. [whole] is false until it has been fetched. */
data class Body(val text: String, val html: String, val whole: Boolean)
data class Part(val id: Long, val mail: Long, val name: String, val type: String, val size: Int, val path: String, val cid: String)

/** A message being written, or waiting to go. */
data class Draft(
    val id: Long = 0, val account: Long = 0, val to: String = "", val cc: String = "", val bcc: String = "", val subject: String = "", val body: String = "",
    val inReplyTo: String = "", val refs: String = "", val files: List<Attached> = emptyList(), val forward: Long = 0, val replied: Long = 0,
    val state: String = WRITING, val why: String = "", val messageId: String = "", val time: Long = 0,
) {
    val empty get() = to.isBlank() && cc.isBlank() && bcc.isBlank() && subject.isBlank() && body.isBlank() && files.isEmpty()
    companion object { const val WRITING = "writing"; const val WAITING = "waiting"; const val FAILED = "failed" }
}
/** A file that goes along, copied into the app so it's still there when it's sent. */
data class Attached(val name: String, val type: String, val file: String, val size: Long)
