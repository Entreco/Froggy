package nl.entreco.xmas

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import nl.entreco.xmas.core.*
import nl.entreco.xmas.resources.*
import org.jetbrains.compose.resources.stringResource

internal fun Modifier.quizRail(availableWidth: Dp): Modifier =
    width(availableWidth * 0.42f).fillMaxHeight().clipToBounds().padding(4.dp).testTag("quiz-rail")

@Composable
internal fun QuizScreen(
    state: AppUiState, images: List<ImageBitmap>, actions: QuizActions,
    onImageOnly: () -> Unit, onLeave: () -> Unit, onFullscreen: (() -> Unit)?,
    television: Boolean,
) {
    val quiz = requireNotNull(state.quiz)
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val progress by animateFloatAsState(quiz.progress, tween(if (state.reducedMotion) 0 else 1400))
    val blend = imageBlend(progress.coerceIn(0f, 1f), images.size)
    val toggle = remember { FocusRequester() }
    var previousConfirmation by remember { mutableStateOf(state.confirmation) }
    LaunchedEffect(state.imageOnly, state.confirmation) {
        if (state.imageOnly || previousConfirmation != null && state.confirmation == null) {
            delay(80)
            toggle.requestFocus()
        }
        previousConfirmation = state.confirmation
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { viewport = it.boundsInRoot() }) {
        Background(images, blend, if (quiz.phase == Phase.FEEDBACK && !state.imageOnly) quiz.correct else null, Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val availableHeight = maxHeight
            Column(Modifier.quizRail(maxWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!state.imageOnly && onFullscreen != null) UtilityIconButton(stringResource(Res.string.fullscreen), UtilityIcon.Fullscreen, onFullscreen)
                    UtilityIconButton(stringResource(if (state.imageOnly) Res.string.show_quiz else Res.string.image_only),
                        if (state.imageOnly) UtilityIcon.ShowQuiz else UtilityIcon.ImageOnly, onImageOnly, Modifier.focusRequester(toggle))
                    if (!state.imageOnly) UtilityIconButton(stringResource(Res.string.content), UtilityIcon.Content, onLeave)
                }
                if (!state.imageOnly) {
                    Notices(state.notice, state.error, availableHeight * 0.2f)
                    GlassPanel(images[blend.lower], images[blend.upper], blend.fraction, viewport, Modifier.weight(1f).fillMaxWidth()) {
                        QuizPanel(quiz, actions, television)
                    }
                }
            }
        }
    }
}
