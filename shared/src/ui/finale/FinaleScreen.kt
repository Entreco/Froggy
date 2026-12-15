package nl.entreco.xmas.ui.finale

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.entreco.xmas.FinalePlayer
import nl.entreco.xmas.FinaleSurface
import nl.entreco.xmas.playback.PlaybackState
import nl.entreco.xmas.presentation.failureMessage
import nl.entreco.xmas.resources.*
import nl.entreco.xmas.ui.components.ActionButton
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun FinaleScreen(
    player: FinalePlayer, state: PlaybackState, onToggle: () -> Unit, onReplay: () -> Unit, onResults: () -> Unit,
    surface: @Composable (Modifier) -> Unit = { FinaleSurface(player, it) },
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80.milliseconds); first.requestFocus() }
    Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.MediaPlayPause) { onToggle(); true } else false
    }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            surface(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        }
        Row(Modifier.fillMaxHeight().safeDrawingPadding().padding(8.dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = onToggle, modifier = Modifier.focusRequester(first)) {
                Icon(
                    imageVector = if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = stringResource(Res.string.play)
                )
            }

            IconButton(onClick = onReplay) {
                Icon(
                    imageVector = Icons.Default.Replay,
                    contentDescription = stringResource(Res.string.replay_movie)
                )
            }

            IconButton(onClick = onResults) {
                Icon(
                    imageVector = Icons.Default.Checklist,
                    contentDescription = stringResource(Res.string.replay_movie)
                )
            }
        }
        player.error?.let { Text(failureMessage(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.background(Color.Black).padding(8.dp)) }
    }
}
