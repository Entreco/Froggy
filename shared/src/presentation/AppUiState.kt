package nl.entreco.xmas

import kotlinx.serialization.Serializable
import nl.entreco.xmas.core.QuizState

@Serializable
internal enum class Confirmation { Leave, Restart }
internal enum class NoticeKind { Restored, Offline, SnapshotSave, ProgressSave }
internal data class Notice(val kind: NoticeKind, val revision: String = "", val failure: Throwable? = null)

internal data class AppUiState(
    val url: String = "",
    val loading: Boolean = true,
    val cachedRevision: String? = null,
    val canResume: Boolean = false,
    val reducedMotion: Boolean = false,
    val imageOnly: Boolean = false,
    val confirmation: Confirmation? = null,
    val quiz: QuizPresentation? = null,
    val playback: PlaybackState = PlaybackState(),
    val error: Throwable? = null,
    val notice: Notice? = null,
)

@Serializable
internal data class AppRestoration(
    val url: String = "",
    val identity: String = "",
    val quiz: QuizState = QuizState(),
    val reducedMotion: Boolean = false,
    val imageOnly: Boolean = false,
    val confirmation: Confirmation? = null,
    val playback: PlaybackState = PlaybackState(),
)
