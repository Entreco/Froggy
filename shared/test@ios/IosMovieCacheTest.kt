@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package nl.entreco.xmas

import kotlinx.coroutines.runBlocking
import nl.entreco.xmas.core.ContentException
import nl.entreco.xmas.core.FailureReason
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosMovieCacheTest {
    @Test
    fun `migrates a cached movie from an old container`() = runBlocking {
        withCache { cache, directory, defaults, key ->
            val filename = NSUUID().UUIDString + ".mp4"
            val path = directory + filename
            assertTrue(NSFileManager.defaultManager.createDirectoryAtPath(directory, true, null, null))
            assertTrue(NSFileManager.defaultManager.createFileAtPath(path, null, null))
            defaults.setObject("/old/container/Library/Application Support/XmasVideos/$filename", forKey = "xmas.video.$key")

            assertEquals(path, cache.find(key))
            assertEquals(filename, defaults.stringForKey("xmas.video.$key"))
            assertEquals(path, cache.find(key))
        }
    }

    @Test
    fun `missing cached movie can be stored again and invalid paths fail`() = runBlocking {
        withCache { cache, directory, defaults, key ->
            val filename = NSUUID().UUIDString + ".mp4"
            defaults.setObject("/old/container/Library/Application Support/XmasVideos/$filename", forKey = "xmas.video.$key")
            assertNull(cache.find(key))

            val path = cache.store(key, byteArrayOf(0, 0, 0, 12, 102, 116, 121, 112, 0, 0, 0, 0))
            assertTrue(path.startsWith(directory))
            assertEquals(path, cache.find(key))
            assertNotNull(defaults.stringForKey("xmas.video.$key"))

            defaults.setObject("../$filename", forKey = "xmas.video.$key")
            assertEquals(FailureReason.MOVIE_STORAGE, assertFailsWith<ContentException> { cache.find(key) }.reason)
        }
    }

    @Test
    fun `directory creation failures remain storage errors`() = runBlocking {
        withCache { _, directory, defaults, key ->
            val manager = NSFileManager.defaultManager
            assertTrue(manager.createDirectoryAtPath(directory, true, null, null))
            val blockingFile = directory + "blocked"
            assertTrue(manager.createFileAtPath(blockingFile, null, null))
            val cache = IosMovieCache("$blockingFile/child/", defaults)

            val failure = assertFailsWith<ContentException> {
                cache.store(key, byteArrayOf(0, 0, 0, 12, 102, 116, 121, 112, 0, 0, 0, 0))
            }
            assertEquals(FailureReason.MOVIE_STORAGE, failure.reason)
            assertNull(defaults.stringForKey("xmas.video.$key"))
        }
    }

    private suspend fun withCache(block: suspend (IosMovieCache, String, NSUserDefaults, String) -> Unit) {
        val id = NSUUID().UUIDString
        val directory = NSTemporaryDirectory() + "xmas-movie-test-$id/"
        val defaults = NSUserDefaults.standardUserDefaults
        val key = "test-$id"
        try {
            block(IosMovieCache(directory, defaults), directory, defaults, key)
        } finally {
            defaults.removeObjectForKey("xmas.video.$key")
            if (NSFileManager.defaultManager.fileExistsAtPath(directory)) {
                assertTrue(NSFileManager.defaultManager.removeItemAtPath(directory, null))
            }
        }
    }
}
