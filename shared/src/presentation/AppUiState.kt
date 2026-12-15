package nl.entreco.xmas.presentation

import kotlinx.serialization.Serializable
import nl.entreco.xmas.core.QuizState
import nl.entreco.xmas.playback.PlaybackState

internal data class AppUiState(
    val loading: Boolean = true,
    val reducedMotion: Boolean = false,
    val quiz: QuizPresentation? = null,
    val playback: PlaybackState = PlaybackState(),
    val error: Throwable? = null,
)

@Serializable
internal data class AppRestoration(
    val identity: String = "",
    val quiz: QuizState = QuizState(),
    val reducedMotion: Boolean = false,
    val playback: PlaybackState = PlaybackState(),
)
