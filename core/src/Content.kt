package nl.entreco.xmas.core

import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom
import io.ktor.http.encodedPath
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val ContentJson = Json { ignoreUnknownKeys = true }

@Serializable
data class Answer(val id: String, val text: String)

@Serializable
data class Question(
    val id: String,
    val text: String,
    val answers: List<Answer>,
    val correctAnswerId: String,
    val explanation: String = "",
)

@Serializable
data class Backgrounds(val stages: List<String>)

@Serializable
data class QuizContent(
    val schemaVersion: Int,
    val contentId: String,
    val revision: String,
    val title: String,
    val poemUrl: String,
    val backgrounds: Backgrounds,
    val questions: List<Question>,
    val finaleVideoUrl: String? = null,
)

fun validateUrl(value: String): String {
    val url = try {
        Url(value)
    } catch (error: IllegalArgumentException) {
        throw ContentException(FailureReason.INVALID_URL, cause = error)
    }
    checkContent(url.protocol.name == "https" && url.host.isNotBlank(), FailureReason.HTTPS_REQUIRED)
    checkContent(url.user == null && url.password == null, FailureReason.URL_CREDENTIALS)
    return url.toString()
}

fun resolveUrl(base: String, reference: String): String {
    checkContent(reference.isNotBlank(), FailureReason.EMPTY_CONTENT_URL)
    val builder = URLBuilder(validateUrl(base)).takeFrom(reference)
    val segments = builder.encodedPath.split("/")
    val normalized = mutableListOf<String>()
    segments.forEachIndexed { index, segment ->
        when (segment) {
            "." -> if (index == segments.lastIndex) normalized.add("")
            ".." -> {
                if (normalized.size > 1) normalized.removeAt(normalized.lastIndex)
                if (index == segments.lastIndex) normalized.add("")
            }
            else -> normalized.add(segment)
        }
    }
    builder.encodedPath = normalized.joinToString("/")
    return validateUrl(builder.buildString())
}

fun QuizContent.validated(baseUrl: String): QuizContent {
    checkContent(schemaVersion == 1, FailureReason.UNSUPPORTED_VERSION)
    checkContent(contentId.isNotBlank() && revision.isNotBlank(), FailureReason.MISSING_CONTENT_IDENTITY)
    checkContent(title.isNotBlank(), FailureReason.MISSING_TITLE)
    checkContent(questions.isNotEmpty() && questions.size <= 100, FailureReason.QUESTION_COUNT)
    checkContent(questions.map { it.id }.distinct().size == questions.size, FailureReason.DUPLICATE_QUESTION_ID)
    questions.forEach { question ->
        checkContent(question.id.isNotBlank() && question.text.isNotBlank(), FailureReason.INVALID_QUESTION)
        checkContent(question.answers.size in 2..8, FailureReason.ANSWER_COUNT)
        checkContent(question.answers.all { it.id.isNotBlank() && it.text.isNotBlank() }, FailureReason.INVALID_ANSWER)
        checkContent(question.answers.map { it.id }.distinct().size == question.answers.size, FailureReason.DUPLICATE_ANSWER_ID)
        checkContent(question.answers.count { it.id == question.correctAnswerId } == 1, FailureReason.INVALID_CORRECT_ANSWER)
    }
    checkContent(backgrounds.stages.size in 2..12, FailureReason.BACKGROUND_COUNT)
    return copy(
        poemUrl = resolveUrl(baseUrl, poemUrl),
        backgrounds = Backgrounds(backgrounds.stages.map { resolveUrl(baseUrl, it) }),
        finaleVideoUrl = finaleVideoUrl?.let { resolveUrl(baseUrl, it) },
    )
}
