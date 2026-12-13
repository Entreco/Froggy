package nl.entreco.xmas

import android.util.AtomicFile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.entreco.xmas.core.VIDEO_LIMIT
import nl.entreco.xmas.core.ContentException
import nl.entreco.xmas.core.FailureReason
import nl.entreco.xmas.core.isMp4
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

@Composable
actual fun rememberMovieCache(): MovieCache {
    val directory = LocalContext.current.applicationContext.filesDir.resolve("videos")
    return remember(directory) { AndroidMovieCache(directory) }
}

private class AndroidMovieCache(private val directory: File) : MovieCache {
    private fun file(key: String) = File(directory,
        MessageDigest.getInstance("SHA-256").digest(key.encodeToByteArray()).joinToString("") { "%02x".format(it) } + ".mp4")
    override suspend fun find(key: String): String? = withContext(Dispatchers.IO) {
        val file = file(key)
        if (!file.exists()) return@withContext null
        if (file.length() !in 12..VIDEO_LIMIT.toLong()) throw ContentException(FailureReason.INVALID_VIDEO)
        val header = ByteArray(12)
        FileInputStream(file).use { if (it.read(header) != header.size) throw ContentException(FailureReason.INVALID_VIDEO) }
        if (!isMp4(header)) throw ContentException(FailureReason.INVALID_VIDEO)
        file.absolutePath
    }
    override suspend fun store(key: String, bytes: ByteArray): String = withContext(Dispatchers.IO) {
        if (bytes.size > VIDEO_LIMIT || !isMp4(bytes)) throw ContentException(FailureReason.INVALID_VIDEO)
        if (!directory.isDirectory && !directory.mkdirs()) throw ContentException(FailureReason.MOVIE_STORAGE)
        val file = AtomicFile(file(key))
        val output = file.startWrite()
        try {
            output.write(bytes)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
        file.baseFile.absolutePath
    }
}
