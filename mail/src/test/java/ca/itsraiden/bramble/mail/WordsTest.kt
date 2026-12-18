package ca.itsraiden.bramble.mail

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Properties
import javax.mail.Session
import javax.mail.internet.MimeMessage

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class WordsTest {
    private fun mail(s: String, set: java.nio.charset.Charset = Charsets.UTF_8) = Words.look(MimeMessage(Session.getInstance(Properties()), s.trimIndent().replace("\n", "\r\n").toByteArray(set).inputStream()))
    @Test fun knowsTheServices() {
        assertEquals("aol", Providers.forMail("Me@AOL.com ")!!.id); assertEquals("gmail", Providers.forMail("a@gmail.com")!!.id); assertEquals("outlook", Providers.forMail("a@hotmail.com")!!.id); assertNull(Providers.forMail("a@raidenbrundin.com")); assertNull(Providers.forMail("a@notaol.com"))
        assertEquals("abcdefghijklmnop", Providers.tidy(Providers.GMAIL, "abcd efgh ijkl mnop")); assertEquals("my own pass", Providers.tidy(Providers.OTHER, "my own pass"))
        Providers.all.filter { it.id != "other" }.forEach { assertTrue(it.id, it.imap.lock == Lock.SSL && it.smtp.lock != Lock.PLAIN) }
    }
    @Test fun readsSettings() {
        val x = """<clientConfig><emailProvider><incomingServer type="pop3"><hostname>pop.x.ca</hostname><port>995</port><socketType>SSL</socketType></incomingServer><incomingServer type="imap"><hostname>imap.x.ca</hostname><port>143</port><socketType>plain</socketType></incomingServer><incomingServer type="imap"><hostname>imap.x.ca</hostname><port>993</port><socketType>SSL</socketType><username>%EMAILLOCALPART%</username></incomingServer><outgoingServer type="smtp"><hostname>smtp.x.ca</hostname><port>587</port><socketType>STARTTLS</socketType></outgoingServer></emailProvider></clientConfig>"""
        assertEquals(Triple(Server("imap.x.ca", 993, Lock.SSL), Server("smtp.x.ca", 587, Lock.STARTTLS), "bob"), Providers.parse(x, "bob@x.ca")); assertNull("Never without a lock", Providers.parse(x.replace(">SSL<", ">plain<"), "bob@x.ca")); assertNull(Providers.parse("<html>", "a@b.ca"))
    }
    @Test fun readsAddresses() {
        assertEquals(listOf(Address("", "a@b.ca"), Address("Bob, Jr", "bob@b.ca"), Address("Cat Lady", "cat@b.ca")), Address.list("a@b.ca; \"Bob, Jr\" <bob@b.ca>, Cat Lady <cat@b.ca>,")); assertEquals("\"Bob, Jr\" <bob@b.ca>", Address("Bob, Jr", "bob@b.ca").toString())
        assertTrue(Address.ok("a@b.ca")); assertFalse(Address.ok("a@b")); assertFalse(Address.ok("a b@c.ca")); assertEquals("bob", Address.list("bob").single().mail)
    }
    @Test fun readsOddLetters() {
        assertEquals("Caf\u00E9", mail("Subject: x\nContent-Type: text/plain; charset=nonsense-9\nContent-Transfer-Encoding: 8bit\n\nCaf\u00E9", Charsets.ISO_8859_1).text)
        assertEquals("Caf\u00E9", mail("Subject: x\nContent-Type: text/plain; charset=iso-8859-1\nContent-Transfer-Encoding: quoted-printable\n\nCaf=E9").text)
        assertEquals("hi", mail("Subject: x\n\nhi").text.trim()); assertEquals("", mail("Subject: x\nContent-Type: multipart/mixed\n\nbroken").text)
    }
    @Test fun previews() {
        val h = "<html><head><title>No</title><style>a{b:c}</style></head><body><script>alert(1)</script><p>One&nbsp;&amp; two</p><br>Three&#8203;</body></html>"; assertEquals("One & two\n\nThree", Words.plain(h).replace("\n\n\n", "\n\n")); assertEquals("One & two Three", Words.preview("", h)); assertEquals("Sure", Words.preview("Sure\n\n> Saturday?", ""))
    }
}
