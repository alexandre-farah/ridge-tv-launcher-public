package app.ridge.launcher.home

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import app.ridge.launcher.HomeActivity
import app.ridge.launcher.extras.AssistantCover

/**
 * Google TV sends the remote's Home button to its own home screen, whatever app holds the Home role.
 * As in My TV Home, this watch catches the button first and opens Ridge, so Google's home never sees
 * the press (waiting for its window and jumping over it flashed it, and a quick second press stuck there).
 * It still jumps over Google's home when that comes up some other way. It receives button presses and
 * which window opened (package and class), never what is on screen.
 *
 * Switched on once over ADB (see docs/SPEC.md, "Home button"):
 * `adb shell settings put secure enabled_accessibility_services app.ridge.launcher/app.ridge.launcher.home.HomeWatch`
 */
class HomeWatch : AccessibilityService() {
    private var lastJump = 0L

    override fun onServiceConnected() {
        cover = AssistantCover(this) {
            // Not a Home press (no HOME category), so the selection stays where it was.
            val back = Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            runCatching { startActivity(back) }
        }
    }

    override fun onDestroy() {
        cover?.uncover()
        cover = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        cover?.onFront(pkg)
        val cls = event.className?.toString() ?: return
        if (pkg !in STOCK_HOMES || !cls.contains("HomeActivity")) return
        // Google's home can report its window more than once per press; jump once.
        val now = SystemClock.elapsedRealtime()
        if (now - lastJump < 800) return
        lastJump = now
        openRidge()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false   // every other button passes through
        if (event.action == KeyEvent.ACTION_UP) openRidge()
        return true
    }

    /** Opens Ridge as a Home press does: the selection goes back to the dock. */
    private fun openRidge() {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setComponent(ComponentName(this, HomeActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { startActivity(intent) }
    }

    override fun onInterrupt() = Unit

    companion object {
        /** Set while the watcher runs; the lights button hides the assistant with it. */
        @JvmStatic var cover: AssistantCover? = null
            private set

        /** Home screens that Google TV and Android TV builds bring up on Home. */
        val STOCK_HOMES = setOf(
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher",
        )
        const val COMPONENT = "app.ridge.launcher/app.ridge.launcher.home.HomeWatch"

        /** True when "Ridge Home button" is on in the TV's accessibility settings. */
        fun isOn(context: android.content.Context): Boolean {
            val list = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(COMPONENT, ignoreCase = true) || it.equals("app.ridge.launcher/.home.HomeWatch", ignoreCase = true) }
        }
    }
}
