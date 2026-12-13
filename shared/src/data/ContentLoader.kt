package nl.entreco.xmas

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import nl.entreco.xmas.core.*
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

internal data class PreparedExperience(
    val snapshot: Snapshot,
    val images: List<ImageBitmap>,
    val player: FinalePlayer?,
    val saveFailure: Throwable?,
)

internal class ContentLoader(
    private val remote: suspend (String) -> Snapshot,
    private val bundled: suspend () -> Snapshot,
    private val bundledMovie: suspend (String) -> ByteArray,
    private val fetchMovie: suspend (String) -> ByteArray,
    private val movies: MovieCache,
    private val sessions: SessionRepository,
    private val images: suspend (Snapshot) -> List<ImageBitmap> = ::prepareImages,
    private val player: suspend (String) -> FinalePlayer = ::prepareFinalePath,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    suspend fun load(url: String, sample: Boolean): PreparedExperience =
        prepare(if (sample) bundled() else remote(url), allowDownload = true)

    suspend fun prepare(snapshot: Snapshot, allowDownload: Boolean): PreparedExperience {
        withContext(workDispatcher) { snapshot.validated(requireVideo = false) }
        val moviePath = snapshot.content.finaleVideoUrl?.let { url ->
            movies.find(snapshot.identity()) ?: run {
                if (!allowDownload && snapshot.url != BUNDLED_URL) throw ContentException(FailureReason.VIDEO_MISMATCH)
                val bytes = if (snapshot.url == BUNDLED_URL) bundledMovie(url) else fetchMovie(url)
                if (bytes.size > VIDEO_LIMIT || !isMp4(bytes)) throw ContentException(FailureReason.INVALID_VIDEO)
                movies.store(snapshot.identity(), bytes)
            }
        }
        val decoded = images(snapshot)
        val prepared = moviePath?.let { player(it) }
        try {
            if (prepared != null && !prepared.ready) throw ContentException(FailureReason.VIDEO_PREPARATION)
            prepared?.error?.let { throw it }
            val saved = contentAttempt { sessions.save(snapshot) }
            return PreparedExperience(snapshot, decoded, prepared, saved.exceptionOrNull())
        } catch (failure: Throwable) {
            try {
                prepared?.release()
            } catch (cleanup: Throwable) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }
}

@OptIn(ExperimentalResourceApi::class)
private suspend fun prepareImages(snapshot: Snapshot): List<ImageBitmap> = withContext(Dispatchers.Default) {
    snapshot.images.indices.map {
        snapshot.imageBytes(it).decodeToImageBitmap().also { image ->
            if (image.width !in 1..8192 || image.height !in 1..8192 ||
                image.width.toLong() * image.height > TOTAL_PIXEL_LIMIT) throw ContentException(FailureReason.IMAGE_DIMENSIONS)
        }
    }
}
