package nl.entreco.xmas.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import kotlinx.serialization.Serializable
import nl.entreco.xmas.presentation.AppUiState
import nl.entreco.xmas.presentation.AppViewModel
import nl.entreco.xmas.presentation.QuizActions
import nl.entreco.xmas.ui.finale.FinaleScreen
import nl.entreco.xmas.ui.quiz.QuizScreen
import nl.entreco.xmas.ui.setup.SetupScreen

@Serializable
internal enum class AppDestination : NavKey { Setup, Quiz, Finale }

internal fun AppUiState.destination(): AppDestination = when {
    playback.visible -> AppDestination.Finale
    quiz != null -> AppDestination.Quiz
    else -> AppDestination.Setup
}

@Composable
internal fun AppNavigation(
    model: AppViewModel,
    state: AppUiState,
    television: Boolean,
    onFullscreen: (() -> Unit)?
) {
    val latestState = rememberUpdatedState(state)
    NavDisplay(
        backStack = listOf(state.destination()),
        onBack = model::back,
        entryProvider = { key ->
            NavEntry(key) {
                val current = latestState.value
                when (key) {
                    AppDestination.Setup -> SetupScreen(
                        current, television,
                        onStart = { model.load() },
                    )

                    AppDestination.Quiz -> {
                        val experience = model.experience
                        val quiz = current.quiz
                        if (experience != null && quiz != null) {
                            QuizScreen(
                                current,
                                experience.images,
                                QuizActions(
                                    model::start,
                                    { answer ->
                                        quiz.question?.let {
                                            model.answer(
                                                it.id,
                                                answer
                                            )
                                        }
                                    },
                                    model::next,
                                    model::scroll,
                                    model::replay
                                ),
                                onFullscreen,
                                television,
                            )
                        }
                    }

                    AppDestination.Finale -> model.finale.player?.let { player ->
                        FinaleScreen(
                            player,
                            current.playback,
                            model.finale::toggle,
                            model::replay,
                            model.finale::hide
                        )
                    }
                }
            }
        },
    )
}
