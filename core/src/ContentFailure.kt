package nl.entreco.xmas.core

enum class FailureReason {
    UNKNOWN, INVALID_URL, HTTPS_REQUIRED, URL_CREDENTIALS, EMPTY_CONTENT_URL,
    UNSUPPORTED_VERSION, MISSING_CONTENT_IDENTITY, MISSING_TITLE, QUESTION_COUNT,
    DUPLICATE_QUESTION_ID, INVALID_QUESTION, ANSWER_COUNT, INVALID_ANSWER,
    DUPLICATE_ANSWER_ID, INVALID_CORRECT_ANSWER, BACKGROUND_COUNT,
    EMPTY_POEM, INVALID_POEM, MISSING_IMAGES, IMAGE_TOO_LARGE, INVALID_IMAGE,
    IMAGE_DIMENSIONS, TOTAL_IMAGE_SIZE, TOTAL_IMAGE_PIXELS, INVALID_VIDEO,
    VIDEO_TOO_LARGE, VIDEO_MISMATCH, SESSION_MISMATCH, INVALID_PROGRESS,
    INVALID_SAVED_ANSWERS, INVALID_PHASE, UNKNOWN_ANSWER, HTTP_ERROR,
    CONTENT_TOO_LARGE, VIDEO_PLAYBACK, VIDEO_PREPARATION, MOVIE_STORAGE,
    MISSING_SESSION,
}

class ContentException(
    val reason: FailureReason,
    vararg arguments: String,
    cause: Throwable? = null,
) : IllegalArgumentException(reason.name, cause) {
    val arguments: List<String> = arguments.toList()
}

fun Throwable.toContentFailure(): ContentException =
    this as? ContentException ?: ContentException(FailureReason.UNKNOWN, cause = this)

internal fun checkContent(condition: Boolean, reason: FailureReason) {
    if (!condition) throw ContentException(reason)
}
