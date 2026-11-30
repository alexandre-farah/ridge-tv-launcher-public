package app.ridge.launcher

import android.app.ActivityOptions
import android.app.Application
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.ridge.launcher.data.Apps
import app.ridge.launcher.data.HistoryItem
import app.ridge.launcher.data.LaunchableApp
import app.ridge.launcher.data.LauncherSettings
import app.ridge.launcher.data.OpenMeteo
import app.ridge.launcher.data.PlaceResult
import app.ridge.launcher.data.RidgeDatabase
import app.ridge.launcher.data.SettingsRepository
import app.ridge.launcher.data.WeatherReading
import app.ridge.launcher.media.MediaListener
import app.ridge.launcher.media.Sessions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SettingsRepository(app)
    private val history = RidgeDatabase.get(app).history()

    val settings: StateFlow<LauncherSettings?> =
        repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _apps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    val apps: StateFlow<List<LaunchableApp>> = _apps.asStateFlow()

    private val _weather = MutableStateFlow<WeatherReading?>(null)
    val weather: StateFlow<WeatherReading?> = _weather.asStateFlow()

    private val _mediaAccess = MutableStateFlow(MediaListener.isGranted(app))
    val mediaAccess: StateFlow<Boolean> = _mediaAccess.asStateFlow()

    /** The active profile's history, newest first. */
    val historyItems: StateFlow<List<HistoryItem>> = settings.filterNotNull()
        .map { it.activeProfileId }.distinctUntilChanged()
        .flatMapLatest { history.observe(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        // Weather: show the last reading at once, then refresh for the chosen place every 30 minutes.
        viewModelScope.launch {
            repo.lastWeather.first()?.let { _weather.value = WeatherReading.fromJson(it) }
            settings.filterNotNull().map { it.place?.takeIf { _ -> it.showWeather } }.distinctUntilChanged().collect { place ->
                weatherJob?.cancel()
                if (place == null) return@collect
                weatherJob = viewModelScope.launch {
                    while (true) {
                        runCatching { withContext(Dispatchers.IO) { OpenMeteo.forecast(place) } }
                            .onSuccess { _weather.value = it; repo.saveWeather(it.toJson()) }
                        delay(30 * 60 * 1000L)
                    }
                }
            }
        }
        // A removed profile takes its history with it.
        viewModelScope.launch {
            settings.filterNotNull().map { s -> s.profiles.map { it.id } }.distinctUntilChanged().collect { ids ->
                history.deleteOtherProfiles(ids)
            }
        }
    }

    private var weatherJob: kotlinx.coroutines.Job? = null

    fun refreshApps() {
        viewModelScope.launch(Dispatchers.Default) { _apps.value = Apps.load(getApplication()) }
    }

    fun refreshMediaAccess() {
        _mediaAccess.value = MediaListener.isGranted(getApplication())
    }

    fun update(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch { repo.update(transform) }
    }

    /** A new place clears the old reading so the home never shows one town's weather under another's name. */
    fun choosePlace(place: PlaceResult) {
        _weather.value = null
        update { it.copy(place = app.ridge.launcher.data.Place(place.shortName, place.latitude, place.longitude)) }
    }

    suspend fun searchPlaces(query: String): List<PlaceResult> = withContext(Dispatchers.IO) { OpenMeteo.search(query) }

    fun launch(packageName: String) {
        Apps.launch(getApplication(), packageName)
    }

    /** Resume a card: the app's own "what's playing" intent while we still hold it, otherwise open the app. */
    fun resume(item: HistoryItem) {
        val intent = Sessions.intentFor(item.packageName, item.title)
        val sent = intent != null && runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                val opts = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                intent.send(getApplication(), 0, null, null, null, null, opts.toBundle())
            } else intent.send()
        }.isSuccess
        if (!sent) launch(item.packageName)
    }

    /** The TV's own Android settings, for anything Ridge doesn't cover. */
    fun openTvSettings() {
        val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(intent) }
    }

    companion object {
        private const val DEFAULT_DOCK_SIZE = 6

        /** The dock as installed apps: the saved order, or the first few apps until the user edits it. */
        fun dockApps(settings: LauncherSettings, apps: List<LaunchableApp>): List<LaunchableApp> {
            val byPkg = apps.associateBy { it.packageName }
            val saved = settings.dock ?: return apps.take(DEFAULT_DOCK_SIZE)
            return saved.mapNotNull { byPkg[it] }
        }
    }
}
