package app.ridge.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ridge.launcher.data.Condition
import app.ridge.launcher.data.Sky
import app.ridge.launcher.ui.RidgeApp

/** The home screen. Registered for MAIN with HOME, DEFAULT and LEANBACK_LAUNCHER. */
class HomeActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()
    private var homePresses by mutableIntStateOf(0)
    private var previewSky by mutableStateOf<Condition?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readPreview(intent)
        setContent { RidgeApp(vm, homePresses, previewSky) }
    }

    override fun onResume() {
        super.onResume()
        // Apps may have been installed or removed, and access granted, while another app was in front.
        vm.refreshApps()
        vm.refreshMediaAccess()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses++
        readPreview(intent)
    }

    /**
     * Debug builds only: force a weather effect to check it on a real TV, for example
     * `adb shell am start -n app.ridge.launcher/.HomeActivity --es preview rain` (or `night`, `off`).
     */
    private fun readPreview(intent: Intent?) {
        if (!BuildConfig.DEBUG) return
        val p = intent?.getStringExtra("preview") ?: return
        previewSky = when (p) {
            "off" -> null
            "night" -> Condition(Sky.Clear, night = true, level = 1)
            else -> Sky.entries.firstOrNull { it.name.equals(p, ignoreCase = true) }?.let { Condition(it, night = false, level = 1) }
        }
    }
}
