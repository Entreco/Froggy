package nl.entreco.xmas

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.*
import nl.entreco.xmas.core.*
import nl.entreco.xmas.data.ContentLoader
import nl.entreco.xmas.data.SessionRepository
import nl.entreco.xmas.navigation.AppDestination
import nl.entreco.xmas.navigation.destination
import nl.entreco.xmas.playback.FinaleController
import nl.entreco.xmas.playback.PlaybackState
import nl.entreco.xmas.presentation.AppRestoration
import nl.entreco.xmas.presentation.AppViewModel
import nl.entreco.xmas.presentation.Confirmation
import kotlin.test.*

internal class MemoryStore : ContentStore {
    var snapshot: String? = null
    var session: String? = null
    var failSnapshot = false
    var failSession = false
    var beforeSnapshotWrite: (suspend () -> Unit)? = null
    var beforeSessionWrite: (suspend () -> Unit)? = null
    override suspend fun readSnapshot() = snapshot
    override suspend fun readSession() = session
    override suspend fun writeSnapshot(value: String) {
        beforeSnapshotWrite?.invoke()
        if (failSnapshot) throw ContentException(FailureReason.MOVIE_STORAGE)
        snapshot = value
    }
    override suspend fun writeSession(value: String) {
        beforeSessionWrite?.invoke()
        if (failSession) throw ContentException(FailureReason.MOVIE_STORAGE)
        session = value
    }
}

internal class FakePlayer : FinalePlayer {
    override var ready = true
    override var playing = false
    override var ended = false
    override var error: Throwable? = null
    override var positionMs = 0L
    var released = 0
    var plays = 0
    override fun play() { playing = true; plays++ }
    override fun pause() { playing = false }
    override fun seekTo(positionMs: Long) { this.positionMs = positionMs; ended = false }
    override fun release() { released++; playing = false }
}

private val testContent = QuizContent(
    1, "id", "rev", "Quiz", "./poem.txt", Backgrounds(listOf("./one.png", "./two.png")),
    listOf(Question("q", "Question", listOf(Answer("a", "A"), Answer("b", "B")), "a")),
).validated("https://example.org/manifest.json")

private fun snapshot(video: Boolean = true): Snapshot {
    // A one-pixel PNG keeps validation real without loading bundled private artwork.
    val png = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aL1sAAAAASUVORK5CYII="
    return Snapshot("https://example.org/manifest.json",
        testContent.copy(finaleVideoUrl = if (video) "https://example.org/movie.mp4" else null),
        "Poem", listOf(png, png))
}

private class Fixture(video: Boolean = true) {
    val store = MemoryStore()
    val sessions = SessionRepository(store, kotlinx.coroutines.Dispatchers.Unconfined)
    val player = FakePlayer()
    var downloads = 0
    var cachedPath: String? = null
    var imageFailure: Throwable? = null
    var preparationGate: CompletableDeferred<Unit>? = null
    var decodingGate: CompletableDeferred<Unit>? = null
    val snapshot = snapshot(video)
    val loader = ContentLoader(
        remote = { snapshot }, bundled = { snapshot }, bundledMovie = { movie() },
        fetchMovie = { downloads++; movie() },
        movies = object : MovieCache {
            override suspend fun find(key: String) = cachedPath
            override suspend fun store(key: String, bytes: ByteArray): String { cachedPath = "movie"; return "movie" }
        },
        sessions = sessions,
        images = {
            decodingGate?.await()
            imageFailure?.let { throw it }
            listOf(ImageBitmap(1, 1), ImageBitmap(1, 1))
        },
        player = { preparationGate?.await(); player },
        workDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
    )

    private fun movie() = byteArrayOf(0, 0, 0, 12, 102, 116, 121, 112, 0, 0, 0, 0)
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppLogicTest {
    @Test
    fun `restoration preserves legacy serialized format`() {
        val json = """{"url":"https://example.org/manifest.json","identity":"revision","reducedMotion":true,"imageOnly":true,"confirmation":"Leave","playback":{"visible":true,"positionMs":4200,"playWhenReady":false}}"""
        val expected = AppRestoration(
            url = "https://example.org/manifest.json", identity = "revision", reducedMotion = true,
            imageOnly = true, confirmation = Confirmation.Leave,
            playback = PlaybackState(visible = true, positionMs = 4200, playWhenReady = false),
        )
        assertEquals(expected, ContentJson.decodeFromString<AppRestoration>(json))
        assertEquals(json, ContentJson.encodeToString(expected))
    }

    @Test
    fun `loading waits for player readiness and ignores duplicate load requests`() = runTest {
        val fixture = Fixture()
        fixture.preparationGate = CompletableDeferred()
        val model = AppViewModel(fixture.loader, fixture.sessions, scopeOverride = backgroundScope)
        runCurrent()
        model.load()
        model.load()
        runCurrent()
        assertTrue(model.state.value.loading)
        assertNull(model.state.value.quiz)
        assertEquals(1, fixture.downloads)
        fixture.preparationGate!!.complete(Unit)
        runCurrent()
        assertFalse(model.state.value.loading)
        assertEquals(Phase.POEM, model.state.value.quiz?.phase)
        assertFalse(fixture.player.playing)
    }

    @Test
    fun `quiz events lock stale answers and launch finale exactly once`() = runTest {
        val fixture = Fixture()
        val model = AppViewModel(fixture.loader, fixture.sessions, scopeOverride = backgroundScope)
        runCurrent()
        model.load(); runCurrent()
        model.start()
        model.answer("stale", "a")
        assertEquals(Phase.QUESTION, model.state.value.quiz?.phase)
        model.answer("q", "b")
        model.answer("q", "a")
        assertEquals(1, model.state.value.quiz?.wrongCount)
        model.next(); model.next(); runCurrent()
        assertEquals(AppDestination.Finale, model.state.value.destination())
        assertEquals(1, fixture.player.plays)
        assertEquals(Phase.RESULTS, model.state.value.quiz?.phase)
        model.back(); runCurrent()
        assertEquals(AppDestination.Quiz, model.state.value.destination())
        model.confirmRestart()
        model.confirm()
        assertEquals(Phase.POEM, model.state.value.quiz?.phase)
    }

    @Test
    fun `no-video quiz ends at results and save errors are warnings`() = runTest {
        val fixture = Fixture(video = false)
        fixture.store.failSnapshot = true
        fixture.store.failSession = true
        val model = AppViewModel(fixture.loader, fixture.sessions, scopeOverride = backgroundScope)
        runCurrent()
        model.load(); runCurrent()
        assertNotNull(model.state.value.quiz)
        assertNotNull(model.state.value.notice?.failure)
        assertNull(model.state.value.error)
        model.start(); model.answer("q", "a"); model.next(); runCurrent()
        assertEquals(AppDestination.Quiz, model.state.value.destination())
        assertEquals(0, model.state.value.quiz?.wrongCount)
        assertEquals(0, fixture.downloads)
    }

    @Test
    fun `offline movie misses and revision mismatches fail explicitly`() = runTest {
        val fixture = Fixture()
        val failure = assertFailsWith<ContentException> { fixture.loader.prepare(fixture.snapshot, allowDownload = false) }
        assertEquals(FailureReason.VIDEO_MISMATCH, failure.reason)
        assertEquals(0, fixture.downloads)
        fixture.sessions.save(fixture.snapshot)
        val model = AppViewModel(fixture.loader, fixture.sessions, AppRestoration(identity = "wrong"), scopeOverride = backgroundScope)
        runCurrent()
        assertEquals(FailureReason.SESSION_MISMATCH, (model.state.value.error as ContentException).reason)
        assertNull(model.state.value.quiz)
    }

    @Test
    fun `recreation restores paused finale and image-only quiz state from small payload`() = runTest {
        val fixture = Fixture()
        val model = AppViewModel(fixture.loader, fixture.sessions, scopeOverride = backgroundScope)
        runCurrent(); model.load(); runCurrent()
        model.start(); model.answer("q", "a"); model.next(); runCurrent()
        model.finale.toggle()
        fixture.player.positionMs = 4200
        advanceTimeBy(201); runCurrent()
        val saved = model.restoration()
        val json = ContentJson.encodeToString(saved)
        assertTrue(json.length < 1000)
        assertFalse(json.contains("images"))
        val copy = ContentJson.decodeFromString<AppRestoration>(json)
        val replacement = Fixture()
        replacement.cachedPath = "movie"
        replacement.store.snapshot = fixture.store.snapshot
        val restored = AppViewModel(replacement.loader, replacement.sessions, copy, scopeOverride = backgroundScope)
        runCurrent()
        assertEquals(AppDestination.Finale, restored.state.value.destination())
        assertEquals(4200, replacement.player.positionMs)
        assertFalse(replacement.player.playing)
        assertFalse(restored.state.value.playback.playWhenReady)
        restored.back(); restored.toggleImageOnly()
        val imageOnly = restored.restoration()
        assertTrue(imageOnly.imageOnly)
    }

    @Test
    fun `content failure and cancellation never publish a partially ready session`() = runTest {
        val fixture = Fixture()
        fixture.imageFailure = ContentException(FailureReason.INVALID_IMAGE)
        val model = AppViewModel(fixture.loader, fixture.sessions, scopeOverride = backgroundScope)
        runCurrent(); model.load(); runCurrent()
        assertNull(model.experience)
        assertEquals(FailureReason.INVALID_IMAGE, (model.state.value.error as ContentException).reason)
        fixture.imageFailure = CancellationException()
        assertFailsWith<CancellationException> { fixture.loader.load("https://example.org", false) }
    }

    @Test
    fun `playback lifecycle preserves user intent completion is once and release is idempotent`() = runTest {
        val player = FakePlayer()
        var completions = 0
        val controller = FinaleController(backgroundScope, onCompleted = { completions++ })
        controller.attach(player)
        controller.replay()
        assertTrue(player.playing)
        controller.foreground(false)
        assertFalse(player.playing)
        assertTrue(controller.state.value.playWhenReady)
        controller.foreground(true)
        assertTrue(player.playing)
        controller.toggle()
        controller.foreground(false); controller.foreground(true)
        assertFalse(player.playing)
        controller.replay()
        player.ended = true
        advanceTimeBy(401); runCurrent()
        assertEquals(1, completions)
        assertFalse(controller.state.value.visible)
        controller.release(); controller.release()
        assertEquals(1, player.released)
    }

    @Test
    fun `session writes are ordered and restore validates matching revision`() = runTest {
        val fixture = Fixture()
        fixture.sessions.save(fixture.snapshot)
        val first = SavedSession(fixture.snapshot.url, "id", "rev", QuizState())
        val latest = first.copy(state = QuizState().start())
        fixture.sessions.save(first)
        fixture.sessions.save(latest)
        assertEquals(latest, fixture.sessions.session())
        assertEquals(Phase.QUESTION, fixture.sessions.session()!!.restore(fixture.snapshot).phase)
        val wrong = latest.copy(revision = "other")
        assertEquals(FailureReason.SESSION_MISMATCH, assertFailsWith<ContentException> { wrong.restore(fixture.snapshot) }.reason)
    }

    @Test
    fun `cancelling prepared content releases the player and preserves cancellation`() = runTest {
        val fixture = Fixture()
        val entered = CompletableDeferred<Unit>()
        fixture.store.beforeSnapshotWrite = {
            entered.complete(Unit)
            kotlinx.coroutines.awaitCancellation()
        }
        val job = launch { fixture.loader.load("https://example.org", sample = false) }
        entered.await()
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals(1, fixture.player.released)
        assertNull(fixture.store.snapshot)
    }

    @Test
    fun `slow persistence cannot overwrite the most recent quiz state`() = runTest {
        val fixture = Fixture(video = false)
        fixture.store.beforeSessionWrite = { delay(100) }
        val model = AppViewModel(fixture.loader, fixture.sessions, scopeOverride = backgroundScope)
        runCurrent(); model.load(); runCurrent()
        model.start()
        model.answer("q", "a")
        model.next()
        advanceTimeBy(301); runCurrent()
        assertEquals(Phase.RESULTS, fixture.sessions.session()?.state?.phase)
        assertEquals(listOf("a"), fixture.sessions.session()?.state?.answerIds)
    }
}
