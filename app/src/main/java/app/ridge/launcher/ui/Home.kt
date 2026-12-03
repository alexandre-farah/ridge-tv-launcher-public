@file:OptIn(ExperimentalComposeUiApi::class)

package app.ridge.launcher.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.focusable
import androidx.compose.runtime.MutableIntState
import app.ridge.launcher.data.Suggestion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.BackHandler
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import app.ridge.launcher.data.Condition
import app.ridge.launcher.data.DaySlot
import app.ridge.launcher.data.Photo
import app.ridge.launcher.data.Photos
import app.ridge.launcher.data.HistoryItem
import app.ridge.launcher.data.UpNextItem
import app.ridge.launcher.data.WeatherReading
import app.ridge.launcher.data.Wmo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import app.ridge.launcher.R
import app.ridge.launcher.data.LaunchableApp
import app.ridge.launcher.data.LauncherSettings
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun rememberNow(): LocalDateTime {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay((60 - value.second).coerceAtLeast(1) * 1000L)
        }
    }
    return now
}

private val TIME_24 = DateTimeFormatter.ofPattern("HH:mm")
private val TIME_12 = DateTimeFormatter.ofPattern("h:mm")

fun formatTime(t: LocalDateTime, h24: Boolean): String = t.format(if (h24) TIME_24 else TIME_12)

/** The big dot-matrix clock: Doto 900, 360 px, top 130 px, centred. Only the ridge's peaks touch the digits. */
@Composable
fun BigClock(text: String, shadow: Boolean = false, top: Int = 130, size: Int = 360, font: String = "dot") {
    val face = clockFace(font)
    val k = size / 360f
    BasicText(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(top = (top + face.dy * k).px),
        style = TextStyle(
            fontFamily = face.family,
            fontWeight = face.weight,
            fontSize = (size * face.scale).tx,
            lineHeight = (size * face.scale).tx,
            letterSpacing = (face.spacing * k).tx,
            color = Ink.Paper,
            // A faint lift so white digits still read on bright sky, without a dark halo on the photo.
            shadow = if (shadow) Shadow(Color(0x38000000), Offset(0f, 2f), blurRadius = 16f) else null,
            textAlign = TextAlign.Center,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        ),
    )
}

@Composable
fun HomeScreen(
    settings: LauncherSettings,
    dock: List<LaunchableApp>,
    apps: List<LaunchableApp>,
    weather: WeatherReading?,
    history: List<HistoryItem>,
    mediaAccess: Boolean,
    previewSky: Condition?,
    photo: Photo?,
    animate: Boolean,
    resetKey: Int,
    gearRequester: FocusRequester,
    onLaunch: (String) -> Unit,
    onResume: (HistoryItem) -> Unit,
    upNext: List<UpNextItem>,
    artFallback: Map<String, String>,
    onOpenUpNext: (UpNextItem) -> Unit,
    onSwitchProfile: (String) -> Unit,
    onOpenSettings: () -> Unit,
    allAppsOpen: Boolean,
    onOpenAllApps: () -> Unit,
    onRemoveCard: (packageName: String, title: String) -> Unit,
    extras: HomeExtras,
) {
    // Which dock app is selected. Read only inside the hint and the shelf, so moving along the dock
    // recomposes those two small pieces, never the whole home screen (which used to rebuild the dock).
    val selected = remember { mutableStateOf<String?>(null) }
    // 0 the home screen; 1 and 2 the two rows under the dock (suggestions, then keep watching or playlists).
    var level by remember { mutableIntStateOf(0) }
    val shelf = level > 0
    val rowCount = remember { mutableIntStateOf(1) }
    val firstApp = remember { FocusRequester() }
    val dockGroup = remember { FocusRequester() }
    val firstCard = remember { FocusRequester() }
    val appRequesters = remember(dock.size) { List(dock.size) { FocusRequester() } }
    val topRow = remember { FocusRequester() }
    val musicCaption = remember { FocusRequester() }
    val now = rememberNow()
    // The live music card (it replaces "Continue listening" while a song is playing or paused) and the Day card.
    val track = extras.track
    val playButton = remember { FocusRequester() }
    var musicFocused by remember { mutableStateOf(false) }
    var dayOpen by remember { mutableStateOf(false) }
    LaunchedEffect(resetKey) { dayOpen = false }
    LaunchedEffect(dayOpen, extras.calendar) { if (dayOpen) extras.calendar?.let { extras.markSeen(it.today()) } }
    // A card that vanishes under the focus hands it back to the dock.
    LaunchedEffect(track == null) {
        if (track == null && musicFocused) { musicFocused = false; withFrameNanos { }; runCatching { firstApp.requestFocus() } }
    }
    // The last song played, for a while after it stops ("Continue listening", Settings > Keep watching).
    val musicApps = remember(apps) { apps.filter { it.isMusic }.map { it.packageName }.toSet() }
    val lastMusic = remember(history, musicApps, settings.musicCaption, settings.musicHours, now) {
        if (settings.musicCaption == "off") null
        else history.firstOrNull {
            !it.isOpened && it.packageName in musicApps &&
                System.currentTimeMillis() - it.updatedAt < settings.musicHours * 3_600_000L
        }
    }
    // Where the clock's digits end, so the caption sits just under them (photos place the clock per photo).
    var clockBottom by remember { mutableIntStateOf(520) }

    // Start (and come back to Home) with focus on the first dock app.
    LaunchedEffect(resetKey, dock.isNotEmpty()) {
        level = 0
        if (dock.isNotEmpty()) { withFrameNanos { }; runCatching { firstApp.requestFocus() } }
    }
    fun closeShelf() {
        level = 0
        // Back up to the app the rows belong to.
        val from = appRequesters.getOrNull(dock.indexOfFirst { it.packageName == selected.value }) ?: firstApp
        runCatching { from.requestFocus() }.onFailure { runCatching { firstApp.requestFocus() } }
    }
    BackHandler(enabled = shelf) { if (level > 1) level-- else closeShelf() }
    BackHandler(enabled = dayOpen) { dayOpen = false }
    // After a long press removes a card, focus moves to the first card left, or back to the dock.
    val scope = rememberCoroutineScope()
    val removeCard = { pkg: String, title: String ->
        onRemoveCard(pkg, title)
        scope.launch {
            kotlinx.coroutines.delay(350)
            runCatching { firstCard.requestFocus() }.onFailure { closeShelf() }
        }
        Unit
    }
    // Coming back from All apps: focus returns to the dock's last app, where Right opened it.
    var allAppsWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(allAppsOpen) {
        if (allAppsOpen) allAppsWasOpen = true
        else if (allAppsWasOpen && appRequesters.isNotEmpty()) { withFrameNanos { }; runCatching { appRequesters.last().requestFocus() } }
    }
    // The shelf's cards are only built while it is showing; give them a frame, then focus the first.
    LaunchedEffect(level) {
        if (level > 0) { withFrameNanos { }; withFrameNanos { }; runCatching { firstCard.requestFocus() } }
    }

    val progress by animateFloatAsState(
        targetValue = if (shelf) 1f else 0f,
        animationSpec = tween(420, easing = CubicBezierEasing(.2f, .7f, .2f, 1f)),
        label = "shelf",
    )
    val lift = with(LocalDensity.current) { 480.px.toPx() }
    // Weather on the wallpaper.
    val condition = previewSky ?: weather?.takeIf { settings.weatherActive && settings.weatherEffects }
        ?.let { Wmo.condition(it.code, it.isDay) }
    val fx = remember { WeatherFx() }
    var frame by remember { mutableLongStateOf(0L) }
    val stillOnly = rememberAnimationsOff()
    val solid = Solids.byId(settings.wallpaper)
    // Photos and solids have no drawn sky, so only weather in the air plays on them.
    val photoMode = photo != null || solid != null
    LaunchedEffect(condition, animate, photoMode) {
        if (condition == null) { frame = -1L; return@LaunchedEffect }
        if (fx.condition != condition) fx.reset(condition)
        // Draw once and stop when nothing visible moves (a photo has no sky layer), so an idle home
        // screen stops redrawing 60 times a second.
        val moves = fx.airMoves || (!photoMode && fx.skyMoves)
        if (!animate || stillOnly || !moves) { fx.step(0f); frame++; return@LaunchedEffect }
        var last = 0L
        while (true) {
            withFrameNanos { t ->
                val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.05f)
                last = t
                fx.step(dt)
                frame = t
            }
        }
    }
    val (sunColorTarget, sunAlphaTarget) = WeatherFx.sunLook(condition)
    val sunColor by animateColorAsState(sunColorTarget, tween(1200), label = "sunColor")
    val sunAlpha by animateFloatAsState(sunAlphaTarget, tween(1200), label = "sunAlpha")
    val scene = Scenes.byId(settings.wallpaper)
    val night by animateFloatAsState(if (condition?.night == true) 1f else 0f, tween(1500), label = "night")

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onPreviewKeyEvent { e ->
                when {
                    level == 0 || e.type != KeyEventType.KeyDown -> false
                    e.key == Key.DirectionUp -> { if (level > 1) level-- else closeShelf(); true }
                    e.key == Key.DirectionDown -> { if (level < rowCount.intValue) level++; true }
                    else -> false
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .requiredHeight(1560.px)
                .graphicsLayer { translationY = -lift * progress },
        ) {
            Box(Modifier.fillMaxWidth().height(1080.px)) {
                if (photo != null) {
                    // The photo already shows the sky, so only weather in the air plays on top of it.
                    val context = LocalContext.current
                    val behind = settings.clockBehind
                    val look by produceState<PhotoLook?>(null, photo.asset, behind) {
                        value = withContext(Dispatchers.IO) {
                            Photos.load(context, photo.asset, 1920)?.let { img ->
                                if (!behind) PhotoLook(img, null, 130, 360)
                                else Photos.placement(context, photo).let { p -> PhotoLook(img, Photos.loadMask(context, photo), p.clockTop, p.clockSize) }
                            }
                        }
                    }
                    SideEffect { clockBottom = look?.let { it.clockTop + it.clockSize + 30 } ?: 520 }
                    PhotoWallpaper(
                        look = look,
                        modifier = Modifier.fillMaxSize(),
                        airFx = if (condition != null) ({ frame; fx.drawAir(this) }) else null,
                    ) { clockTop, clockSize ->
                        BigClock(formatTime(now, settings.clock24), shadow = true, top = clockTop, size = clockSize, font = settings.clockFont)
                    }
                } else if (solid != null || scene == null) {
                    SideEffect { clockBottom = 520 }
                    SolidWallpaper(
                        color = solid?.let { Solids.colorOf(it, Color(settings.accent)) } ?: Color.Black,
                        modifier = Modifier.fillMaxSize(),
                        airFx = if (condition != null) ({ frame; fx.drawAir(this) }) else null,
                    ) {
                        BigClock(formatTime(now, settings.clock24), font = settings.clockFont)
                    }
                } else {
                    SideEffect { clockBottom = 520 }
                    Wallpaper(
                        scene = scene,
                        modifier = Modifier.fillMaxSize(),
                        sunColor = sunColor,
                        sunAlpha = sunAlpha,
                        night = night,
                        skyFx = if (condition != null) ({ frame; fx.drawSky(this, scene.sun) }) else null,
                        airFx = if (condition != null) ({ frame; fx.drawAir(this) }) else null,
                    ) {
                        BigClock(formatTime(now, settings.clock24), font = settings.clockFont)
                    }
                }
                DotGrid()
                if (track != null) {
                    // Kept clear of the dock whatever height the photo puts the clock at.
                    Box(Modifier.fillMaxWidth().padding(top = clockBottom.coerceAtMost(660).px), contentAlignment = Alignment.TopCenter) {
                        MusicCard(track, extras, playButton, up = topRow, down = dockGroup) { focused ->
                            if (focused) { musicFocused = true; if (level == 0) selected.value = null }
                        }
                    }
                } else lastMusic?.let { item ->
                    Box(Modifier.fillMaxWidth().padding(top = clockBottom.px), contentAlignment = Alignment.TopCenter) {
                        MusicCaption(
                            item = item,
                            style = settings.musicCaption,
                            modifier = Modifier
                                .focusRequester(musicCaption)
                                .focusProperties { up = topRow; down = dockGroup },
                            onClick = { onLaunch(item.packageName) },
                        )
                    }
                }
                Header(
                    date = now.format(DateTimeFormatter.ofPattern("EEE d MMM")),
                    place = settings.place?.name?.substringBefore(',')?.takeIf { settings.weatherActive },
                    reading = weather?.takeIf { settings.weatherActive },
                    settings = settings,
                    gearRequester = gearRequester,
                    topRowRequester = topRow,
                    dockRequester = if (track != null) playButton else dockGroup,
                    extras = extras,
                    dayOpen = dayOpen,
                    onDay = { dayOpen = it },
                    onTopRowFocus = { if (level == 0) selected.value = null; musicFocused = false },
                    onSwitchProfile = onSwitchProfile,
                    onOpenSettings = onOpenSettings,
                )
                if (dayOpen) extras.calendar?.let {
                    DayCard(it, settings.clock24, Modifier.align(Alignment.TopEnd).padding(top = 154.px, end = 40.px))
                }
                Column(
                    Modifier.fillMaxWidth().padding(top = 836.px),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.px),
                ) {
                    Row(
                        Modifier.focusRequester(dockGroup).focusRestorer().focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(40.px),
                    ) {
                        dock.forEachIndexed { i, app ->
                            DockApp(
                                app = app,
                                // Explicit neighbours: Left and Right only ever move along the dock, and stop at the ends.
                                modifier = Modifier
                                    .then(if (i == 0) Modifier.focusRequester(firstApp) else Modifier)
                                    .focusRequester(appRequesters[i])
                                    .focusProperties {
                                        left = if (i > 0) appRequesters[i - 1] else FocusRequester.Cancel
                                        right = if (i < dock.lastIndex) appRequesters[i + 1] else FocusRequester.Cancel
                                        up = if (track != null) playButton else if (lastMusic != null) musicCaption else topRow
                                    },
                                onFocus = { if (level == 0) selected.value = app.packageName; musicFocused = false },
                                onClick = { onLaunch(app.packageName) },
                                onDown = { level = 1 },
                                onRight = if (i == dock.lastIndex) onOpenAllApps else null,
                            )
                        }
                    }
                    DockHint(selected, dock, level)
                }
            }
            ShelfArea(
                modifier = Modifier.offset(y = 1080.px),
                visible = { level > 0 || progress > 0f },
                level = { level },
                rowCount = rowCount,
                suggestions = extras.suggestions,
                openSuggestion = extras.openSuggestion,
                selected = selected,
                dock = dock,
                apps = apps,
                history = history,
                upNext = upNext,
                artFallback = artFallback,
                now = now,
                settings = settings,
                mediaAccess = mediaAccess,
                firstCard = firstCard,
                onResume = onResume,
                onOpenUpNext = onOpenUpNext,
                onRemoveCard = removeCard,
            )
        }
    }
}

/**
 * Today's low to high as a line with a mark for every degree, a dot on the temperature now,
 * and the sky in words on the right.
 */
@Composable
private fun TemperatureScale(w: WeatherReading, fahrenheit: Boolean) {
    fun d(c: Double) = (if (fahrenheit) c * 9 / 5 + 32 else c).roundToInt()
    val low = d(w.low)
    val steps = (d(w.high) - low).coerceAtLeast(1)
    // Whole degrees, so the dot sits on a mark and the marks can be counted.
    val now = (d(w.temperature) - low).coerceIn(0, steps)
    val track = Ink.Line
    val paper = Ink.Paper
    Row(Modifier.padding(vertical = 4.px), verticalAlignment = Alignment.CenterVertically) {
        Mono("$low°", 18, color = Ink.Muted)
        Spacer(Modifier.width(14.px))
        Canvas(Modifier.width(192.px).height(22.px).semantics { contentDescription = "Now ${d(w.temperature)}°" }) {
            val dot = size.height * .36f
            val line = size.height * .09f
            val mark = size.height * .135f   // half a mark's height
            val y = size.height / 2
            fun at(i: Int) = dot + (size.width - 2 * dot) * i / steps
            val x = at(now)
            drawLine(track, Offset(at(0), y), Offset(at(steps), y), line)
            drawLine(paper.copy(alpha = .6f), Offset(at(0), y), Offset(x, y), line)
            for (i in 0..steps) {
                drawLine(if (i <= now) paper.copy(alpha = .6f) else track, Offset(at(i), y - mark), Offset(at(i), y + mark), line)
            }
            drawCircle(paper.copy(alpha = .18f), size.height / 2, Offset(x, y))
            drawCircle(paper, dot, Offset(x, y))
        }
        Spacer(Modifier.width(14.px))
        Mono("${d(w.high)}°", 18, color = Ink.Muted)
        val sky = Wmo.describe(w.code)
        if (sky.isNotEmpty()) {
            Spacer(Modifier.width(28.px))
            Mono(sky, 18, color = Ink.Paper)
        }
    }
}

/** Air, today's peak UV and humidity as three small signs with one value each. */
@Composable
private fun Conditions(w: WeatherReading) {
    Row(horizontalArrangement = Arrangement.spacedBy(30.px), verticalAlignment = Alignment.CenterVertically) {
        w.airWord?.let { Sign(PixelIcons.Air, it) }
        w.uv?.let { Sign(PixelIcons.Sun, "${it.roundToInt()}") }
        w.humidity?.let { Sign(PixelIcons.Drop, "$it%") }
    }
}

@Composable
private fun Sign(icon: List<String>, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.px), verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(icon, Ink.Muted)
        Mono(value, 18, color = Ink.Grey)
    }
}

/** The photo for right now when the wallpaper is set to Photos, otherwise null. */
@Composable
fun rememberCurrentPhoto(settings: LauncherSettings, weather: WeatherReading?, previewSky: Condition?, now: LocalDateTime): Photo? {
    val context = LocalContext.current
    val all = remember { Photos.all(context) }
    if (settings.wallpaper != Photos.WALLPAPER_ID) return null
    val reading = weather?.takeIf { settings.weatherActive }
    val sky = previewSky?.sky ?: reading?.let { Wmo.condition(it.code, it.isDay).sky }
    val slot = if (previewSky?.night == true) DaySlot.Night else Photos.slot(now, reading?.sunriseTime, reading?.sunsetTime)
    return Photos.pick(all, slot, sky, now)
}

/** True when the TV's "Remove animations" accessibility setting is on: draw one still frame instead. */
@Composable
fun rememberAnimationsOff(): Boolean {
    val context = LocalContext.current
    return remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

@Composable
private fun Header(
    date: String,
    place: String?,
    reading: WeatherReading?,
    settings: LauncherSettings,
    gearRequester: FocusRequester,
    topRowRequester: FocusRequester,
    dockRequester: FocusRequester,
    extras: HomeExtras,
    dayOpen: Boolean,
    onDay: (Boolean) -> Unit,
    onTopRowFocus: () -> Unit,
    onSwitchProfile: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 96.px, end = 96.px, top = 64.px),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
            Mono(if (place != null) "$place · $date" else date, 22)
            if (reading != null) {
                TemperatureScale(reading, settings.fahrenheit)
                Conditions(reading)
            }
        }
        Row(
            Modifier
                .focusRequester(topRowRequester)
                .focusProperties { down = dockRequester }
                .focusRestorer()
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(16.px),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (settings.profiles.size > 1) {
                val shape = RoundedCornerShape(percent = 50)
                Row(
                    Modifier.clip(shape).background(Ink.PillGroup).border(1.px, Ink.PillLine, shape).padding(6.px),
                    horizontalArrangement = Arrangement.spacedBy(6.px),
                ) {
                    settings.profiles.forEach { p ->
                        ProfilePill(
                            name = p.name,
                            active = p.id == settings.activeProfileId,
                            onFocus = onTopRowFocus,
                            onClick = { onSwitchProfile(p.id) },
                        )
                    }
                }
            }
            extras.lights?.let { mode ->
                LightsButton(mode, onFocus = { if (it) onTopRowFocus() }, set = extras.setLights)
            }
            extras.calendar?.let { calendar ->
                RoundButton(
                    icon = PixelIcons.Calendar,
                    label = "Today",
                    modifier = Modifier,
                    badge = !dayOpen && calendar.alert(calendar.today(), System.currentTimeMillis()),
                    // The card only stays while its button is selected.
                    onFocus = { if (it) onTopRowFocus() else onDay(false) },
                    onClick = { onDay(!dayOpen) },
                )
            }
            GearButton(Modifier.focusRequester(gearRequester), onFocus = onTopRowFocus, onClick = onOpenSettings)
        }
    }
}

@Composable
private fun ProfilePill(name: String, active: Boolean, onFocus: () -> Unit, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) { focusLog("pill $name"); onFocus() } }
    val shape = RoundedCornerShape(percent = 50)
    Row(
        Modifier
            .height(56.px)
            .clip(shape)
            .background(if (active) Ink.Paper else Color.Transparent)
            .then(if (focused) Modifier.border(4.px, Ink.Focus, shape) else Modifier)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(start = 8.px, end = 24.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.px),
    ) {
        Box(
            Modifier.size(40.px).clip(CircleShape).background(if (active) Ink.Bg else Ink.LineSoft),
            contentAlignment = Alignment.Center,
        ) { Mono(name.take(1), 20, color = Ink.Paper, tracking = 0, bold = true) }
        Mono(name, 20, color = if (active) Ink.Bg else Ink.Grey)
    }
}

@Composable
private fun GearButton(modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    RoundButton(PixelIcons.Gear, "Settings", modifier, onFocus = { if (it) onFocus() }, onClick = onClick)
}

/** A dock app: the app's real icon in the round mask. Focus = selected: scale 1.14, selection ring, name shown. */
@Composable
private fun DockApp(
    app: LaunchableApp,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onDown: () -> Unit,
    onRight: (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) { focusLog("dock ${app.label}"); onFocus() } }
    val scale by animateFloatAsState(if (focused) 1.14f else 1f, tween(160), label = "dockScale")
    Column(
        Modifier.width(128.px),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Box(
            modifier
                .size(112.px)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .selectionRing(focused, 6, Ink.Line, outside = -2, shape = IconShape)
                .onPreviewKeyEvent { e ->
                    when {
                        e.type != KeyEventType.KeyDown -> false
                        e.key == Key.DirectionDown -> { onDown(); true }
                        e.key == Key.DirectionRight && onRight != null -> { onRight(); true }
                        else -> false
                    }
                }
                .clickable(interactionSource = source, indication = null, onClick = onClick)
                .padding(if (focused) 6.px else 1.px)
                .clip(IconShape)
                .background(iconBackground(focused)),
        ) {
            AppIcon(app, Modifier.fillMaxSize(), onLight = focused)
        }
        Mono(
            app.label,
            15,
            modifier = Modifier.offset(y = 12.px).wrapContentWidth(unbounded = true),
            color = if (focused) Ink.Paper else Color.Transparent,
            tracking = 1.5,
        )
    }
}

@Composable
private fun Hint(up: Boolean, text: String) {
    val shape = ButtonShape
    Row(
        Modifier
            .padding(top = 8.px)
            .height(48.px)
            .clip(shape)
            .edge(shape, 1, Ink.Line)
            .padding(horizontal = 22.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.px),
    ) {
        PixelIcon(if (up) PixelIcons.Up else PixelIcons.Down, Ink.Grey)
        Mono(text, 17, color = Ink.Grey)
    }
}

/** Keep watching: up to 8 cards, four on screen, scrolling sideways with focus from the active profile's history, newest first. */
@Composable
private fun Shelf(
    modifier: Modifier,
    title: String,
    scope: String,
    next: String,
    cards: List<ShelfCard>,
    appsByPkg: Map<String, LaunchableApp>,
    emptyText: String,
    firstCard: FocusRequester,
) {
    Column(
        modifier
            .fillMaxWidth()
            .height(480.px)
            .background(Ink.Bg)
            .padding(start = 96.px, end = 96.px, top = 40.px, bottom = 56.px),
        verticalArrangement = Arrangement.spacedBy(28.px),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.px)) {
            Mono(title, 26, bold = true)
            Box(Modifier.clip(ChipShape).background(Ink.Paper).padding(horizontal = 14.px, vertical = 6.px)) {
                Mono(scope, 18, color = Ink.Bg)
            }
            Spacer(Modifier.weight(1f))
            Mono(next, 18, color = Ink.Muted)
        }
        if (cards.isEmpty()) {
            val dash = with(LocalDensity.current) { 8.px.toPx() }
            val stroke = with(LocalDensity.current) { 1.px.toPx().coerceAtLeast(1f) }
            val radius = with(LocalDensity.current) { 20.px.toPx() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(233.px)
                    // An empty row still takes the focus, so the remote keeps working on it.
                    .focusRequester(firstCard)
                    .focusable()
                    .drawBehind {
                        drawRoundRect(
                            color = Color(0x33FFFFFF),
                            cornerRadius = CornerRadius(radius),
                            style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Mono(emptyText, 18, color = Ink.Muted)
            }
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).focusRestorer().focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(24.px),
            ) {
                cards.forEachIndexed { i, card ->
                    key(card.key) { HistoryCard(
                        card = card,
                        app = appsByPkg[card.packageName],
                        modifier = if (i == 0) Modifier.focusRequester(firstCard) else Modifier,
                        onClick = card.open,
                    ) }
                }
            }
        }
    }
}

/** "just now", "12 min ago", "3 h ago", "yesterday", "4 days ago". */
private fun ago(at: Long): String {
    val mins = ((System.currentTimeMillis() - at) / 60_000).coerceAtLeast(0)
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "$mins min ago"
        mins < 24 * 60 -> "${mins / 60} h ago"
        mins < 48 * 60 -> "yesterday"
        else -> "${mins / (24 * 60)} days ago"
    }
}

/** "S4 E7 · 24 min left · ends 21:27", from what the app told us. */
private fun metaLine(item: HistoryItem, now: LocalDateTime, clock24: Boolean): String {
    val parts = mutableListOf<String>()
    item.subtitle?.let { parts += it }
    if (item.durationMs > 0) {
        val leftMs = (item.durationMs - item.positionMs).coerceAtLeast(0)
        val mins = (leftMs / 60_000).toInt()
        parts += when {
            item.positionMs < 30_000 -> "from the start"
            mins >= 60 -> "${mins / 60} h ${mins % 60} min left"
            else -> "${mins.coerceAtLeast(1)} min left"
        }
        if (item.positionMs >= 30_000) parts += "ends " + formatTime(now.plusSeconds(leftMs / 1000), clock24)
    }
    return parts.joinToString(" · ")
}

@Composable
private fun HistoryCard(card: ShelfCard, app: LaunchableApp?, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) focusLog("card ${card.title}") }
    val from = card.artPath ?: card.artUrl
    val art by produceState(from?.let { CardArt.cached(it) }, from) {
        if (value == null) value = from?.let { path -> withContext(Dispatchers.IO) { CardArt.load(path) } }
    }
    val shape = CardShape
    Column(
        modifier.width(414.px).onLongOk(card.remove).clickable(interactionSource = source, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(233.px)
                .selectionRing(focused, 4, Color.Transparent, outside = -4, shape = shape)
                .clip(shape)
                .background(Brush.linearGradient(listOf(Color(0xFF3B3B3D), Color(0xFF161617)))),
        ) {
            val a = art
            if (a != null) {
                // Square covers and posters are shown whole; wide pictures fill the card.
                val whole = a.width < a.height * 1.2f   // 4:3 video thumbnails carry black bars: fill and trim them
                Image(a, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = if (whole) ContentScale.Fit else ContentScale.Crop)
                // Keeps the app name and progress bar readable on bright artwork.
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x55000000), Color.Transparent, Color(0x99000000)))))
            } else if (app != null) {
                AppIcon(app, Modifier.align(Alignment.Center).size(96.px).clip(IconShape))
            }
            // Apps' own pictures often carry a badge in that corner, so suggestions name the app underneath.
            if (card.artUrl == null) Mono(app?.label ?: "", 14, Modifier.align(Alignment.TopEnd).padding(top = 18.px, end = 18.px), color = Color(0xBFFFFFFF), tracking = 1.5)
            card.badge?.let { badge ->
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 18.px, start = 18.px)
                        .clip(ChipShape)
                        .background(Ink.Accent)
                        .padding(horizontal = 12.px, vertical = 5.px),
                ) { Mono(badge, 14, color = Ink.Bg, tracking = 1.5, bold = true) }
            }
            if (card.progress > 0f) {
                Canvas(Modifier.align(Alignment.BottomStart).padding(20.px).fillMaxWidth().height(6.px)) {
                    val count = 56
                    val pitch = size.width / count
                    for (n in 0 until count) {
                        drawRect(if (n < card.progress * count) Color(0xFFF2F2F0) else Color(0x55FFFFFF), Offset(n * pitch, 0f), Size(pitch * .75f, size.height))
                    }
                }
            }
        }
        Mono(card.title, 19, Modifier.fillMaxWidth(), tracking = 0, bold = true, ellipsis = true)
        Mono(card.meta, 15, Modifier.fillMaxWidth(), color = Ink.Muted, tracking = 1, ellipsis = true)
    }
}

/** One card on the Keep watching shelf: something part-watched, or the next episode of something finished. */
class ShelfCard(
    val key: String,
    val packageName: String,
    val title: String,
    val meta: String,
    val artPath: String?,
    val progress: Float,
    val badge: String?,
    val updatedAt: Long,
    val open: () -> Unit,
    /** Long-press OK: take the card off the shelf. */
    val remove: () -> Unit,
    /** A picture on the web, for what apps suggest. */
    val artUrl: String? = null,
)

/** The hint under the dock. Reads the selection itself, so a dock move only redraws this line. */
@Composable
private fun DockHint(selected: State<String?>, dock: List<LaunchableApp>, level: Int) {
    // Rows belong to an app, so with no dock app selected there is nothing to point at.
    val app = dock.firstOrNull { it.packageName == selected.value } ?: return
    // On the last app, Right opens every installed app; say so there.
    val more = if (app == dock.lastOrNull()) " · Right for all apps" else ""
    Hint(
        up = level > 0,
        text = when (level) {
            0 -> "${if (app.isMusic) "Recently played" else "For you"} · ${app.label}$more"
            1 -> "Back to home"
            else -> "Back up"
        },
    )
}

/** One of the rows under the dock. */
private class ShelfRow(val title: String, val cards: List<ShelfCard>, val empty: String)

/** The two rows under the selected dock app, only ever that app's own: Down, Down again, and Up back the same way. */
@Composable
private fun ShelfArea(
    modifier: Modifier,
    visible: () -> Boolean,
    level: () -> Int,
    rowCount: MutableIntState,
    suggestions: List<Suggestion>,
    openSuggestion: (Suggestion) -> Unit,
    selected: State<String?>,
    dock: List<LaunchableApp>,
    apps: List<LaunchableApp>,
    history: List<HistoryItem>,
    upNext: List<UpNextItem>,
    artFallback: Map<String, String>,
    now: LocalDateTime,
    settings: LauncherSettings,
    mediaAccess: Boolean,
    firstCard: FocusRequester,
    onResume: (HistoryItem) -> Unit,
    onOpenUpNext: (UpNextItem) -> Unit,
    onRemoveCard: (packageName: String, title: String) -> Unit,
) {
    // Hidden below the screen most of the time: building 8 cards on every dock move made moving slow.
    val show by remember { derivedStateOf(visible) }
    if (!show) return
    val selectedApp = dock.firstOrNull { it.packageName == selected.value } ?: return
    val appsByPkg = remember(apps) { apps.associateBy { it.packageName } }
    val shows = { pkg: String -> pkg == selectedApp.packageName && pkg !in settings.hiddenApps }
    // Dock apps that have never told Ridge what they play get a plain "opened" card instead.
    val watched = remember(history) { history.filter { !it.isOpened }.map { it.packageName }.toSet() }
    val dockPkgs = remember(dock) { dock.map { it.packageName }.toSet() }
    val own = (
        history.filter { it.isOpened && it.packageName in dockPkgs && it.packageName !in watched && shows(it.packageName) }.map { item ->
            ShelfCard(
                key = "o/${item.packageName}",
                packageName = item.packageName,
                title = appsByPkg[item.packageName]?.label ?: item.packageName,
                meta = "Opened " + ago(item.updatedAt) + " · carry on in the app",
                artPath = null,
                progress = 0f,
                badge = null,
                updatedAt = item.updatedAt,
                open = { onResume(item) },
                remove = { onRemoveCard(item.packageName, item.title) },
            )
        } +
        history.filter { !it.isOpened && !it.finished && shows(it.packageName) }.map { item ->
            ShelfCard(
                key = "h/${item.packageName}/${item.title}",
                packageName = item.packageName,
                title = item.title,
                meta = metaLine(item, now, settings.clock24),
                artPath = item.artPath ?: artFallback[item.title],
                progress = item.progress,
                badge = null,
                updatedAt = item.updatedAt,
                open = { onResume(item) },
                remove = { onRemoveCard(item.packageName, item.title) },
            )
        } + upNext.filter { shows(it.packageName) }.map { next ->
            ShelfCard(
                key = "u/${next.packageName}/${next.show}",
                packageName = next.packageName,
                title = next.show,
                meta = next.label,
                artPath = next.artPath,
                progress = 0f,
                badge = "Up next",
                updatedAt = next.updatedAt,
                open = { onOpenUpNext(next) },
                // The Up next card comes from the finished episode; removing that drops the card.
                remove = { onRemoveCard(next.packageName, next.show) },
            )
        }
    ).sortedByDescending { it.updatedAt }

    fun suggestionCard(i: Int, s: Suggestion) = ShelfCard(
        key = "s/$i/${s.packageName}/${s.title}",
        packageName = s.packageName,
        title = s.title,
        meta = when {
            s.detail.isNotBlank() -> s.detail
            s.kind == Suggestion.Kind.Playlist -> "Playlist"
            s.kind == Suggestion.Kind.Continue -> "Carry on"
            else -> s.list.ifBlank { selectedApp.label }
        },
        artPath = null,
        progress = s.progress,
        badge = null,
        updatedAt = 0,
        open = { openSuggestion(s) },
        remove = {},
        artUrl = s.art,
    )

    // An app's own part-watched list belongs with what you're watching, not with its suggestions.
    val (shared, offered) = suggestions.filter { shows(it.packageName) }.partition { it.kind == Suggestion.Kind.Continue }
    val carryOn = shared.mapIndexed(::suggestionCard)
    fun joined(mine: List<ShelfCard>): List<ShelfCard> {
        val titles = mine.map { it.title.lowercase() }.toSet()
        return (mine + carryOn.filter { it.title.lowercase() !in titles }).take(12)
    }

    val rows: List<ShelfRow> = if (selectedApp.isMusic) {
        // Music: the songs you played, then the app's playlists. No app shares suggested songs.
        val songs = history.filter { !it.isOpened && shows(it.packageName) }.take(12).map { item ->
            ShelfCard(
                key = "m/${item.title}",
                packageName = item.packageName,
                title = item.title,
                meta = listOfNotNull(item.subtitle?.takeIf { it.isNotBlank() }, ago(item.updatedAt)).joinToString(" · "),
                artPath = item.artPath,
                progress = 0f,
                badge = null,
                updatedAt = item.updatedAt,
                open = { onResume(item) },
                remove = { onRemoveCard(item.packageName, item.title) },
            )
        }
        listOf(
            ShelfRow("Recently played", joined(songs), "Songs played on ${selectedApp.label} show up here."),
            ShelfRow("Playlists", offered.take(12).mapIndexed(::suggestionCard), "No playlists from ${selectedApp.label}."),
        )
    } else {
        // The bare "opened" card says nothing once the app itself shares what you're part way through.
        val mine = if (carryOn.isEmpty()) own else own.filterNot { it.key.startsWith("o/") }
        listOf(
            ShelfRow("For you", offered.take(14).mapIndexed(::suggestionCard), "${selectedApp.label} doesn't share suggestions."),
            ShelfRow(
                "Keep watching",
                joined(mine),
                if (!mediaAccess) "Keep watching needs media access. Turn it on in Settings › Keep watching."
                else "Nothing from ${selectedApp.label} yet for ${settings.activeProfile.name}.",
            ),
        )
    }
    SideEffect { rowCount.intValue = rows.size }
    val at = (level() - 1).coerceIn(0, rows.lastIndex)
    val row = rows[at]
    key(row.title, selectedApp.packageName) {
        Shelf(
            modifier = modifier,
            title = row.title,
            scope = "In ${selectedApp.label}",
            next = rows.getOrNull(at + 1)?.let { "Down for ${it.title}" } ?: "Watching as ${settings.activeProfile.name}",
            cards = row.cards,
            appsByPkg = appsByPkg,
            emptyText = row.empty,
            firstCard = firstCard,
        )
    }
}

/** Decoded card pictures, kept in memory so moving along the dock doesn't reload them from storage. */
private object CardArt {
    private val cache = android.util.LruCache<String, ImageBitmap>(48)
    fun cached(path: String): ImageBitmap? = cache.get(path)
    fun load(path: String): ImageBitmap? = cache.get(path)
        ?: runCatching { if (path.startsWith("https://")) fetch(path) else BitmapFactory.decodeFile(path) }
            .getOrNull()?.asImageBitmap()?.also { cache.put(path, it) }

    /** A suggestion's picture from the app's own server, shrunk to about the card's width. */
    private fun fetch(url: String): android.graphics.Bitmap? {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        try {
            if (c.responseCode !in 200..299) return null
            val bytes = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16_384)
                while (out.size() < 4_000_000) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 414) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } finally {
            c.disconnect()
        }
    }
}
