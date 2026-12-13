package nl.entreco.xmas.core

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64

const val MANIFEST_LIMIT = 256 * 1024
const val POEM_LIMIT = 128 * 1024
const val IMAGE_LIMIT = 4 * 1024 * 1024
const val TOTAL_IMAGE_LIMIT = 24 * 1024 * 1024
const val TOTAL_PIXEL_LIMIT = 32_000_000L
const val VIDEO_LIMIT = 96 * 1024 * 1024

@Serializable
data class Snapshot(
    val url: String,
    val content: QuizContent,
    val poem: String,
    val images: List<String>,
    val finaleVideo: String? = null,
) {
    fun imageBytes(index: Int): ByteArray = Base64.decode(images[index])
    fun videoBytes(): ByteArray? = finaleVideo?.let {
        checkContent(it.length <= ((VIDEO_LIMIT + 2) / 3) * 4, FailureReason.VIDEO_TOO_LARGE)
        decodeAsset(it, FailureReason.INVALID_VIDEO).also { bytes ->
            checkContent(bytes.size <= VIDEO_LIMIT && isMp4(bytes), FailureReason.INVALID_VIDEO)
        }
    }

    fun validated(requireVideo: Boolean = true): Snapshot {
        content.validated(url)
        checkContent(poem.isNotBlank() && poem.encodeToByteArray().size <= POEM_LIMIT, FailureReason.INVALID_POEM)
        checkContent(images.size == content.backgrounds.stages.size, FailureReason.MISSING_IMAGES)
        var pixels = 0L
        val sizes = images.map {
            checkContent(it.length <= ((IMAGE_LIMIT + 2) / 3) * 4, FailureReason.IMAGE_TOO_LARGE)
            val bytes = decodeAsset(it, FailureReason.INVALID_IMAGE)
            checkContent(bytes.size <= IMAGE_LIMIT && isSupportedImage(bytes), FailureReason.INVALID_IMAGE)
            val dimensions = imageDimensions(bytes) ?: throw ContentException(FailureReason.IMAGE_DIMENSIONS)
            pixels += dimensions.first * dimensions.second
            bytes.size
        }
        checkContent(sizes.sum() <= TOTAL_IMAGE_LIMIT, FailureReason.TOTAL_IMAGE_SIZE)
        checkContent(pixels <= TOTAL_PIXEL_LIMIT, FailureReason.TOTAL_IMAGE_PIXELS)
        checkContent((!requireVideo || content.finaleVideoUrl == null || finaleVideo != null) &&
            (finaleVideo == null || content.finaleVideoUrl != null), FailureReason.VIDEO_MISMATCH)
        videoBytes()
        return this
    }
}

private fun decodeAsset(value: String, reason: FailureReason): ByteArray = try {
    Base64.decode(value)
} catch (error: IllegalArgumentException) {
    throw ContentException(reason, cause = error)
}

fun isMp4(bytes: ByteArray): Boolean = bytes.size >= 12 &&
    bytes.copyOfRange(4, 8).decodeToString() == "ftyp"

@Serializable
data class SavedSession(val url: String, val contentId: String, val revision: String, val state: QuizState) {
    fun restore(snapshot: Snapshot): QuizState {
        checkContent(url == snapshot.url && contentId == snapshot.content.contentId && revision == snapshot.content.revision, FailureReason.SESSION_MISMATCH)
        return state.validated(snapshot.content)
    }
}

interface ContentStore {
    suspend fun readSnapshot(): String?
    suspend fun writeSnapshot(value: String)
    suspend fun readSession(): String?
    suspend fun writeSession(value: String)
}

private fun imageDimensions(bytes: ByteArray): Pair<Long, Long>? {
    if (bytes.size < 24) return null
    fun at(index: Int) = bytes[index].toInt() and 255
    val jpeg = at(0) == 255 && at(1) == 216 && at(2) == 255
    val png = bytes.take(8) == listOf(137, 80, 78, 71, 13, 10, 26, 10).map { it.toByte() }
    val dimensions = if (png) {
        fun integer(offset: Int): Long = (0..3).fold(0L) { result, index -> result * 256 + at(offset + index) }
        integer(16) to integer(20)
    } else if (jpeg) {
        var position = 2
        var found: Pair<Long, Long>? = null
        while (position + 3 < bytes.size && found == null) {
            if (at(position) != 255) return null
            while (position < bytes.size && at(position) == 255) position++
            if (position >= bytes.size) return null
            val marker = at(position++)
            if (marker == 0xD9 || marker == 0xDA) return null
            if (marker == 0x01 || marker in 0xD0..0xD8) continue
            if (position + 1 >= bytes.size) return null
            val length = at(position) * 256 + at(position + 1)
            if (length < 2 || position + length > bytes.size) return null
            if (marker in listOf(0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF)) {
                if (length < 8) return null
                found = (at(position + 5) * 256L + at(position + 6)) to (at(position + 3) * 256L + at(position + 4))
            }
            position += length
        }
        found ?: return null
    } else return null
    return dimensions
}

fun isSupportedImage(bytes: ByteArray): Boolean {
    val dimensions = imageDimensions(bytes) ?: return false
    return dimensions.first in 1..8192 && dimensions.second in 1..8192 &&
        dimensions.first * dimensions.second <= 32_000_000
}

class ContentRepository(
    private val fetch: suspend (String, Int) -> ByteArray,
) {
    suspend fun load(url: String, includeVideo: Boolean = true): Snapshot {
        val source = validateUrl(url)
        val content = ContentJson.decodeFromString<QuizContent>(fetch(source, MANIFEST_LIMIT).decodeToString(throwOnInvalidSequence = true))
            .validated(source)
        val poem = fetch(content.poemUrl, POEM_LIMIT).decodeToString(throwOnInvalidSequence = true)
        if (poem.isBlank()) throw ContentException(FailureReason.EMPTY_POEM)
        var total = 0
        val images = content.backgrounds.stages.map { imageUrl ->
            val bytes = fetch(imageUrl, IMAGE_LIMIT)
            if (!isSupportedImage(bytes)) throw ContentException(FailureReason.INVALID_IMAGE)
            total += bytes.size
            if (total > TOTAL_IMAGE_LIMIT) throw ContentException(FailureReason.TOTAL_IMAGE_SIZE)
            Base64.encode(bytes)
        }
        val video = content.finaleVideoUrl?.takeIf { includeVideo }?.let {
            val bytes = fetch(it, VIDEO_LIMIT)
            if (bytes.size > VIDEO_LIMIT || !isMp4(bytes)) throw ContentException(FailureReason.INVALID_VIDEO)
            Base64.encode(bytes)
        }
        return Snapshot(source, content, poem, images, video).validated(requireVideo = includeVideo)
    }
}

fun contentHttpClient() = HttpClient {
    install(HttpTimeout) {
        requestTimeoutMillis = 20_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 20_000
    }
    followRedirects = false
}

suspend fun HttpClient.fetchContent(url: String, limit: Int): ByteArray {
    val response = get(validateUrl(url)) {
        if (limit == VIDEO_LIMIT) timeout { requestTimeoutMillis = 180_000 }
    }
    val channel = response.bodyAsChannel()
    if (!response.status.isSuccess()) {
        channel.cancel(null)
        throw ContentException(FailureReason.HTTP_ERROR, response.status.value.toString())
    }
    val bytes = try {
        channel.readRemaining(limit.toLong() + 1).readByteArray()
    } finally {
        channel.cancel(null)
    }
    if (bytes.size > limit) throw ContentException(FailureReason.CONTENT_TOO_LARGE)
    return bytes
}

suspend fun <T> contentAttempt(action: suspend () -> T): Result<T> = try {
    Result.success(action())
} catch (error: CancellationException) {
    throw error
} catch (error: Exception) {
    Result.failure(error)
}
