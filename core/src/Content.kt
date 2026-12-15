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

