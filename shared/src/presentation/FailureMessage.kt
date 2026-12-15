package nl.entreco.xmas.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import nl.entreco.xmas.core.FailureReason
import nl.entreco.xmas.core.toContentFailure
import nl.entreco.xmas.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun failureMessage(error: Throwable?): String {
    val failure = error?.toContentFailure()
    LaunchedEffect(error) {
        if (error != null && (failure?.reason == FailureReason.UNKNOWN || failure?.cause != null)) {
            error.printStackTrace()
        }
    }
    val reason = failure?.reason ?: FailureReason.UNKNOWN
    if (reason == FailureReason.HTTP_ERROR) {
        return stringResource(failureResource(reason), failure?.arguments?.firstOrNull().orEmpty())
    }
    return stringResource(failureResource(reason))
}

internal fun failureResource(reason: FailureReason): StringResource = when (reason) {
    FailureReason.UNKNOWN -> Res.string.failure_unknown
    FailureReason.INVALID_URL -> Res.string.failure_invalid_url
    FailureReason.HTTPS_REQUIRED -> Res.string.failure_https_required
    FailureReason.URL_CREDENTIALS -> Res.string.failure_url_credentials
    FailureReason.EMPTY_CONTENT_URL -> Res.string.failure_empty_content_url
    FailureReason.UNSUPPORTED_VERSION -> Res.string.failure_unsupported_version
    FailureReason.MISSING_CONTENT_IDENTITY -> Res.string.failure_missing_content_identity
    FailureReason.MISSING_TITLE -> Res.string.failure_missing_title
    FailureReason.QUESTION_COUNT -> Res.string.failure_question_count
    FailureReason.DUPLICATE_QUESTION_ID -> Res.string.failure_duplicate_question_id
    FailureReason.INVALID_QUESTION -> Res.string.failure_invalid_question
    FailureReason.ANSWER_COUNT -> Res.string.failure_answer_count
    FailureReason.INVALID_ANSWER -> Res.string.failure_invalid_answer
    FailureReason.DUPLICATE_ANSWER_ID -> Res.string.failure_duplicate_answer_id
    FailureReason.INVALID_CORRECT_ANSWER -> Res.string.failure_invalid_correct_answer
    FailureReason.BACKGROUND_COUNT -> Res.string.failure_background_count
    FailureReason.EMPTY_POEM -> Res.string.failure_empty_poem
    FailureReason.INVALID_POEM -> Res.string.failure_invalid_poem
    FailureReason.MISSING_IMAGES -> Res.string.failure_missing_images
    FailureReason.IMAGE_TOO_LARGE -> Res.string.failure_image_too_large
    FailureReason.INVALID_IMAGE -> Res.string.failure_invalid_image
    FailureReason.IMAGE_DIMENSIONS -> Res.string.failure_image_dimensions
    FailureReason.TOTAL_IMAGE_SIZE -> Res.string.failure_total_image_size
    FailureReason.TOTAL_IMAGE_PIXELS -> Res.string.failure_total_image_pixels
    FailureReason.INVALID_VIDEO -> Res.string.failure_invalid_video
    FailureReason.VIDEO_TOO_LARGE -> Res.string.failure_video_too_large
    FailureReason.VIDEO_MISMATCH -> Res.string.failure_video_mismatch
    FailureReason.SESSION_MISMATCH -> Res.string.failure_session_mismatch
    FailureReason.INVALID_PROGRESS -> Res.string.failure_invalid_progress
    FailureReason.INVALID_SAVED_ANSWERS -> Res.string.failure_invalid_saved_answers
    FailureReason.INVALID_PHASE -> Res.string.failure_invalid_phase
    FailureReason.UNKNOWN_ANSWER -> Res.string.failure_unknown_answer
    FailureReason.HTTP_ERROR -> Res.string.failure_http_error
    FailureReason.CONTENT_TOO_LARGE -> Res.string.failure_content_too_large
    FailureReason.VIDEO_PLAYBACK -> Res.string.failure_video_playback
    FailureReason.VIDEO_PREPARATION -> Res.string.failure_video_preparation
    FailureReason.MOVIE_STORAGE -> Res.string.failure_movie_storage
    FailureReason.MISSING_SESSION -> Res.string.failure_missing_session
}
