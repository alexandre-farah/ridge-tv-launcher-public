package app.ridge.launcher.media

import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Prime Video's media session has no title, only an Amazon content id (`amzn1.dv.gti.…`). Its public page,
 * primevideo.com/detail/<id>, names the title and has a poster, so Ridge looks the id up once and keeps
 * the answer. Only the id leaves the TV, and only to Amazon.
 */
object PrimeTitles {
    const val PACKAGE = "com.amazon.amazonvideo.livingroom"
    private const val PREFIX = "amzn1.dv.gti."

    data class Title(val name: String, val imageUrl: String?)

    private val known = ConcurrentHashMap<String, Title>()
    private val pending = ConcurrentHashMap.newKeySet<String>()

    fun isPrimeId(id: String?): Boolean = id != null && id.startsWith(PREFIX) && id.length < 100 && id.all { it.isLetterOrDigit() || it == '.' || it == '-' }

    /** The title if it's already known; otherwise null, and [lookUp] fetches it. */
    fun cached(id: String): Title? = known[id]

    /** Fetches the page once per id (blocking: call off the main thread). Returns null on any failure. */
    fun lookUp(id: String): Title? {
        known[id]?.let { return it }
        if (!isPrimeId(id) || !pending.add(id)) return null
        try {
            val html = (URL("https://www.primevideo.com/detail/$id/").openConnection() as HttpURLConnection).run {
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Safari/537.36")
                setRequestProperty("Accept-Language", "en-GB")
                try { if (responseCode == 200) inputStream.bufferedReader().use { it.readText() } else null } finally { disconnect() }
            } ?: return null
            val raw = Regex("<title>([^<]+)</title>").find(html)?.groupValues?.get(1) ?: return null
            val name = unescape(raw).removePrefix("Prime Video:").removePrefix("Watch ").removeSuffix("| Prime Video").trim()
            if (name.isEmpty() || name.equals("Prime Video", ignoreCase = true)) return null
            val image = Regex("""property="og:image" content="([^"]+)"""").find(html)?.groupValues?.get(1)
            return Title(name, image).also { known[id] = it }
        } catch (e: Exception) {
            return null
        } finally {
            pending.remove(id)
        }
    }

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
}
