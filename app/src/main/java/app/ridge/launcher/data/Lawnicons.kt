package app.ridge.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.PathParser

/**
 * Lawnicons (github.com/LawnchairLauncher/lawnicons, Apache 2.0), packed by tools/lawnicons.py into
 * assets/lawnicons.txt and drawn here as white line art on a transparent bitmap. Used by the Glyph, Dot,
 * Colour and On colour icon styles; apps Lawnicons doesn't cover fall back to Ridge's own glyph.
 */
object Lawnicons {
    private const val FILE = "lawnicons.txt"
    private const val GRID = 192f

    /** Package name to icon name; read once. */
    @Volatile private var packages: Map<String, String>? = null

    /** Drawing commands by icon name, only for icons an installed app needs. */
    private val shapes = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    fun has(context: Context, pkg: String): Boolean = index(context).containsKey(pkg)

    /** Reads the commands for every icon these packages use that hasn't been read yet, in one pass. */
    fun prepare(context: Context, pkgs: Collection<String>) {
        val index = index(context)
        val wanted = pkgs.mapNotNull { index[it] }.filter { !shapes.containsKey(it) }.toHashSet()
        if (wanted.isEmpty()) return
        context.assets.open(FILE).bufferedReader().useLines { lines ->
            var current: String? = null
            var buf = ArrayList<String>()
            for (line in lines) {
                if (line.startsWith("I ")) {
                    current?.let { shapes[it] = buf }
                    val name = line.substring(2)
                    current = if (name in wanted) name else null
                    buf = ArrayList()
                } else if (current != null) {
                    buf.add(line)
                }
            }
            current?.let { shapes[it] = buf }
        }
    }

    /**
     * The package's icon as white line art, [scale] of the bitmap's width (Lawnicons fill their 192 grid
     * edge to edge, so this sets the margin inside Ridge's round mask). Null when Lawnicons has no icon.
     */
    fun render(context: Context, pkg: String, px: Int, scale: Float): Bitmap? {
        val name = index(context)[pkg] ?: return null
        val cmds = shapes[name] ?: return null
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val k = px * scale / GRID
        canvas.translate(px * (1 - scale) / 2, px * (1 - scale) / 2)
        canvas.scale(k, k)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        for (cmd in cmds) {
            val space = cmd.indexOf(' ')
            if (space < 0) continue
            runCatching {
                if (cmd[0] == 'f') {
                    paint.style = Paint.Style.FILL
                    canvas.drawPath(PathParser.createPathFromPathData(cmd.substring(space + 1)), paint)
                } else {
                    // s<width> <cap><join> <path>
                    val second = cmd.indexOf(' ', space + 1)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = cmd.substring(1, space).toFloat()
                    paint.strokeCap = when (cmd[space + 1]) { 'r' -> Paint.Cap.ROUND; 's' -> Paint.Cap.SQUARE; else -> Paint.Cap.BUTT }
                    paint.strokeJoin = when (cmd[space + 2]) { 'r' -> Paint.Join.ROUND; 'v' -> Paint.Join.BEVEL; else -> Paint.Join.MITER }
                    canvas.drawPath(PathParser.createPathFromPathData(cmd.substring(second + 1)), paint)
                }
            }
        }
        return bitmap
    }

    private fun index(context: Context): Map<String, String> {
        packages?.let { return it }
        synchronized(this) {
            packages?.let { return it }
            val map = HashMap<String, String>(16_384)
            runCatching {
                context.assets.open(FILE).bufferedReader().useLines { lines ->
                    for (line in lines) {
                        if (!line.startsWith("P ")) break
                        val a = line.indexOf(' ', 2)
                        if (a > 0) map[line.substring(2, a)] = line.substring(a + 1)
                    }
                }
            }
            packages = map
            return map
        }
    }
}
