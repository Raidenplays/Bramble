package ca.itsraiden.bramble

import android.content.Intent
import android.net.Uri
import android.provider.Settings

object Sys {
    private fun i(a: String) = Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun settings(action: String) = i(action)
    fun appInfo(pkg: String) = i(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:$pkg"))
    fun uninstall(pkg: String) = i(Intent.ACTION_DELETE).setData(Uri.parse("package:$pkg"))
    fun notifSettings(pkg: String) = i(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
}
