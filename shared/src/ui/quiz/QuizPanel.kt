package nl.entreco.xmas.ui.quiz

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.entreco.xmas.core.Phase
import nl.entreco.xmas.presentation.QuizActions
import nl.entreco.xmas.presentation.QuizPresentation
import nl.entreco.xmas.resources.*
import nl.entreco.xmas.ui.components.QuizButton
import nl.entreco.xmas.ui.components.readingFocus
import nl.entreco.xmas.ui.components.remoteNavigation
import nl.entreco.xmas.ui.components.scrollKeys
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds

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
        delay(80.milliseconds)
        first.requestFocus()
    }
    if (state.phase == Phase.POEM) {
        LaunchedEffect(scroll.value) { if (state.poemScroll != scroll.value) actions.scroll(scroll.value) }
    }
    Column(
        Modifier
            .wrapContentHeight()
            .remoteNavigation(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(scroll)
                .testTag("game-scroll"), verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (state.phase) {
                Phase.POEM -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(first)
                            .scrollKeys(scroll, scope)
                            .readingFocus()
                    ) {
                        Text(
                            state.poem,
                            fontSize = font,
                            lineHeight = if (television) 30.sp else 26.sp
                        )
                    }
                    QuizButton(
                        stringResource(Res.string.start_quiz),
                        actions.start,
                        modifier = Modifier.fillMaxWidth(),
                        television = television
                    )
                }

                Phase.QUESTION, Phase.FEEDBACK -> {
                    val question = requireNotNull(state.question)
                    Text(
                        stringResource(
                            Res.string.question_counter,
                            state.questionIndex + 1,
                            state.total
                        ),
                        color = Color(0xFFFFDEA0),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (state.phase == Phase.QUESTION) {
                        Text(
                            question.text,
                            fontSize = font,
                            lineHeight = if (television) 28.sp else 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xC7225593),
                                            Color(0xD00C244B)
                                        )
                                    ), RoundedCornerShape(8.dp)
                                )
                                .border(1.dp, Color(0x668EB5DD), RoundedCornerShape(8.dp))
                                .scrollKeys(scroll, scope)
                                .readingFocus()
                                .padding(12.dp)
                        )
                    }
                    question.answers.chunked(if (wide) question.answers.size.coerceAtMost(4) else 1)
                        .forEach { row ->
                            if (state.phase == Phase.QUESTION || row.any { it.id == state.selectedAnswer }) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    row.filter { state.phase == Phase.QUESTION || it.id == state.selectedAnswer }
                                        .forEach { answer ->
                                            val index = question.answers.indexOf(answer)
                                            QuizButton(
                                                stringResource(
                                                    if (state.selectedAnswer == answer.id) Res.string.selected_answer_label else Res.string.answer_label,
                                                    index + 1,
                                                    answer.text
                                                ),
                                                { actions.answer(answer.id) },
                                                state.phase == Phase.QUESTION,
                                                Modifier
                                                    .weight(1f)
                                                    .then(
                                                        if (index == 0 && state.phase == Phase.QUESTION) Modifier.focusRequester(
                                                            first
                                                        ) else Modifier
                                                    ),
                                                television,
                                                feedback = if (state.phase == Phase.FEEDBACK) state.correct else null,
                                            )
                                        }
                                }
                            }
                        }
                    if (state.phase == Phase.FEEDBACK) {
                        val accent = if (state.correct) Color(0xFF75E9B1) else Color(0xFFFFA6A6)
                        val shape = RoundedCornerShape(10.dp)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    Brush.verticalGradient(listOf(accent, Color(0xFF7998C0))),
                                    shape
                                )
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xE0284C85),
                                            Color(0xEB101F3D)
                                        )
                                    ), shape
                                )
                                .scrollKeys(scroll, scope)
                                .readingFocus()
                                .padding(10.dp)
                                .testTag("quiz-feedback"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    Modifier
                                        .padding(2.dp)
                                        .size(7.dp)
                                        .rotate(45f)
                                        .background(accent)
                                )
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(1.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    accent,
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )
                            }
                            Text(
                                stringResource(if (state.correct) Res.string.correct_feedback else Res.string.incorrect_feedback),
                                fontSize = font,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                stringResource(
                                    Res.string.correct_answer,
                                    state.correctAnswerText.orEmpty()
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0x773B6CA8), RoundedCornerShape(6.dp))
                                    .padding(4.dp),
                                color = Color(0xFFFFE6AC),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = if (television) 18.sp else 16.sp
                            )
                            if (question.explanation.isNotBlank()) Text(
                                question.explanation,
                                fontSize = if (television) 18.sp else 16.sp
                            )
                        }
                    }
                }

                Phase.RESULTS -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .scrollKeys(scroll, scope)
                            .readingFocus(),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Text(
                            stringResource(Res.string.score, state.score, state.total),
                            fontSize = if (television) 28.sp else 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(Res.string.result_perfect), fontSize = font
                        )
                    }
                    if (state.canReplay) QuizButton(
                        stringResource(Res.string.watch_movie),
                        actions.replay,
                        modifier = Modifier.fillMaxWidth(),
                        television = television
                    )
                }
            }
        }
        if (state.phase == Phase.FEEDBACK) {
            QuizButton(
                stringResource(if (state.questionIndex + 1 == state.total) Res.string.view_result else Res.string.next_question),
                actions.next,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(first),
                television = television
            )
        }
    }
}
