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

class ContentException(message: String) : Exception(message)

private fun checkContent(condition: Boolean, message: String) {
    if (!condition) throw ContentException(message)
}

fun validateUrl(value: String): String {
    val url = try {
        Url(value)
    } catch (error: IllegalArgumentException) {
        throw ContentException("Ongeldige URL: ${error.message}")
    }
    checkContent(url.protocol.name == "https" && url.host.isNotBlank(), "Gebruik een volledige HTTPS-URL.")
    checkContent(url.user == null && url.password == null, "Gebruik geen inloggegevens in een URL.")
    return url.toString()
}

fun resolveUrl(base: String, reference: String): String {
    checkContent(reference.isNotBlank(), "Een inhouds-URL is leeg.")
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
    checkContent(schemaVersion == 1, "Deze inhoudsversie wordt niet ondersteund.")
    checkContent(contentId.isNotBlank() && revision.isNotBlank(), "Inhoud-ID en revisie zijn verplicht.")
    checkContent(title.isNotBlank(), "De titel ontbreekt.")
    checkContent(questions.isNotEmpty() && questions.size <= 100, "Gebruik 1 tot 100 vragen.")
    checkContent(questions.map { it.id }.distinct().size == questions.size, "Vraag-ID's moeten uniek zijn.")
    questions.forEach { question ->
        checkContent(question.id.isNotBlank() && question.text.isNotBlank(), "Een vraag mist een ID of tekst.")
        checkContent(question.answers.size in 2..8, "Elke vraag heeft 2 tot 8 antwoorden nodig.")
        checkContent(question.answers.all { it.id.isNotBlank() && it.text.isNotBlank() }, "Een antwoord is leeg.")
        checkContent(question.answers.map { it.id }.distinct().size == question.answers.size, "Antwoord-ID's moeten uniek zijn.")
        checkContent(question.answers.count { it.id == question.correctAnswerId } == 1, "Een vraag mist een geldig juist antwoord.")
    }
    checkContent(backgrounds.stages.size in 2..12, "Gebruik 2 tot 12 achtergrondbeelden.")
    return copy(
        poemUrl = resolveUrl(baseUrl, poemUrl),
        backgrounds = Backgrounds(backgrounds.stages.map { resolveUrl(baseUrl, it) }),
        finaleVideoUrl = finaleVideoUrl?.let { resolveUrl(baseUrl, it) },
    )
}
