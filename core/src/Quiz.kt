package nl.entreco.xmas.core

import kotlinx.serialization.Serializable
import kotlin.math.floor
import kotlin.math.roundToInt

@Serializable
enum class Phase { POEM, QUESTION, FEEDBACK, RESULTS }

@Serializable
data class QuizState(
    val phase: Phase = Phase.POEM,
    val answerIds: List<String> = emptyList(),
    val poemScroll: Int = 0,
) {
    fun wrongCount(content: QuizContent): Int =
        answerIds.indices.count { answerIds[it] != content.questions[it].correctAnswerId }

    fun progress(content: QuizContent): Float = wrongCount(content).toFloat() / content.questions.size

    fun lastCorrect(content: QuizContent): Boolean =
        answerIds.isNotEmpty() && answerIds.last() == content.questions[answerIds.lastIndex].correctAnswerId

    fun start(): QuizState = if (phase == Phase.POEM) copy(phase = Phase.QUESTION) else this

    fun answer(content: QuizContent, answerId: String): QuizState {
        if (phase != Phase.QUESTION) return this
        val question = content.questions.getOrNull(answerIds.size) ?: return this
        require(question.answers.any { it.id == answerId }) { "Onbekend antwoord." }
        return copy(phase = Phase.FEEDBACK, answerIds = answerIds + answerId)
    }

    fun next(content: QuizContent): QuizState = if (phase != Phase.FEEDBACK) this else copy(
        phase = if (answerIds.size == content.questions.size) Phase.RESULTS else Phase.QUESTION,
    )

    fun validated(content: QuizContent): QuizState {
        require(poemScroll >= 0 && answerIds.size <= content.questions.size) { "Ongeldige opgeslagen voortgang." }
        require(answerIds.indices.all { index ->
            content.questions[index].answers.any { it.id == answerIds[index] }
        }) { "De opgeslagen antwoorden passen niet bij deze inhoud." }
        require(when (phase) {
            Phase.POEM -> answerIds.isEmpty()
            Phase.QUESTION -> answerIds.size < content.questions.size
            Phase.FEEDBACK -> answerIds.isNotEmpty()
            Phase.RESULTS -> answerIds.size == content.questions.size
        }) { "De opgeslagen fase past niet bij deze voortgang." }
        return this
    }
}

data class ImageBlend(val lower: Int, val upper: Int, val fraction: Float)

fun stageProgress(progress: Float, imageCount: Int): Float {
    require(imageCount >= 2 && progress.isFinite() && progress in 0f..1f)
    // Settle on real frames, reserving the full frog for an all-wrong quiz.
    val last = imageCount - 1
    val stage = if (progress == 1f) last else (progress * last).roundToInt().coerceAtMost(last - 1)
    return stage.toFloat() / last
}

fun imageBlend(progress: Float, imageCount: Int): ImageBlend {
    require(imageCount >= 2 && progress.isFinite() && progress in 0f..1f)
    val position = progress * (imageCount - 1)
    val lower = floor(position).toInt()
    return ImageBlend(lower, (lower + 1).coerceAtMost(imageCount - 1), position - lower)
}
