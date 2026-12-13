package nl.entreco.xmas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.entreco.xmas.core.Phase
import nl.entreco.xmas.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QuizPanel(
    state: QuizPresentation, actions: QuizActions, television: Boolean, wide: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    val font = if (television) 22.sp else 18.sp
    val scroll = rememberScrollState()
    LaunchedEffect(state.phase, state.questionIndex) {
        scroll.scrollTo(if (state.phase == Phase.POEM) state.poemScroll else 0)
        delay(80)
        first.requestFocus()
    }
    if (state.phase == Phase.POEM) {
        LaunchedEffect(scroll.value) { if (state.poemScroll != scroll.value) actions.scroll(scroll.value) }
    }
    Column(Modifier.fillMaxWidth().remoteNavigation().verticalScroll(scroll).testTag("game-scroll"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (state.phase) {
            Phase.POEM -> {
                Box(Modifier.fillMaxWidth().focusRequester(first).scrollKeys(scroll, scope).readingFocus()) {
                    Text(state.poem, fontSize = font, lineHeight = if (television) 30.sp else 26.sp)
                }
                ActionButton(stringResource(Res.string.start_quiz), actions.start, television = television)
            }
            Phase.QUESTION, Phase.FEEDBACK -> {
                val question = requireNotNull(state.question)
                Text(stringResource(Res.string.question_counter, state.questionIndex + 1, state.total),
                    color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                Text(question.text, fontSize = font, fontWeight = FontWeight.Bold,
                    modifier = Modifier.scrollKeys(scroll, scope).readingFocus())
                question.answers.chunked(if (wide) question.answers.size.coerceAtMost(4) else 1).forEach { row ->
                    if (state.phase == Phase.QUESTION || row.any { it.id == state.selectedAnswer }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            row.forEach { answer ->
                                val index = question.answers.indexOf(answer)
                                ActionButton(
                                    stringResource(if (state.selectedAnswer == answer.id) Res.string.selected_answer_label else Res.string.answer_label, index + 1, answer.text),
                                    { actions.answer(answer.id) }, state.phase == Phase.QUESTION,
                                    Modifier.weight(1f).then(if (index == 0 && state.phase == Phase.QUESTION) Modifier.focusRequester(first) else Modifier),
                                    television,
                                )
                            }
                        }
                    }
                }
                if (state.phase == Phase.FEEDBACK) {
                    Column(Modifier.fillMaxWidth().scrollKeys(scroll, scope).readingFocus(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(if (state.correct) Res.string.correct_feedback else Res.string.incorrect_feedback), fontSize = font, fontWeight = FontWeight.Bold)
                        Text(stringResource(Res.string.correct_answer, state.correctAnswerText.orEmpty()), fontSize = 20.sp)
                        if (question.explanation.isNotBlank()) Text(question.explanation, fontSize = 20.sp)
                    }
                    ActionButton(stringResource(if (state.questionIndex + 1 == state.total) Res.string.view_result else Res.string.next_question),
                        actions.next, modifier = Modifier.focusRequester(first), television = television)
                }
            }
            Phase.RESULTS -> {
                Column(Modifier.fillMaxWidth().scrollKeys(scroll, scope).readingFocus(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text(stringResource(Res.string.score, state.score, state.total),
                        fontSize = if (television) 28.sp else 24.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(when (state.outcome) {
                        QuizOutcome.Perfect -> Res.string.result_perfect
                        QuizOutcome.Frog -> Res.string.result_frog
                        QuizOutcome.Mixed -> Res.string.result_mixed
                    }), fontSize = font)
                }
                ActionButton(stringResource(Res.string.restart), actions.restart, modifier = Modifier.focusRequester(first), television = television)
                if (state.canReplay) ActionButton(stringResource(Res.string.watch_movie), actions.replay, television = television)
            }
        }
    }
}
