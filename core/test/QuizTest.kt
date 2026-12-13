package nl.entreco.xmas.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class QuizTest {

    private fun content(count: Int = 3) = QuizContent(
        1, "quiz", "1", "Quiz", "./poem.txt",
        Backgrounds(listOf("./portrait.png", "./frog.png")),
        List(count) { index -> Question("q$index", "Vraag?", listOf(Answer("yes", "Ja"), Answer("no", "Nee")), "yes") },
    ).validated("https://example.org/quiz/manifest.json")

    @Test
    fun `all wrong reaches frog and duplicate submissions do not count`() {
        val content = content()
        var state = QuizState().start()
        repeat(3) {
            state = state.answer(content, "no")
            assertEquals(state, state.answer(content, "yes"))
            state = state.next(content)
        }
        assertEquals(Phase.RESULTS, state.phase)
        assertEquals(1f, state.progress(content))
        assertEquals(ImageBlend(3, 3, 0f), imageBlend(state.progress(content), 4))
    }

    @Test
    fun `correct answer preserves progress and mixed results are not full frog`() {
        val content = content()
        var state = QuizState().start().answer(content, "no").next(content)
        val progress = state.progress(content)
        state = state.answer(content, "yes")
        assertTrue(state.lastCorrect(content))
        assertEquals(progress, state.progress(content))
        state = state.next(content).answer(content, "yes").next(content)
        assertEquals(1f / 3, state.progress(content))
        assertEquals(ImageBlend(1, 2, 0f), imageBlend(state.progress(content), 4))
    }

    @Test
    fun `all correct stays portrait including a one-question quiz`() {
        for (count in listOf(1, 3, 100)) {
            val content = content(count)
            var state = QuizState().start()
            repeat(count) { state = state.answer(content, "yes").next(content) }
            assertEquals(0f, state.progress(content))
            assertEquals(Phase.RESULTS, state.phase)
        }
    }

    @Test
    fun `image interpolation is bounded`() {
        assertEquals(ImageBlend(1, 2, .5f), imageBlend(.5f, 4))
        assertFailsWith<IllegalArgumentException> { imageBlend(Float.NaN, 4) }
    }

    @Test
    fun `eight wrong answers show every frame as a settled image`() {
        val content = content(8)
        var state = QuizState().start()
        val frames = mutableSetOf(0)
        repeat(8) {
            state = state.answer(content, "no").next(content)
            val blend = imageBlend(stageProgress(state.progress(content), 8), 8)
            assertEquals(0f, blend.fraction)
            frames.add(blend.lower)
            assertEquals(it == 7, blend.lower == 7)
        }
        assertEquals((0..7).toSet(), frames)
    }

    @Test
    fun `correct answer retains settled stage and mixed quiz never shows full frog`() {
        for (count in listOf(2, 8, 12)) {
            val content = content(8)
            var state = QuizState().start()
            repeat(7) { state = state.answer(content, "no").next(content) }
            val before = stageProgress(state.progress(content), count)
            state = state.answer(content, "yes").next(content)
            assertEquals(before, stageProgress(state.progress(content), count))
            assertTrue(before < 1f)
        }
        assertFailsWith<IllegalArgumentException> { stageProgress(Float.NaN, 8) }
    }

    @Test
    fun `restoration rejects stale revisions and impossible phases`() {
        val content = content()
        val snapshot = Snapshot("https://example.org/quiz/manifest.json", content, "Gedicht", emptyList())
        val saved = SavedSession(snapshot.url, content.contentId, content.revision, QuizState().start())
        assertEquals(Phase.QUESTION, saved.restore(snapshot).phase)
        assertEquals(FailureReason.SESSION_MISMATCH, assertFailsWith<ContentException> { saved.copy(revision = "2").restore(snapshot) }.reason)
        assertEquals(FailureReason.INVALID_PHASE, assertFailsWith<ContentException> { QuizState(phase = Phase.RESULTS).validated(content) }.reason)
        assertEquals(FailureReason.INVALID_SAVED_ANSWERS, assertFailsWith<ContentException> { QuizState(phase = Phase.QUESTION, answerIds = listOf("unknown")).validated(content) }.reason)
        assertEquals(FailureReason.UNKNOWN_ANSWER, assertFailsWith<ContentException> { QuizState().start().answer(content, "unknown") }.reason)
        assertEquals(QuizState(), QuizState().answer(content, "unknown"))
    }

    @Test
    fun `content URLs and schema are validated`() {
        assertEquals("https://example.org/quiz/poem.txt", content().poemUrl)
        assertEquals("https://example.org/images/frog.png", resolveUrl("https://example.org/quiz/manifest.json", "../images/frog.png"))
        assertFailsWith<ContentException> { validateUrl("http://example.org/quiz.json") }
        assertFailsWith<ContentException> { validateUrl("https://user:password@example.org/quiz.json") }
        assertFailsWith<ContentException> { content().copy(schemaVersion = 2).validated("https://example.org/a.json") }
        assertFailsWith<ContentException> { content().copy(questions = emptyList()).validated("https://example.org/a.json") }
        val duplicate = content().questions.first()
        assertFailsWith<ContentException> { content().copy(questions = listOf(duplicate, duplicate)).validated("https://example.org/a.json") }
    }
}
