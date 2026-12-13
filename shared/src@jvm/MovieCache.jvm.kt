package nl.entreco.xmas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest

private val movieCacheMutex = Mutex()
private const val maximumMovieSize = 96L * 1024 * 1024

private class DesktopMovieCache : MovieCache {
    private val directory = Path.of(System.getProperty("user.home"), ".xmas", "videos")
    private val filePermissions = PosixFilePermissions.fromString("rw-------")

    private fun path(key: String): Path {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return directory.resolve("$name.mp4")
    }

    override suspend fun find(key: String): String? = movieCacheMutex.withLock {
        withContext(Dispatchers.IO) {
            val file = path(key)
            if (!Files.isRegularFile(file) || Files.size(file) !in 12..maximumMovieSize) {
                return@withContext null
            }
            val header = Files.newInputStream(file).use { it.readNBytes(12) }
            if (header.size != 12 || !hasMovieHeader(header)) return@withContext null
            Files.setPosixFilePermissions(file, filePermissions)
            file.toAbsolutePath().toString()
        }
    }

    override suspend fun store(key: String, bytes: ByteArray): String = movieCacheMutex.withLock {
        withContext(Dispatchers.IO) {
            require(bytes.size.toLong() in 12..maximumMovieSize && hasMovieHeader(bytes)) {
                "Finale must be an MP4 file between 12 bytes and 96 MiB"
            }
            Files.createDirectories(directory, PosixFilePermissions.asFileAttribute(
                PosixFilePermissions.fromString("rwx------"),
            ))
            Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"))
            val target = path(key)
            val pending = Files.createTempFile(
                directory, ".movie-", ".pending",
                PosixFilePermissions.asFileAttribute(filePermissions),
            )
            try {
                Files.write(pending, bytes)
                Files.move(
                    pending, target,
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
                )
                target.toAbsolutePath().toString()
            } catch (cause: Throwable) {
                try {
                    Files.deleteIfExists(pending)
                } catch (cleanup: Throwable) {
                    cause.addSuppressed(cleanup)
                }
                throw cause
            }
        }
    }

    private fun hasMovieHeader(bytes: ByteArray): Boolean =
        bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte()
}

@Composable
actual fun rememberMovieCache(): MovieCache = remember { DesktopMovieCache() }
