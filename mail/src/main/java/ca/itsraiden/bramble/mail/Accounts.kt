package ca.itsraiden.bramble.mail

import android.accounts.*
import android.accounts.Account
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle

/** Puts both kinds of account in Settings, under Accounts, where BlackBerry had them. Settings is only told their names. */
object Accounts {
    const val MAIL = "ca.itsraiden.bramble.mail"; const val SKY = "ca.itsraiden.bramble.bluesky"
    private var mine = false
    /** Makes Settings' list the same as ours. */
    fun match(c: Context) = runCatching {
        val m = AccountManager.get(c); val want = Post.db.accounts().map { Account(it.email, MAIL) } + Post.db.skies().map { Account("@${it.handle}", SKY) }; val has = (m.getAccountsByType(MAIL) + m.getAccountsByType(SKY)).toList(); mine = true
        (want - has.toSet()).forEach { m.addAccountExplicitly(it, null, null) }; (has - want.toSet()).forEach { m.removeAccountExplicitly(it) }; mine = false
    }.let { }
    fun removed(a: Account) { if (mine) return; if (a.type == SKY) Post.db.skies().firstOrNull { "@${it.handle}" == a.name }?.let { Sky.remove(it.id) } else Post.db.accounts().firstOrNull { it.email == a.name }?.let { Post.remove(it.id) } }
}
abstract class Door(private val add: String) : Service() {
    private val a by lazy { object : AbstractAccountAuthenticator(this) {
        override fun addAccount(r: AccountAuthenticatorResponse?, type: String?, t: String?, f: Array<String>?, o: Bundle?) = Bundle().apply { putParcelable(AccountManager.KEY_INTENT, Intent(add).setClass(this@Door, MailActivity::class.java)) }
        override fun getAccountRemovalAllowed(r: AccountAuthenticatorResponse?, x: Account): Bundle { Post.init(this@Door); android.os.Handler(mainLooper).post { Accounts.removed(x) }; return Bundle().apply { putBoolean(AccountManager.KEY_BOOLEAN_RESULT, true) } }
        override fun editProperties(r: AccountAuthenticatorResponse?, t: String?) = null
        override fun confirmCredentials(r: AccountAuthenticatorResponse?, a: Account?, o: Bundle?) = null
        override fun getAuthToken(r: AccountAuthenticatorResponse?, a: Account?, t: String?, o: Bundle?): Bundle = throw UnsupportedOperationException()
        override fun getAuthTokenLabel(t: String?) = null
        override fun updateCredentials(r: AccountAuthenticatorResponse?, a: Account?, t: String?, o: Bundle?) = null
        override fun hasFeatures(r: AccountAuthenticatorResponse?, a: Account?, f: Array<String>?) = Bundle().apply { putBoolean(AccountManager.KEY_BOOLEAN_RESULT, false) }
    } }
    override fun onBind(i: Intent?) = a.iBinder
}
class MailDoor : Door(MailActivity.ADD)
class SkyDoor : Door(MailActivity.SKY)
