@file:OptIn(ExperimentalComposeUiApi::class)

package app.ridge.launcher.ui

import app.ridge.launcher.data.Suggestion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import app.ridge.launcher.R
import app.ridge.launcher.extras.CalEvent
import app.ridge.launcher.extras.CalendarState
import app.ridge.launcher.media.Track
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the home screen needs for the features brought over from My TV Home. */
class HomeExtras(
    val track: Track?,
    val calendar: CalendarState?,
    /** "on", "off" or "dim"; null when the lights button is switched off in Settings. */
    val lights: String?,
    val playPause: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val setLights: (String) -> Unit,
    val markSeen: (List<CalEvent>) -> Unit,
    /** What the dock's apps suggest, for the rows under the dock. */
    val suggestions: List<Suggestion> = emptyList(),
    val openSuggestion: (Suggestion) -> Unit = {},
)

private val Warm = Color(0xFFFFD36A)
private val Amber = Color(0xFFC98A3A)
private val CardWhite = Color(0xFFF2F2F0)
private val CardMuted = Color(0xFF8A8A87)

/** A square button at the top right: one block icon, the same size and focus look for all. */
@Composable
fun RoundButton(
    icon: List<String>,
    label: String,
    modifier: Modifier,
    tint: Color? = null,
    glow: Boolean = false,
    badge: Boolean = false,
    onFocus: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) focusLog(label); onFocus(focused) }
    Box {
        Box(
            modifier
                .size(70.px)
                .selectionRing(focused, 4, Ink.Line, shape = ButtonShape)
                .clip(ButtonShape)
                .background(if (focused) Ink.FocusFill else Ink.PillGroup)
                .clickable(interactionSource = source, indication = null, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            // On the solid white selection of the accent style, the yellow would not read: plain dark icon.
            val plain = if (focused) Ink.OnFocusFill else Ink.Paper
            val ink = if (tint == null || (focused && Ink.OnFocusFill == Ink.Bg)) plain else tint
            PixelIcon(icon, ink, fill = if (glow) ink.copy(alpha = .35f) else null)
        }
        if (badge) {
            Box(Modifier.align(Alignment.TopEnd).size(24.px).clip(ChipShape).background(Ink.Accent), contentAlignment = Alignment.Center) {
                Mono("!", 16, color = Ink.Bg, tracking = 0, bold = true)
            }
        }
    }
}

/** OK: off when on or dimmed, normal when off. Hold OK: movie night, or back to normal from it. */
@Composable
fun LightsButton(mode: String, onFocus: (Boolean) -> Unit, set: (String) -> Unit) {
    RoundButton(
        icon = PixelIcons.Bulb,
        label = "Lights",
        modifier = Modifier.onLongOk { set(if (mode == "dim") "on" else "dim") },
        tint = when (mode) { "on" -> Warm; "dim" -> Amber; else -> null },
        glow = mode == "on",
        onFocus = onFocus,
        onClick = { set(if (mode == "off") "on" else "off") },
    )
}

private fun dayStart(offset: Long): Long =
    LocalDate.now().plusDays(offset).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun CalendarState.today() = on(dayStart(0), dayStart(1))

private fun clockTime(ms: Long, clock24: Boolean) =
    formatTime(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime(), clock24)

/**
 * Today's plan, narrow so it starts where the clock's last digit ends, and as long as it needs to be:
 * each event's time, and beside it the name with how long until it starts. Finished events are grey;
 * once today is done, tomorrow's first two.
 */
@Composable
fun DayCard(calendar: CalendarState, clock24: Boolean, modifier: Modifier) {
    val now = System.currentTimeMillis()
    val today = calendar.today()
    val left = today.filter { !it.over(now) }
    val next = left.firstOrNull { !it.allDay }
    val shape = CardShape
    Column(
        modifier.width(408.px).clip(shape).background(Color(0xF2141415)).edge(shape, 1, Color(0x40FFFFFF)).padding(horizontal = 22.px, vertical = 26.px),
        verticalArrangement = Arrangement.spacedBy(20.px),
    ) {
        Mono("Today", 22, color = CardWhite, bold = true)
        if (left.isEmpty()) {
            Mono(if (today.isEmpty()) "Nothing today" else "All done today", 17, color = CardMuted)
            val tomorrow = calendar.on(dayStart(1), dayStart(2)).filter { it.start >= dayStart(1) }.take(2)
            if (tomorrow.isNotEmpty()) Mono("Tomorrow", 22, color = CardWhite, bold = true)
            tomorrow.forEach { EventRow(it, now, next = false, clock24, countdown = false) }
        } else {
            // Six events at most; finished ones make room first.
            val finished = today.takeWhile { it.over(now) }.size
            val from = minOf(finished, (today.size - 6).coerceAtLeast(0))
            today.drop(from).take(6).forEach { EventRow(it, now, next = it == next, clock24, countdown = true) }
            val more = today.size - from - 6
            if (more > 0) Mono("+ $more more later", 15, color = CardMuted)
        }
        if (now - calendar.fetchedAt > 2 * 3_600_000L) {
            Mono("From ${clockTime(calendar.fetchedAt, clock24)} (offline)", 15, color = CardMuted)
        }
    }
}

/** "in 45 min", "in 2 h 10 min", "now · 20 min left", "done". */
private fun untilText(e: CalEvent, now: Long): String? = when {
    e.allDay -> null
    e.over(now) -> "done"
    e.start <= now -> "now · ${span(e.end - now)} left"
    else -> "in ${span(e.start - now)}"
}

private fun span(ms: Long): String {
    val minutes = ((ms + 59_999) / 60_000).coerceAtLeast(1)
    return when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0L -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

@Composable
private fun EventRow(e: CalEvent, now: Long, next: Boolean, clock24: Boolean, countdown: Boolean) {
    val over = e.over(now)
    val detail = listOfNotNull(
        if (countdown) untilText(e, now) else null,
        e.where.substringBefore(',').takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
        // A small square marks the current or next event.
        Box(Modifier.padding(top = 8.px).size(8.px).background(if (next) CardWhite else Color.Transparent))
        Mono(if (e.allDay) "All\nday" else clockTime(e.start, clock24), 18, Modifier.width(66.px), color = if (over) CardMuted else CardWhite, tracking = 0, bold = next, maxLines = 2)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.px)) {
            Mono(e.title, 18, color = if (over) CardMuted else CardWhite, tracking = 0, maxLines = 3, ellipsis = true)
            if (detail.isNotEmpty()) Mono(detail, 15, color = if (next) CardWhite else CardMuted, tracking = 0, maxLines = 2, ellipsis = true)
        }
    }
}

/** The live music card under the clock: cover, song, progress and previous / play-pause / next. */
@Composable
fun MusicCard(
    track: Track,
    extras: HomeExtras,
    playRequester: FocusRequester,
    up: FocusRequester,
    down: FocusRequester,
    onFocus: (Boolean) -> Unit,
) {
    val shape = CardShape
    Row(
        Modifier.width(920.px).clip(shape).background(Ink.Glass).edge(shape, 1, Ink.Line).padding(18.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(22.px),
    ) {
        Box(Modifier.size(96.px).clip(ChipShape).background(Ink.LineSoft)) {
            track.art?.let { art ->
                Image(remember(art) { art.asImageBitmap() }, null, Modifier.size(96.px), contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.px)) {
            Mono(track.title, 23, tracking = 1, bold = true, ellipsis = true)
            Mono(listOf(track.artist, track.app).filter { it.isNotBlank() }.joinToString(" · "), 15, color = Ink.Grey, ellipsis = true)
            if (track.durationMs > 0) Progress(track)
        }
        val side = Modifier.focusProperties { this.up = up; this.down = down }
        MediaButton(Media.Previous, side.focusProperties { left = FocusRequester.Cancel }, onFocus, extras.previous)
        MediaButton(if (track.playing) Media.Pause else Media.Play, side.focusRequester(playRequester), onFocus, extras.playPause)
        MediaButton(Media.Next, side.focusProperties { right = FocusRequester.Cancel }, onFocus, extras.next)
    }
}

/** The bar moves on its own between the app's updates. */
@Composable
private fun Progress(track: Track) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(track) {
        do { now = SystemClock.elapsedRealtime(); delay(1000) } while (track.playing)
    }
    val position = track.positionMs + if (track.playing) (now - track.at).coerceAtLeast(0) else 0
    val done = (position.toFloat() / track.durationMs).coerceIn(0f, 1f)
    val played = Ink.Paper
    val left = Ink.Line
    // A row of small blocks rather than a smooth bar.
    Canvas(Modifier.fillMaxWidth().height(6.px)) {
        val count = 80
        val pitch = size.width / count
        for (i in 0 until count) {
            drawRect(if (i < done * count) played else left, Offset(i * pitch, 0f), Size(pitch * .75f, size.height))
        }
    }
}

private enum class Media { Previous, Play, Pause, Next }

@Composable
private fun MediaButton(kind: Media, modifier: Modifier, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) focusLog("media $kind"); onFocus(focused) }
    Box(
        modifier
            .size(64.px)
            .selectionRing(focused, 4, Ink.Line, idleWidth = 2, shape = ButtonShape)
            .clip(ButtonShape)
            .background(if (focused) Ink.FocusFill else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val colour = if (focused) Ink.OnFocusFill else Ink.Paper
        val rows = when (kind) {
            Media.Play -> PixelIcons.Play
            Media.Pause -> PixelIcons.Pause
            Media.Next -> PixelIcons.Next
            Media.Previous -> PixelIcons.Previous
        }
        PixelIcon(rows, colour)
    }
}
