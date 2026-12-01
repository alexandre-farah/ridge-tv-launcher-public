package app.ridge.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Round colour icons from minimal-tv-icons (github.com/Mortisshadow/minimal-tv-icons, MIT), made by
 * tools/tv_icons.py into assets/tvicons. Used by the On colour icon style; other apps keep Ridge's
 * Lawnicons-on-colour disc.
 */
object TvIcons {
    private const val DIR = "tvicons"

    @Volatile private var map: Map<String, String>? = null

    fun load(context: Context, pkg: String): Bitmap? {
        val file = index(context)[pkg] ?: return null
        return runCatching { context.assets.open("$DIR/$file").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }

    private fun index(context: Context): Map<String, String> {
        map?.let { return it }
        val m = runCatching {
            context.assets.open("$DIR/map.txt").bufferedReader().readLines()
                .mapNotNull { line -> line.split(' ').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
                .toMap()
        }.getOrDefault(emptyMap())
        map = m
        return m
    }
}
