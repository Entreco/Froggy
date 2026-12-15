package nl.entreco.xmas.ui.quiz

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.*
import nl.entreco.xmas.core.*
import nl.entreco.xmas.presentation.AppUiState
import nl.entreco.xmas.presentation.QuizActions
import nl.entreco.xmas.resources.*
import nl.entreco.xmas.ui.components.GlassPanel
import org.jetbrains.compose.resources.stringResource

internal fun Modifier.quizRail(availableWidth: Dp): Modifier =
    widthIn(min = availableWidth * 0.42f, max = 400.dp)
        .wrapContentHeight()
        .clipToBounds()
        .padding(4.dp)
        .testTag("quiz-rail")

@Composable
internal fun QuizScreen(
    state: AppUiState, images: List<ImageBitmap>,
    actions: QuizActions,
    onFullscreen: (() -> Unit)?,
    television: Boolean,
) {
    val quiz = requireNotNull(state.quiz)
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val progress by animateFloatAsState(quiz.progress, tween(if (state.reducedMotion) 0 else 1400))
    val blend = imageBlend(progress.coerceIn(0f, 1f), images.size)
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { viewport = it.boundsInRoot() }) {
        Background(
            images,
            blend,
            if (quiz.phase == Phase.FEEDBACK) quiz.correct else null,
            Modifier.fillMaxSize()
        )
        BoxWithConstraints(
            Modifier
                .wrapContentHeight()
                .safeDrawingPadding()
        ) {
            Column(Modifier.quizRail(maxWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onFullscreen != null)
                        IconButton(onClick = onFullscreen) {
                            Icon(
                                imageVector = Icons.Default.Fullscreen,
                                contentDescription = stringResource(Res.string.fullscreen)
                            )
                        }
                }

                Spacer(Modifier.weight(1f))

                GlassPanel(
                    images[blend.lower],
                    images[blend.upper],
                    blend.fraction,
                    viewport,
                    Modifier
                        .wrapContentHeight()
                        .fillMaxWidth()
                ) {
                    QuizPanel(quiz, actions, television)
                }
            }
        }
    }
}
