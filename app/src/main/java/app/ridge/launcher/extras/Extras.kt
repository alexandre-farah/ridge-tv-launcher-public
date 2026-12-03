package app.ridge.launcher.extras

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class CalEvent(val key: String, val title: String, val where: String, val start: Long, val end: Long, val allDay: Boolean) {
    fun over(now: Long) = !(end > now || (end == start && start >= now))
}

/** Today's and tomorrow's events as last fetched, and which ones the Day card has already shown. */
data class CalendarState(val fetchedAt: Long, val events: List<CalEvent>, val seen: Set<String>, val seenSoon: Set<String>) {
    fun on(dayStart: Long, dayEnd: Long) = events.filter { it.start < dayEnd && (it.end > dayStart || it.start >= dayStart) }
        .sortedWith(compareByDescending<CalEvent> { it.allDay }.thenBy { it.start }.thenBy { it.title })

    fun startingSoon(today: List<CalEvent>, now: Long) = today.filter { !it.allDay && it.start > now && it.start - now <= SOON_MS }

    /** The red mark: an event today not yet seen on the card, or one starting within the hour not seen in that hour. */
    fun alert(today: List<CalEvent>, now: Long) =
        today.any { it.end > now && it.key !in seen } || startingSoon(today, now).any { it.key !in seenSoon }

    private companion object { const val SOON_MS = 60 * 60 * 1000L }
}

/**
 * The calendar and lights button brought over from My TV Home. [refreshWhileVisible] checks the calendar every
 * 30 s while Ridge is on screen; after a failure it waits 1, 2, 4 and up to 10 minutes, keeping the last list.
 */
class Extras(context: Context) {
    private val prefs = context.getSharedPreferences("extras", Context.MODE_PRIVATE)

    private val _calendar = MutableStateFlow(load())
    /** Null without a calendar link (or before the first successful fetch): the Day button stays hidden. */
    val calendar = _calendar.asStateFlow()

    private val _lights = MutableStateFlow(prefs.getString(LIGHTS, "on")!!)
    /** "on", "off" or "dim". The bulbs can't be read, so this is what the button last did. */
    val lights = _lights.asStateFlow()

    private var waitMinutes = 0
    private var holdUntil = 0L
    private val agenda = Agenda(context.applicationContext, ::onCalendar)

    suspend fun refreshWhileVisible() {
        while (true) {
            if (System.currentTimeMillis() >= holdUntil) agenda.refresh()
            delay(30_000)
        }
    }

    fun markSeen(today: List<CalEvent>) {
        val state = _calendar.value ?: return
        val keys = state.events.map { it.key }.toSet()
        val seen = (state.seen + today.map { it.key }) intersect keys
        val soon = (state.seenSoon + state.startingSoon(today, System.currentTimeMillis()).map { it.key }) intersect keys
        if (seen == state.seen && soon == state.seenSoon) return
        prefs.edit().putStringSet(SEEN, seen).putStringSet(SOON, soon).apply()
        _calendar.value = state.copy(seen = seen, seenSoon = soon)
    }

    fun setLights(home: Activity, mode: String) {
        if (!Lights.tryStart()) return
        _lights.value = mode
        prefs.edit().putString(LIGHTS, mode).apply()
        Lights.send(home, Lights.commandFor(mode))
    }

    private fun onCalendar(json: String) {
        val result = runCatching { JSONObject(json) }.getOrNull() ?: return
        when {
            result.optBoolean("ok") -> {
                waitMinutes = 0
                prefs.edit().putString(CALENDAR, json).putLong(AT, System.currentTimeMillis()).apply()
                _calendar.value = load()
            }
            result.optString("error") == "no-link" -> {
                prefs.edit().remove(CALENDAR).apply()
                _calendar.value = null
            }
            else -> {
                waitMinutes = if (waitMinutes == 0) 1 else minOf(10, waitMinutes * 2)
                holdUntil = System.currentTimeMillis() + waitMinutes * 60_000L
            }
        }
    }

    private fun load(): CalendarState? = runCatching {
        val a = JSONObject(prefs.getString(CALENDAR, null) ?: return null).getJSONArray("events")
        val events = (0 until a.length()).map { i ->
            a.getJSONObject(i).let { CalEvent(it.getString("k"), it.getString("t"), it.optString("w"), it.getLong("s"), it.getLong("e"), it.getBoolean("a")) }
        }
        CalendarState(prefs.getLong(AT, 0), events, prefs.getStringSet(SEEN, emptySet())!!.toSet(), prefs.getStringSet(SOON, emptySet())!!.toSet())
    }.getOrNull()

    private companion object {
        const val CALENDAR = "calendar"
        const val AT = "calendar_at"
        const val SEEN = "calendar_seen"
        const val SOON = "calendar_soon"
        const val LIGHTS = "lights_mode"
    }
}
