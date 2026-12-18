package ca.itsraiden.bramble

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.Settings
import java.util.Locale

class Person(val key: String, val name: String) {
    /** Number and kind, such as Mobile. */
    val phones = ArrayList<Pair<String, String>>(); val mails = ArrayList<Pair<String, String>>()
    fun matches(q: String): Boolean { val w = name.lowercase().split(' ', '-'); return q.lowercase().split(' ').filter { it.isNotEmpty() }.all { t -> w.any { it.startsWith(t) } } }
}

/** Everyone in Contacts, read once each time the search opens. */
object People {
    var all: List<Person>? = null
    fun load(c: Context, done: () -> Unit) {
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) { all = emptyList(); done(); return }
        val app = c.applicationContext
        Thread { val l = runCatching { read(app) }.getOrDefault(emptyList()); Handler(Looper.getMainLooper()).post { all = l; done() } }.start()
    }
    private fun read(c: Context): List<Person> {
        val by = LinkedHashMap<String, Person>()
        c.contentResolver.query(Data.CONTENT_URI, arrayOf(Data.LOOKUP_KEY, Data.DISPLAY_NAME_PRIMARY, Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3),
            "${Data.MIMETYPE} IN (?, ?)", arrayOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE), "${Data.DISPLAY_NAME_PRIMARY} COLLATE NOCASE, ${Data.IS_SUPER_PRIMARY} DESC, ${Data.IS_PRIMARY} DESC")?.use {
            while (it.moveToNext()) {
                val k = it.getString(0) ?: continue; val v = it.getString(3)?.trim().orEmpty(); if (v.isEmpty()) continue
                val p = by.getOrPut(k) { Person(k, it.getString(1) ?: v) }; val phone = it.getString(2) == Phone.CONTENT_ITEM_TYPE
                val kind = (if (phone) Phone.getTypeLabel(c.resources, it.getInt(4), it.getString(5)) else Email.getTypeLabel(c.resources, it.getInt(4), it.getString(5))).toString()
                val to = if (phone) p.phones else p.mails
                // The same number often comes from two accounts.
                if (to.none { o -> if (phone) android.telephony.PhoneNumberUtils.areSamePhoneNumber(o.first, v, Locale.getDefault().country) else o.first.equals(v, true) }) to += v to kind
            }
        }
        return by.values.toList()
    }
    fun card(p: Person) = Intent(Intent.ACTION_VIEW, Uri.withAppendedPath(Contacts.CONTENT_LOOKUP_URI, p.key))
}

/** The words the Q10 understood, and what each one does. */
enum class Verb(val title: String, val icon: Int, vararg val words: String) {
    CALL("Call", R.drawable.i_phone, "call", "phone"), TEXT("Text", R.drawable.i_text, "text", "sms", "msg", "message"), EMAIL("Email", R.drawable.i_mail, "email", "mail");
    fun intent(to: String, callNow: Boolean): Intent = when (this) {
        CALL -> Intent(if (callNow) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", to, null))
        TEXT -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", to, null)); EMAIL -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", to, null))
    }
    fun ways(p: Person) = if (this == EMAIL) p.mails else p.phones
    companion object {
        /** "text blake" is TEXT and "blake". Only counts once the word is finished. */
        fun parse(q: String): Pair<Verb, String>? { val i = q.indexOf(' '); if (i < 0) return null; val w = q.substring(0, i).lowercase(); return entries.firstOrNull { w in it.words }?.let { it to q.substring(i + 1).trim() } }
        fun startingWith(q: String) = if (q.length < 2 || ' ' in q) null else entries.firstOrNull { v -> v.words.any { it.startsWith(q.lowercase()) } }
        fun number(s: String) = s.count(Char::isDigit) >= 3 && s.all { it.isDigit() || it in "+-() .*#" }
    }
}

class Deed(val verb: Verb, val name: String, val to: String)

/** Learns as you go: what was typed last time leads straight to the same thing next time. */
class Learned(c: Context) {
    private val p = c.getSharedPreferences("typed", Context.MODE_PRIVATE)
    private fun read(s: String?): Deed? = s?.split('\u0001')?.takeIf { it.size == 3 }?.let { a -> Verb.entries.firstOrNull { it.name == a[0] }?.let { Deed(it, a[1], a[2]) } }
    fun exact(q: String) = read(p.getString("q:" + q.lowercase(), null))
    fun times(v: Verb, to: String) = p.getInt("n:${v.name}:$to", 0)
    fun top(v: Verb) = p.all.entries.filter { it.key.startsWith("n:${v.name}:") }.sortedByDescending { it.value as Int }.mapNotNull { read(p.getString("d:" + it.key.substring(2), null)) }
    fun did(q: String, d: Deed) {
        val id = "${d.verb.name}:${d.to}"; val s = listOf(d.verb.name, d.name, d.to).joinToString("\u0001")
        p.edit().apply { if (q.trim().length >= 2) putString("q:" + q.trim().lowercase(), s); putString("d:$id", s); putInt("n:$id", p.getInt("n:$id", 0) + 1) }.apply()
    }
}

/** Settings pages that can be found by typing. */
object SettingsPages {
    private val all = listOf("Settings" to Settings.ACTION_SETTINGS, "Wi-Fi wifi network" to Settings.ACTION_WIFI_SETTINGS, "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS, "Mobile network data sim" to Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
        "Airplane mode" to Settings.ACTION_AIRPLANE_MODE_SETTINGS, "Display brightness screen" to Settings.ACTION_DISPLAY_SETTINGS, "Wallpaper background picture" to Intent.ACTION_SET_WALLPAPER, "Sound volume ringtone vibration" to Settings.ACTION_SOUND_SETTINGS, "Battery" to Intent.ACTION_POWER_USAGE_SUMMARY,
        "Battery saver" to Settings.ACTION_BATTERY_SAVER_SETTINGS, "Storage" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "Apps" to Settings.ACTION_APPLICATION_SETTINGS, "Notifications" to "android.settings.NOTIFICATION_SETTINGS",
        "Do Not Disturb" to "android.settings.ZEN_MODE_SETTINGS", "Location gps" to Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Security lock pin password fingerprint" to Settings.ACTION_SECURITY_SETTINGS, "Privacy" to Settings.ACTION_PRIVACY_SETTINGS,
        "Accessibility" to Settings.ACTION_ACCESSIBILITY_SETTINGS, "Keyboard input" to Settings.ACTION_INPUT_METHOD_SETTINGS, "Language" to Settings.ACTION_LOCALE_SETTINGS, "Date and time clock" to Settings.ACTION_DATE_SETTINGS, "Bedside clock night" to Night.ACTION,
        "Developer options" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "About phone" to Settings.ACTION_DEVICE_INFO_SETTINGS)
    private val names = setOf("Mobile network", "Airplane mode", "Battery saver", "Do Not Disturb", "Date and time", "Developer options", "About phone", "Bedside clock")
    fun find(q: String): List<Pair<String, String>> = if (q.length < 2) emptyList() else all.filter { (t, _) -> t.startsWith(q, true) || t.split(' ').any { it.startsWith(q, true) } }
        .map { (t, a) -> (names.firstOrNull { t.startsWith(it) } ?: t.substringBefore(' ')) to a }.take(3)
}
