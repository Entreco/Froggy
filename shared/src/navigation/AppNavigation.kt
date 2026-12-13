package nl.entreco.xmas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import kotlinx.serialization.Serializable

@Serializable
internal enum class AppDestination : NavKey { Setup, Quiz, Finale }

internal fun AppUiState.destination(): AppDestination = when {
    playback.visible -> AppDestination.Finale
    quiz != null -> AppDestination.Quiz
    else -> AppDestination.Setup
}

@Composable
internal fun AppNavigation(model: AppViewModel, state: AppUiState, television: Boolean, onFullscreen: (() -> Unit)?) {
    val latestState = rememberUpdatedState(state)
    NavDisplay(
        backStack = listOf(state.destination()),
        onBack = model::back,
        entryProvider = { key ->
            NavEntry(key) {
                val current = latestState.value
                when (key) {
                    AppDestination.Setup -> SetupScreen(
                        current, television, model::editUrl, { model.load() }, { model.load(sample = true) },
                        { model.openCached(resume = false) }, { model.openCached(resume = true) },
                        model::toggleMotion, onFullscreen,
                    )
                    AppDestination.Quiz -> {
                        val experience = model.experience
                        val quiz = current.quiz
                        if (experience != null && quiz != null) {
                            QuizScreen(
                                current, experience.images,
                                QuizActions(model::start, { answer -> quiz.question?.let { model.answer(it.id, answer) } },
                                    model::next, model::scroll, model::confirmRestart, model::replay),
                                model::toggleImageOnly, model::requestLeave, onFullscreen, television,
                            )
                        }
                    }
                    AppDestination.Finale -> model.finale.player?.let { player ->
                        FinaleScreen(player, current.playback, model.finale::toggle, model::replay, model.finale::hide)
                    }
                }
            }
        },
    )
}
