package app.ridge.launcher.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale

/** One filled shape (SceneShape) on the 1920 x 1080 scene grid. */
class SceneShape(val path: Path, val color: Color)

class Glint(val x: Float, val y: Float, val w: Float, val h: Float, val alpha: Float)

/**
 * A layered scene: sky, then the back layer (with the sun), then the clock, then the front layers that
 * cover the bottom of the digits. Shapes and colours match design/mockup.html.
 */
class Scene(
    val id: String,
    val label: String,
    val sky: List<Color>,
    val sun: Offset,
    val back: List<SceneShape>,
    val front: List<SceneShape>,
    val glints: List<Glint> = emptyList(),
)

object Scenes {
    private fun sky(a: Long, b: Long, c: Long, d: Long) = listOf(Color(a), Color(b), Color(c), Color(d))

    /** Step outline for skylines: each pair is (width, top y), left to right. */
    private fun steps(vararg segs: Pair<Int, Int>): String {
        var x = 0
        val sb = StringBuilder("M0 1080")
        for ((w, y) in segs) { sb.append(" L$x $y L${x + w} $y"); x += w }
        return sb.append(" L$x 1080 Z").toString()
    }

    val all: List<Scene> by lazy {
        listOf(
            Scene(
                "mountains", "Mountains", sky(0xFF1E2023, 0xFF3A3B3D, 0xFF77736C, 0xFF2A2B2D), Offset(1520f, 300f),
                back = listOf(SceneShape(svg("M0 560 L180 470 L330 520 L520 380 L690 470 L860 330 L1040 450 L1230 360 L1420 470 L1600 400 L1780 480 L1920 430 L1920 1080 L0 1080 Z"), Color(0xFF4A4B4D))),
                front = listOf(
                    SceneShape(svg("M0 720 L240 610 L420 660 L640 470 L760 540 L900 440 L1010 505 L1180 460 L1320 560 L1500 520 L1700 640 L1920 590 L1920 1080 L0 1080 Z"), Color(0xFF232427)),
                    SceneShape(svg("M0 860 L300 780 L560 840 L900 760 L1240 830 L1560 770 L1920 840 L1920 1080 L0 1080 Z"), Color(0xFF0A0A0A)),
                ),
            ),
            Scene(
                "dunes", "Dunes", sky(0xFF221F1C, 0xFF4A423A, 0xFF857767, 0xFF2A2521), Offset(400f, 310f),
                back = listOf(SceneShape(svg("M0 470 Q300 360 620 430 T1240 400 T1920 420 L1920 1080 L0 1080 Z"), Color(0xFF5E554B))),
                front = listOf(
                    SceneShape(svg("M0 590 Q400 420 820 455 T1600 450 T1920 500 L1920 1080 L0 1080 Z"), Color(0xFF2E2925)),
                    SceneShape(svg("M0 880 Q480 780 960 850 T1920 820 L1920 1080 L0 1080 Z"), Color(0xFF0A0A0A)),
                ),
            ),
            Scene(
                "skyline", "Skyline", sky(0xFF1C1E24, 0xFF34363E, 0xFF6E6A66, 0xFF26272B), Offset(1520f, 300f),
                back = listOf(SceneShape(svg(steps(120 to 470, 80 to 430, 140 to 455, 60 to 380, 110 to 440, 160 to 465, 70 to 400, 130 to 450, 90 to 420, 150 to 460, 60 to 350, 100 to 430, 140 to 450, 80 to 410, 120 to 440, 110 to 470, 90 to 445, 110 to 430)), Color(0xFF45464B))),
                front = listOf(
                    SceneShape(svg(steps(160 to 560, 120 to 500, 90 to 450, 140 to 470, 70 to 425, 130 to 460, 110 to 440, 150 to 480, 80 to 430, 120 to 455, 100 to 425, 140 to 465, 90 to 445, 130 to 490, 100 to 520, 190 to 560)), Color(0xFF222327)),
                    SceneShape(svg(steps(400 to 830, 300 to 860, 500 to 840, 400 to 870, 320 to 845)), Color(0xFF0A0A0A)),
                ),
            ),
            Scene(
                "sea", "Sea", sky(0xFF1E2124, 0xFF3B3E41, 0xFF7C7A74, 0xFF2A2C2F), Offset(1520f, 330f),
                back = listOf(SceneShape(svg("M0 1080 L0 430 L160 385 L300 375 L440 410 L600 460 L1920 460 L1920 1080 Z"), Color(0xFF4A4B4D))),
                front = listOf(
                    SceneShape(svg("M0 455 L1920 455 L1920 1080 L0 1080 Z"), Color(0xFF26292C)),
                    SceneShape(svg("M0 860 Q240 820 480 860 T960 860 T1440 860 T1920 860 L1920 1080 L0 1080 Z"), Color(0xFF0A0A0A)),
                ),
                glints = listOf(Glint(1462f, 478f, 116f, 5f, .7f), Glint(1482f, 504f, 76f, 4f, .5f), Glint(1500f, 534f, 40f, 3f, .35f)),
            ),
        )
    }

    fun byId(id: String): Scene = all.firstOrNull { it.id == id } ?: all.first()
}

/** Parses the subset of SVG path syntax the scenes use: absolute M, L, Q, T and Z. */
fun svg(d: String): Path {
    val tokens = Regex("[MLQTZ]|-?\\d+(?:\\.\\d+)?").findAll(d).map { it.value }.toList()
    val path = Path()
    var i = 0
    var cmd = 'M'
    var cx = 0f; var cy = 0f            // current point
    var qx = 0f; var qy = 0f            // last quadratic control point
    var lastWasQuad = false
    fun num() = tokens[i++].toFloat()
    while (i < tokens.size) {
        val t = tokens[i]
        if (t[0].isLetter()) { cmd = t[0]; i++; if (cmd == 'Z') { path.close(); lastWasQuad = false; continue } }
        when (cmd) {
            'M' -> { cx = num(); cy = num(); path.moveTo(cx, cy); lastWasQuad = false }
            'L' -> { cx = num(); cy = num(); path.lineTo(cx, cy); lastWasQuad = false }
            'Q' -> { qx = num(); qy = num(); cx = num(); cy = num(); path.quadraticTo(qx, qy, cx, cy); lastWasQuad = true }
            'T' -> {
                val nx = if (lastWasQuad) 2 * cx - qx else cx
                val ny = if (lastWasQuad) 2 * cy - qy else cy
                qx = nx; qy = ny; cx = num(); cy = num(); path.quadraticTo(qx, qy, cx, cy); lastWasQuad = true
            }
            else -> i++
        }
    }
    return path
}

private inline fun DrawScope.onGrid(block: DrawScope.() -> Unit) =
    scale(size.width / 1920f, size.height / 1080f, pivot = Offset.Zero, block = block)

/** A photo ready to show: the picture, its scenery mask (or null) and where its clock goes. */
class PhotoLook(val image: ImageBitmap, val mask: ImageBitmap?, val clockTop: Int, val clockSize: Int)

private val photoScrim = Brush.verticalGradient(
    0f to Color(0x99000000), .35f to Color(0x26000000), .6f to Color(0x26000000), 1f to Color(0xBF000000),
)

/** Draws [image] centre-cropped to fill the canvas, as ContentScale.Crop would. */
private fun DrawScope.drawCropped(image: ImageBitmap, blendMode: BlendMode = BlendMode.SrcOver) {
    val scale = max(size.width / image.width, size.height / image.height)
    val srcW = (size.width / scale).roundToInt().coerceAtMost(image.width)
    val srcH = (size.height / scale).roundToInt().coerceAtMost(image.height)
    drawImage(
        image,
        srcOffset = IntOffset((image.width - srcW) / 2, (image.height - srcH) / 2),
        srcSize = IntSize(srcW, srcH),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        blendMode = blendMode,
    )
}

/**
 * A photo wallpaper. Layers: the photo with its scrim, then the clock, then (when the photo has a mask)
 * the photo's own scenery again on top, so peaks, trees and rooftops overlap the bottom of the digits.
 * The whole stack cross-fades when the photo changes. Rain, snow and mist fall in front of everything.
 */
@Composable
fun PhotoWallpaper(
    look: PhotoLook?,
    modifier: Modifier = Modifier,
    airFx: (DrawScope.() -> Unit)? = null,
    clock: @Composable (clockTop: Int, clockSize: Int) -> Unit = { _, _ -> },
) {
    Box(modifier.background(Ink.Bg)) {
        Crossfade(targetState = look, animationSpec = tween(1500), label = "photo") { l ->
            if (l == null) return@Crossfade
            Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCropped(l.image)
                    drawRect(photoScrim)
                }
                clock(l.clockTop, l.clockSize)
                val mask = l.mask
                if (mask != null) {
                    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                        drawCropped(l.image)
                        // Keep only the scenery, then shade it exactly like the photo behind.
                        drawImage(mask, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), blendMode = BlendMode.DstIn)
                        drawRect(photoScrim, blendMode = BlendMode.SrcAtop)
                    }
                }
            }
        }
        if (airFx != null) Canvas(Modifier.fillMaxSize().graphicsLayer(), onDraw = airFx)
    }
}

/**
 * The full wallpaper with [clock] drawn between the back and front layers.
 * [sunColor] and [sunAlpha] follow the weather (dimmed in fog, hidden in rain, a white moon at night);
 * [skyFx] draws behind the landscape and [airFx] in front of it.
 */
@Composable
fun Wallpaper(
    scene: Scene,
    modifier: Modifier = Modifier,
    sunColor: Color = Ink.Accent,
    sunAlpha: Float = 1f,
    skyFx: (DrawScope.() -> Unit)? = null,
    airFx: (DrawScope.() -> Unit)? = null,
    clock: @Composable () -> Unit = {},
) {
    val sky = remember(scene) {
        Brush.verticalGradient(0f to scene.sky[0], .38f to scene.sky[1], .62f to scene.sky[2], 1f to scene.sky[3])
    }
    Box(modifier.background(sky)) {
        if (skyFx != null) Canvas(Modifier.fillMaxSize().graphicsLayer(), onDraw = skyFx)
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            onGrid {
                drawCircle(sunColor.copy(alpha = sunAlpha), radius = 46f, center = scene.sun)
                scene.back.forEach { drawPath(it.path, it.color) }
            }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { clock() }
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            onGrid {
                scene.front.forEach { drawPath(it.path, it.color) }
                scene.glints.forEach {
                    drawRoundRect(sunColor.copy(alpha = it.alpha * sunAlpha), Offset(it.x, it.y), Size(it.w, it.h), CornerRadius(it.h / 2))
                }
            }
        }
        if (airFx != null) Canvas(Modifier.fillMaxSize().graphicsLayer(), onDraw = airFx)
    }
}
