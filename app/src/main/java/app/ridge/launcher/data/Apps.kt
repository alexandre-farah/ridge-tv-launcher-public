package app.ridge.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.sqrt

/** An app the launcher can open, with its real icon from PackageManager. */
data class LaunchableApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap,
    val isMusic: Boolean,
    /** The logo as white line art (alpha only): Lawnicons where it has the app, else Ridge's own silhouette. */
    val glyph: ImageBitmap,
    /** The logo averaged on a DOTS x DOTS grid, 0..1, for the Dot icon style. */
    val dots: FloatArray,
    /** The app's main colour, taken from its real icon (ARGB), for the Colour and On colour icon styles. */
    val brand: Int,
    /** A ready-made round colour icon (minimal-tv-icons) for the On colour style, when the pack has the app. */
    val tile: ImageBitmap? = null,
    /** For an icon that is a filled circle: its rim colour (ARGB), painted behind it so it fills a square tile. */
    val rim: Int? = null,
) {
    companion object {
        const val DOTS = 19
    }
}

/** Music apps that don't declare themselves as audio apps. */
private val MUSIC_APPS = setOf(
    app.ridge.launcher.media.MusicMode.YOUTUBE_MUSIC, "com.spotify.tv.android", "com.amazon.music.tv",
    "com.apple.android.music", "deezer.android.tv", "com.aspiro.tidal", "com.soundcloud.android",
)

object Apps {
    private const val ICON_PX = 192

    /** Built icons by package, kept while the app's install time is unchanged, so returning Home is cheap. */
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, LaunchableApp>>()

    /** TV apps first (LEANBACK_LAUNCHER), then phone-style apps, one entry per package, sorted by name. */
    fun load(context: Context): List<LaunchableApp> {
        val pm = context.packageManager
        val tv = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)
        val phone = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val all = (tv + phone)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
        Lawnicons.prepare(context, all.map { it.activityInfo.packageName })
        // Icons are built in parallel (Lawnicons drawing and glyph extraction), so the dock appears sooner.
        return all.parallelStream()
            .map { ri ->
                val pkg = ri.activityInfo.packageName
                val stamp = runCatching { pm.getPackageInfo(pkg, 0).lastUpdateTime }.getOrDefault(-1L)
                cache[pkg]?.takeIf { it.first == stamp }?.let { return@map it.second }
                runCatching {
                    val bitmap = ri.loadIcon(pm).toBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
                    // Lawnicons are drawn edge to edge on their grid: shrink them to sit inside the round mask.
                    val lawnGlyph = Lawnicons.render(context, pkg, ICON_PX, 0.6f)
                    val (glyph, dots) = if (lawnGlyph != null) {
                        lawnGlyph to Glyphs.dots(Lawnicons.render(context, pkg, ICON_PX, 0.78f)!!)
                    } else {
                        Glyphs.extract(bitmap)
                    }
                    LaunchableApp(
                        packageName = ri.activityInfo.packageName,
                        label = ri.loadLabel(pm).toString(),
                        icon = bitmap.asImageBitmap(),
                        isMusic = ri.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_AUDIO || pkg in MUSIC_APPS,
                        glyph = glyph.asImageBitmap(),
                        dots = dots,
                        brand = Glyphs.brand(bitmap),
                        tile = TvIcons.load(context, pkg)?.asImageBitmap(),
                        rim = Glyphs.rim(bitmap),
                    )
                }.getOrNull()?.also { cache[pkg] = stamp to it }
            }
            .collect(java.util.stream.Collectors.toList())
            .filterNotNull()
            .sortedBy { it.label.lowercase() }
    }

    fun launch(context: Context, packageName: String): Boolean {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}

/**
 * Turns a coloured app icon into a one-colour logo: the icon's background colour is sampled just inside
 * its edge, and every pixel is kept in proportion to how different it is from that background. Brand
 * colours go, the shape stays recognisable (the play triangle, "prime video", the 4).
 */
object Glyphs {
    /** The rim colour when the icon is a disc of one colour reaching its edges (Spotify); null otherwise. */
    fun rim(src: Bitmap): Int? {
        if ((src.getPixel(2, 2) ushr 24) > 20) return null
        val samples = (0 until 32).map { i ->
            val angle = i * Math.PI / 16
            src.getPixel((src.width / 2 + kotlin.math.cos(angle) * src.width * .465).toInt(), (src.height / 2 + kotlin.math.sin(angle) * src.height * .465).toInt())
        }
        if (samples.any { (it ushr 24) < 240 }) return null
        val first = samples[0]
        fun far(c: Int) = listOf(16, 8, 0).any { kotlin.math.abs(((c shr it) and 0xff) - ((first shr it) and 0xff)) > 28 }
        return if (samples.any(::far)) null else first
    }

    fun extract(src: Bitmap): Pair<Bitmap, FloatArray> {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        // Background: opaque pixels in a ring 8% to 14% in from the edge (adaptive icons have transparent corners).
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        val i0 = (w * 0.08f).toInt(); val i1 = (w * 0.14f).toInt()
        for (y in 0 until h) for (x in 0 until w) {
            val inset = minOf(x, y, w - 1 - x, h - 1 - y)
            if (inset !in i0..i1) continue
            val c = px[y * w + x]
            if ((c ushr 24) < 200) continue
            r += (c shr 16) and 0xff; g += (c shr 8) and 0xff; b += c and 0xff; n++
        }
        val hasBackground = n > 50
        val br = if (hasBackground) (r / n).toInt() else 0
        val bg = if (hasBackground) (g / n).toInt() else 0
        val bb = if (hasBackground) (b / n).toInt() else 0

        val mask = FloatArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            val a = (c ushr 24) / 255f
            mask[i] = if (!hasBackground) a else {
                val dr = ((c shr 16) and 0xff) - br
                val dg = ((c shr 8) and 0xff) - bg
                val db = (c and 0xff) - bb
                val d = sqrt((dr * dr + dg * dg + db * db).toFloat()) / 441f
                smooth(0.10f, 0.30f, d) * a
            }
        }
        // Keep it inside the round mask the launcher draws.
        val cx = (w - 1) / 2f; val cy = (h - 1) / 2f; val rad = w * 0.47f
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx; val dy = y - cy
            if (dx * dx + dy * dy > rad * rad) mask[y * w + x] = 0f
        }

        val out = IntArray(w * h) { i -> ((mask[i] * 255).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF }
        val glyph = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        return glyph to dots(mask, w, h)
    }

    /** Dot coverage of a white-on-transparent logo. */
    fun dots(art: Bitmap): FloatArray {
        val w = art.width; val h = art.height
        val px = IntArray(w * h)
        art.getPixels(px, 0, w, 0, 0, w, h)
        return dots(FloatArray(w * h) { (px[it] ushr 24) / 255f }, w, h)
    }

    private fun dots(mask: FloatArray, w: Int, h: Int): FloatArray {
        val grid = LaunchableApp.DOTS
        val dots = FloatArray(grid * grid)
        for (gy in 0 until grid) for (gx in 0 until grid) {
            var sum = 0f; var count = 0
            val x0 = gx * w / grid; val x1 = (gx + 1) * w / grid
            val y0 = gy * h / grid; val y1 = (gy + 1) * h / grid
            for (y in y0 until y1) for (x in x0 until x1) { sum += mask[y * w + x]; count++ }
            dots[gy * grid + gx] = if (count > 0) sum / count else 0f
        }
        return dots
    }

    /**
     * The icon's main colour: opaque, saturated pixels grouped by hue, and the average of the biggest group,
     * so Prime Video gives its blue and iPlayer its pink, not the black or white around them. Icons with no
     * real colour (black and white logos) give a soft grey.
     */
    fun brand(src: Bitmap): Int {
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val buckets = 24
        val weight = FloatArray(buckets); val sr = FloatArray(buckets); val sg = FloatArray(buckets); val sb = FloatArray(buckets)
        val hsv = FloatArray(3)
        for (c in px) {
            if ((c ushr 24) < 200) continue
            android.graphics.Color.colorToHSV(c, hsv)
            if (hsv[1] < 0.35f || hsv[2] < 0.3f) continue
            val k = (hsv[0] / 360f * buckets).toInt().coerceIn(0, buckets - 1)
            val wt = hsv[1] * hsv[2]
            weight[k] += wt
            sr[k] += ((c shr 16) and 0xff) * wt; sg[k] += ((c shr 8) and 0xff) * wt; sb[k] += (c and 0xff) * wt
        }
        // Neighbouring hues belong together (a gradient), so score each group with its neighbours.
        var best = -1; var bestScore = 0f
        for (k in 0 until buckets) {
            val score = weight[k] + 0.5f * (weight[(k + 1) % buckets] + weight[(k + buckets - 1) % buckets])
            if (score > bestScore) { bestScore = score; best = k }
        }
        if (best < 0 || bestScore < w * h * 0.01f) return 0xFF8E8C88.toInt()
        val wt = weight[best]
        return android.graphics.Color.rgb((sr[best] / wt).toInt(), (sg[best] / wt).toInt(), (sb[best] / wt).toInt())
    }

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }
}
