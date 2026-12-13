package nl.entreco.xmas

import androidx.compose.runtime.Composable
import nl.entreco.xmas.core.*

@Composable
internal fun QuizPanelHarness(
    snapshot: Snapshot, state: QuizState, update: ((QuizState) -> QuizState) -> Unit,
    television: Boolean, wide: Boolean, onRestart: () -> Unit, onFinale: (() -> Unit)? = null,
) {
    QuizPanel(
        quizPresentation(snapshot, state, onFinale != null),
        QuizActions(
            start = { update { it.start() } },
            answer = { id -> update { it.answer(snapshot.content, id) } },
            next = {
                update { it.next(snapshot.content) }
                if (state.answerIds.size == snapshot.content.questions.size) onFinale?.invoke()
            },
            scroll = { value -> update { it.copy(poemScroll = value) } },
            restart = onRestart, replay = { onFinale?.invoke() },
        ),
        television, wide,
    )
}
