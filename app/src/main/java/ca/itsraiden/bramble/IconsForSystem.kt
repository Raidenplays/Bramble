package ca.itsraiden.bramble

import android.graphics.drawable.BitmapDrawable
import android.os.Bundle

/** Lends SystemUI the icons apps wear on the home screen. */
class IconsForSystem : Calls() {
    private val look by lazy { Look(context!!) }
    override fun onCreate(): Boolean { IconPack.changed = { runCatching { context!!.contentResolver.notifyChange(HomeLooks.ICONS, null) } }; return true }
    override fun answer(what: String, arg: String?, with: Bundle?) = if (what != "icon" || arg == null) null else (look.icon(arg) as? BitmapDrawable)?.bitmap?.let { b -> Bundle().apply { putParcelable("icon", b) } }
}
