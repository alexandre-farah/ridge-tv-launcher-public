package app.ridge.launcher.ui

import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * The light digital touch that goes with the dot-matrix clock, kept faint: ordinary rounded corners
 * drawn in fine steps, and thin line icons on a fine grid.
 */

/**
 * A rounded rectangle whose corners are drawn in steps of [grain]. The corner is [radius], or, for
 * app tiles, [share] of the shorter side.
 */
data class PixelShape(val radius: Dp, val grain: Dp, val share: Float = 0f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val side = minOf(w, h)
        val r = (if (share > 0f) side * share else with(density) { radius.toPx() }).coerceAtMost(side / 2)
        val n = (r / with(density) { grain.toPx() }.coerceAtLeast(1f)).roundToInt().coerceAtLeast(1)
        val g = r / n
        // The top left corner, from the left edge up to the top edge, one step per row; the other three mirror it.
        val corner = (n - 1 downTo 0).flatMap { k ->
            val up = r - (k + .5f) * g
            val x = ((r - sqrt((r * r - up * up).coerceAtLeast(0f))) / g).roundToInt() * g
            listOf(x to (k + 1) * g, x to k * g)
        }
        val points = corner.asReversed().map { (x, y) -> w - x to y } + corner.map { (x, y) -> w - x to h - y } +
            corner.asReversed().map { (x, y) -> x to h - y } + corner
        return Outline.Generic(Path().apply {
            moveTo(points.first().first, points.first().second)
            points.drop(1).forEach { (x, y) -> lineTo(x, y) }
            close()
        })
    }
}

/** A thin outline just inside [shape]; the ordinary border all but disappears on stepped corners. */
@Composable
fun Modifier.edge(shape: Shape, width: Number, color: Color): Modifier {
    val line = width.px
    return drawWithContent {
        drawContent()
        val outline = shape.createOutline(size, layoutDirection, this)
        if (outline is Outline.Generic) clipPath(outline.path) { drawPath(outline.path, color, style = Stroke(2 * line.toPx())) }
    }
}

val ButtonShape: Shape @Composable get() = PixelShape(14.px, 2.px)
val CardShape: Shape @Composable get() = PixelShape(18.px, 3.px)
/** Chips and badges. */
val ChipShape: Shape @Composable get() = PixelShape(8.px, 2.px)
/** App icons, wherever they appear. */
val IconShape: Shape @Composable get() = PixelShape(0.px, 3.px, share = .3f)
val SmallIconShape: Shape @Composable get() = PixelShape(0.px, 2.px, share = .3f)

/** '#' is drawn, 'o' only when a fill is given. */
object PixelIcons {
    val Bulb = listOf(
        "........####........",
        "......##oooo##......",
        ".....#oooooooo#.....",
        "....#oooooooooo#....",
        "....#oooooooooo#....",
        "...#oooooooooooo#...",
        "...#oooooooooooo#...",
        "...#oooooooooooo#...",
        "...#oooooooooooo#...",
        "....#oooooooooo#....",
        "....#oooooooooo#....",
        ".....#oooooooo#.....",
        "......#oooooo#......",
        ".......#oooo#.......",
        ".......#oooo#.......",
        ".......######.......",
        "....................",
        ".......######.......",
        "....................",
        "........####........",
    )
    val Calendar = listOf(
        "....................",
        "......#......#......",
        "......#......#......",
        "...##############...",
        "..#...#......#...#..",
        ".#....#......#....#.",
        ".#................#.",
        ".#................#.",
        ".##################.",
        ".#................#.",
        ".#................#.",
        ".#...##..##..##...#.",
        ".#...##..##..##...#.",
        ".#................#.",
        ".#................#.",
        ".#...##..##.......#.",
        ".#...##..##.......#.",
        ".#................#.",
        "..#..............#..",
        "...##############...",
    )
    val Gear = listOf(
        "........####........",
        "........#..#........",
        "....#...#..#..##....",
        "...#.####..###..#...",
        "..#..............#..",
        "..#.............#...",
        "...#....####....#...",
        "...#...#....#...#...",
        "####..#......#..####",
        "#.....#......#.....#",
        "#.....#......#.....#",
        "####..#......#..####",
        "...#...#....#...#...",
        "...#....####....#...",
        "...#.............#..",
        "..#..............#..",
        "...#..###..####.#...",
        "....##..#..#...#....",
        "........#..#........",
        "........####........",
    )
    val Air = listOf(
        "...........",
        "...........",
        "########...",
        "...........",
        "...........",
        "...########",
        "...........",
        "...........",
        ".######....",
        "...........",
        "...........",
    )
    val Sun = listOf(
        ".....#.....",
        ".#...#...#.",
        "..#.....#..",
        "....###....",
        "...#...#...",
        "##.#...#.##",
        "...#...#...",
        "....###....",
        "..#.....#..",
        ".#...#...#.",
        ".....#.....",
    )
    val Drop = listOf(
        ".....#.....",
        "....#.#....",
        "....#.#....",
        "...#...#...",
        "...#...#...",
        "..#.....#..",
        "..#.....#..",
        "..#.....#..",
        "...#....#..",
        "...#...#...",
        "....###....",
    )
    val Play = listOf(
        "...........",
        "..#........",
        "..###......",
        "..####.....",
        "..######...",
        "..########.",
        "..######...",
        "..####.....",
        "..###......",
        "..#........",
        "...........",
    )
    val Pause = listOf(
        "...........",
        "..##...##..",
        "..##...##..",
        "..##...##..",
        "..##...##..",
        "..##...##..",
        "..##...##..",
        "..##...##..",
        "..##...##..",
        "..##...##..",
        "...........",
    )
    val Next = listOf(
        "...........",
        ".#......##.",
        ".##.....##.",
        ".###....##.",
        ".#####..##.",
        ".######.##.",
        ".#####..##.",
        ".###....##.",
        ".##.....##.",
        ".#......##.",
        "...........",
    )
    val Previous = listOf(
        "...........",
        ".##......#.",
        ".##.....##.",
        ".##....###.",
        ".##..#####.",
        ".##.######.",
        ".##..#####.",
        ".##....###.",
        ".##.....##.",
        ".##......#.",
        "...........",
    )
    val Down = listOf(
        "...........",
        "...........",
        "...........",
        ".#.......#.",
        "..#.....#..",
        "...#...#...",
        "....#.#....",
        ".....#.....",
        "...........",
        "...........",
        "...........",
    )
    val Up = listOf(
        "...........",
        "...........",
        "...........",
        ".....#.....",
        "....#.#....",
        "...#...#...",
        "..#.....#..",
        ".#.......#.",
        "...........",
        "...........",
        "...........",
    )
}

/** An icon from [PixelIcons], [cell] px to a grid square; neighbours touch, so lines stay whole. */
@Composable
fun PixelIcon(rows: List<String>, ink: Color, cell: Int = 2, fill: Color? = null, modifier: Modifier = Modifier) {
    Canvas(modifier.size((rows[0].length * cell).px, (rows.size * cell).px)) {
        // Whole screen pixels, so every square is equally sharp.
        val c = (size.width / rows[0].length).toInt().coerceAtLeast(1).toFloat()
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, ch ->
                val colour = if (ch == '#') ink else if (ch == 'o') fill else null
                if (colour != null) drawRect(colour, Offset(x * c, y * c), Size(c, c))
            }
        }
    }
}
