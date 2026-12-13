package nl.entreco.xmas.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.io.encoding.Base64
import kotlin.test.*

class RepositoryTest {
    private val image = Base64.decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j8WQAAAAASUVORK5CYII=")
    private val manifest = QuizContent(
        1, "quiz", "1", "Quiz", "./poem.txt", Backgrounds(listOf("./one.png", "./two.png")),
        listOf(Question("q", "Vraag?", listOf(Answer("a", "Ja"), Answer("b", "Nee")), "a")),
    )
    private fun repository(poem: String = "Een gedicht", picture: ByteArray = image) = ContentRepository { url, _ ->
        when {
            url.endsWith("manifest.json") -> ContentJson.encodeToString(manifest).encodeToByteArray()
            url.endsWith("poem.txt") -> poem.encodeToByteArray()
            else -> picture
        }
    }

    @Test
    fun `loader pins a complete snapshot and supports cached serialization`() = runBlocking {
        val snapshot = repository().load("https://example.org/quiz/manifest.json")
        assertEquals("Een gedicht", snapshot.poem)
        assertEquals(2, snapshot.images.size)
        assertContentEquals(image, snapshot.imageBytes(0))
        assertEquals(snapshot, ContentJson.decodeFromString<Snapshot>(ContentJson.encodeToString(snapshot)).validated())
    }

    @Test
    fun `empty poems and unsupported image data are errors`() = runBlocking<Unit> {
        assertEquals(FailureReason.EMPTY_POEM, assertFailsWith<ContentException> { repository(poem = " ").load("https://example.org/manifest.json") }.reason)
        assertEquals(FailureReason.INVALID_IMAGE, assertFailsWith<ContentException> { repository(picture = "not an image".encodeToByteArray()).load("https://example.org/manifest.json") }.reason)
    }

    @Test
    fun `dimensions are checked before image decode`() {
        assertTrue(isSupportedImage(image))
        assertFalse(isSupportedImage(image.copyOf(20)))
        val oversized = image.copyOf()
        oversized[16] = 127
        assertFalse(isSupportedImage(oversized))
    }

    @Test
    fun `download errors remain explicit and cancellation is not swallowed`() = runBlocking<Unit> {
        val failure = ContentRepository { _, _ -> throw ContentException(FailureReason.HTTP_ERROR, "404") }
        val error = contentAttempt { failure.load("https://example.org/manifest.json") }.exceptionOrNull() as ContentException
        assertEquals(FailureReason.HTTP_ERROR, error.reason)
        assertEquals(listOf("404"), error.arguments)
        assertFailsWith<CancellationException> { contentAttempt<Unit> { throw CancellationException("cancel") } }
        val cause = IllegalStateException("diagnostic")
        val wrapped = cause.toContentFailure()
        assertEquals(FailureReason.UNKNOWN, wrapped.reason)
        assertSame(cause, wrapped.cause)
        assertSame(wrapped, wrapped.toContentFailure())
    }

    @Test
    fun `snapshot rejects incomplete assets and oversized poems`() {
        val valid = manifest.validated("https://example.org/manifest.json")
        assertFailsWith<IllegalArgumentException> { Snapshot("https://example.org/manifest.json", valid, "Gedicht", emptyList()).validated() }
        assertFailsWith<IllegalArgumentException> { Snapshot("https://example.org/manifest.json", valid, "a".repeat(POEM_LIMIT + 1), listOf(Base64.encode(image), Base64.encode(image))).validated() }
        val error = assertFailsWith<ContentException> {
            Snapshot("https://example.org/manifest.json", valid, "Gedicht", listOf("!!", Base64.encode(image))).validated()
        }
        assertEquals(FailureReason.INVALID_IMAGE, error.reason)
        assertNotNull(error.cause)
    }

    @Test
    fun `aggregate decoded image memory is bounded`() {
        val large = image.copyOf()
        fun integer(offset: Int, value: Int) {
            repeat(4) { index -> large[offset + index] = (value ushr ((3 - index) * 8)).toByte() }
        }
        integer(16, 8000)
        integer(20, 4000)
        assertTrue(isSupportedImage(large))
        val content = manifest.validated("https://example.org/manifest.json")
        val snapshot = Snapshot("https://example.org/manifest.json", content, "Gedicht", listOf(Base64.encode(large), Base64.encode(large)))
        val error = assertFailsWith<ContentException> { snapshot.validated() }
        assertEquals(FailureReason.TOTAL_IMAGE_PIXELS, error.reason)
    }

    @Test
    fun `finale is fully fetched and pinned before content becomes available`() = runBlocking<Unit> {
        val movie = byteArrayOf(0, 0, 0, 12, 102, 116, 121, 112, 105, 115, 111, 109)
        val requested = mutableListOf<Pair<String, Int>>()
        val withMovie = manifest.copy(finaleVideoUrl = "./videos/finale.mp4")
        val repository = ContentRepository { url, limit ->
            requested.add(url to limit)
            when {
                url.endsWith("manifest.json") -> ContentJson.encodeToString(withMovie).encodeToByteArray()
                url.endsWith("poem.txt") -> "Gedicht".encodeToByteArray()
                url.endsWith(".mp4") -> movie
                else -> image
            }
        }
        val snapshot = repository.load("https://example.org/manifest.json")
        assertContentEquals(movie, snapshot.videoBytes())
        assertEquals("https://example.org/videos/finale.mp4" to VIDEO_LIMIT, requested.last())
        assertEquals(snapshot, ContentJson.decodeFromString<Snapshot>(ContentJson.encodeToString(snapshot)).validated())
        assertFailsWith<IllegalArgumentException> { snapshot.copy(finaleVideo = null).validated() }
        assertFailsWith<IllegalArgumentException> { snapshot.copy(finaleVideo = Base64.encode(image)).validated() }
        assertFailsWith<ContentException> { withMovie.copy(finaleVideoUrl = "http://example.org/movie.mp4").validated(snapshot.url) }
    }

    @Test
    fun `invalid video blocks loading rather than starting without finale`() = runBlocking<Unit> {
        val repository = ContentRepository { url, _ ->
            when {
                url.endsWith("manifest.json") -> ContentJson.encodeToString(manifest.copy(finaleVideoUrl = "./movie.mp4")).encodeToByteArray()
                url.endsWith("poem.txt") -> "Gedicht".encodeToByteArray()
                else -> image
            }
        }
        assertFailsWith<ContentException> { repository.load("https://example.org/manifest.json") }
    }

    @Test
    fun `native metadata defers movie to a separate file cache without base64 movie allocation`() = runBlocking<Unit> {
        val requests = mutableListOf<String>()
        val repository = ContentRepository { url, _ ->
            requests.add(url)
            when {
                url.endsWith("manifest.json") -> ContentJson.encodeToString(manifest.copy(finaleVideoUrl = "./movie.mp4")).encodeToByteArray()
                url.endsWith("poem.txt") -> "Gedicht".encodeToByteArray()
                else -> image
            }
        }
        val snapshot = repository.load("https://example.org/manifest.json", includeVideo = false)
        assertNull(snapshot.finaleVideo)
        assertTrue(requests.none { it.endsWith(".mp4") })
        snapshot.validated(requireVideo = false)
        assertFailsWith<IllegalArgumentException> { snapshot.validated() }
    }
}
