package nl.entreco.xmas

import nl.entreco.xmas.data.iosMovieCacheFilename
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import nl.entreco.xmas.core.ContentException
import nl.entreco.xmas.core.FailureReason

class IosMovieCachePathTest {
    private val filename = "12345678-ABCD-1234-abcd-1234567890ab.mp4"

    @Test
    fun `accepts current filenames and legacy paths from an old container`() {
        assertEquals(filename, iosMovieCacheFilename(filename))
        assertEquals(
            filename,
            iosMovieCacheFilename("/old/container/Library/Application Support/XmasVideos/$filename"),
        )
    }

    @Test
    fun `rejects invalid and unsafe cache entries`() {
        val invalid = listOf(
            "",
            "../$filename",
            "/elsewhere/$filename",
            "/old/container/Library/Application Support/XmasVideos/../$filename",
            "/old/container/Library/Application Support/XmasVideos/$filename/other.mp4",
            "not-a-uuid.mp4",
            "$filename/../../other.mp4",
        )
        for (entry in invalid) {
            assertEquals(
                FailureReason.MOVIE_STORAGE,
                assertFailsWith<ContentException> { iosMovieCacheFilename(entry) }.reason,
                entry,
            )
        }
    }
}
