package app.ridge.launcher.setup

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import app.ridge.launcher.home.HomeWatch
import app.ridge.launcher.media.MediaListener

/**
 * Once Ridge holds WRITE_SECURE_SETTINGS (granted over ADB by Ridge Setup, `tools/setup`), it switches on
 * its own Home button helper and Keep watching's media access, so nobody has to find those menus.
 * It does this once: if someone later switches either off in the TV's settings, Ridge leaves it off.
 */
object SelfSetup {
    private const val TAG = "RidgeSetup"
    private const val PREFS = "self_setup"
    private const val DONE = "done"

    fun canWriteSecureSettings(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun run(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(DONE, false) || !canWriteSecureSettings(context)) return
        val resolver = context.contentResolver
        runCatching {
            if (!HomeWatch.isOn(context)) {
                addToList(context, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, HomeWatch.COMPONENT)
                Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            }
            if (!MediaListener.isGranted(context)) addToList(context, "enabled_notification_listeners", MediaListener.COMPONENT)
            prefs.edit().putBoolean(DONE, true).apply()
            Log.i(TAG, "Home button and media access switched on")
        }.onFailure { Log.w(TAG, "Could not switch on the Home button or media access", it) }
    }

    private fun addToList(context: Context, key: String, component: String) {
        val current = Settings.Secure.getString(context.contentResolver, key).orEmpty()
        val items = current.split(':').filter { it.isNotBlank() }
        if (items.any { it.equals(component, ignoreCase = true) }) return
        Settings.Secure.putString(context.contentResolver, key, (items + component).joinToString(":"))
    }

    /**
     * The TV's own page for granting Keep watching's media access, if this TV has one (many Google TV builds
     * hide it); null when there's no such page, and ADB (Ridge Setup) is the only way.
     */
    fun notificationAccessIntent(context: Context): Intent? {
        val pm = context.packageManager
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, MediaListener.COMPONENT)
        val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        return listOf(detail, list).firstOrNull { it.resolveActivity(pm) != null }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
