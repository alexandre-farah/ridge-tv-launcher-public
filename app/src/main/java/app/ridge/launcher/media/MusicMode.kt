package app.ridge.launcher.media

import android.content.Context

/**
 * On Google TV, YouTube Music is a mode of the YouTube app: songs play in YouTube's own media session, with
 * nothing in the metadata that sets them apart from videos (checked on a Google TV Streamer, 1 Dec 2026).
 * So Ridge goes by how YouTube was last opened from Ridge: through the YouTube Music icon, what plays is
 * music (saved under YouTube Music); through the YouTube icon, it's video. Remembered across restarts.
 */
object MusicMode {
    const val YOUTUBE_MUSIC = "com.google.android.youtube.tvmusic"
    const val YOUTUBE = "com.google.android.youtube.tv"
    private const val PREFS = "music_mode"
    private const val KEY = "youtube_is_music"

    @Volatile private var youtubeIsMusic: Boolean? = null

    private fun read(context: Context): Boolean =
        youtubeIsMusic ?: context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false).also { youtubeIsMusic = it }

    /** Ridge opened [pkg]. */
    fun opened(context: Context, pkg: String) {
        val music = when (pkg) {
            YOUTUBE_MUSIC -> true
            YOUTUBE -> false
            else -> return
        }
        youtubeIsMusic = music
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, music).apply()
    }

    /** The app a session's history belongs to: YouTube's session counts as YouTube Music in music mode. */
    fun owner(context: Context, sessionPackage: String): String =
        if (sessionPackage == YOUTUBE && read(context)) YOUTUBE_MUSIC else sessionPackage
}
