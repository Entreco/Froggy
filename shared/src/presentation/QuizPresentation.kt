package nl.entreco.xmas

import nl.entreco.xmas.core.*

internal data class QuizPresentation(
    val phase: Phase,
    val poem: String,
    val poemScroll: Int,
    val question: Question?,
    val questionIndex: Int,
    val total: Int,
    val selectedAnswer: String?,
    val correct: Boolean,
    val wrongCount: Int,
    val progress: Float,
    val canReplay: Boolean,
) {
    val correctAnswerText: String? = question?.answers?.first { it.id == question.correctAnswerId }?.text
    val score: Int = total - wrongCount
    val outcome: QuizOutcome = when (wrongCount) {
        0 -> QuizOutcome.Perfect
        total -> QuizOutcome.Frog
        else -> QuizOutcome.Mixed
    }
}

internal enum class QuizOutcome { Perfect, Frog, Mixed }

internal fun quizPresentation(snapshot: Snapshot, state: QuizState, canReplay: Boolean): QuizPresentation {
    val index = if (state.phase == Phase.FEEDBACK) state.answerIds.lastIndex else state.answerIds.size
    return QuizPresentation(
        state.phase, snapshot.poem, state.poemScroll, snapshot.content.questions.getOrNull(index),
        index, snapshot.content.questions.size, state.answerIds.getOrNull(index),
        state.lastCorrect(snapshot.content), state.wrongCount(snapshot.content),
        stageProgress(state.progress(snapshot.content), snapshot.images.size.coerceAtLeast(2)), canReplay,
    )
}

internal data class QuizActions(
    val start: () -> Unit,
    val answer: (String) -> Unit,
    val next: () -> Unit,
    val scroll: (Int) -> Unit,
    val restart: () -> Unit,
    val replay: () -> Unit,
)
