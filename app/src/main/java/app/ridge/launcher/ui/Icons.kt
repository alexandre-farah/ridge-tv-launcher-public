package app.ridge.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import app.ridge.launcher.data.LaunchableApp
import kotlin.math.min
import kotlin.math.sqrt

/** "original", "glyph" or "dot" (Settings, Style). */
val LocalIconStyle = staticCompositionLocalOf { "original" }

/**
 * An app's icon in the household's chosen style, filling its (already round) container.
 * [onLight] is true when the container behind is off-white (focused), so the logo turns dark.
 */
@Composable
fun AppIcon(app: LaunchableApp, modifier: Modifier = Modifier, onLight: Boolean = false) {
    val ink = if (onLight) Ink.Bg else Ink.Paper
    when (LocalIconStyle.current) {
        "glyph" -> Box(modifier) {
            Image(
                app.glyph, app.label, Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                colorFilter = ColorFilter.tint(ink),
            )
        }
        "dot" -> DotIcon(app.dots, ink, modifier)
        else -> Image(app.icon, app.label, modifier, contentScale = ContentScale.Crop)
    }
}

/** The logo as dots: each cell's dot grows with how much of the logo covers it (Nothing's dot-matrix look). */
@Composable
private fun DotIcon(dots: FloatArray, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val n = LaunchableApp.DOTS
        val cell = min(size.width, size.height) / n
        val maxR = cell * 0.46f
        for (y in 0 until n) for (x in 0 until n) {
            val v = dots[y * n + x]
            if (v < 0.22f) continue
            drawCircle(
                color = color,
                radius = maxR * sqrt(v.coerceAtMost(1f)).coerceAtLeast(0.45f),
                center = Offset((x + 0.5f) * cell, (y + 0.5f) * cell),
            )
        }
    }
}

/** Glyph and Dot icons sit on dark glass; Original keeps the app's own colours. */
@Composable
fun iconBackground(focused: Boolean): Color = when {
    LocalIconStyle.current == "original" -> if (focused) Ink.Paper else Ink.Glass
    focused -> Ink.Paper
    else -> Color(0xE6151516)
}
