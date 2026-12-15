package nl.entreco.xmas.data

import nl.entreco.xmas.core.ContentException
import nl.entreco.xmas.core.FailureReason

private val iosMovieFilename = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.mp4")
private const val iosMovieDirectorySuffix = "/Library/Application Support/XmasVideos/"

internal fun iosMovieCacheFilename(stored: String): String {
    val filename = if ('/' in stored) {
        val directory = stored.substringBeforeLast('/') + "/"
        if (!directory.startsWith('/') || !directory.endsWith(iosMovieDirectorySuffix)) {
            throw ContentException(FailureReason.MOVIE_STORAGE)
        }
        stored.substringAfterLast('/')
    } else {
        stored
    }
    if (!iosMovieFilename.matches(filename)) throw ContentException(FailureReason.MOVIE_STORAGE)
    return filename
}
