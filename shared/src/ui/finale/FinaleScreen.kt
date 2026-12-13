package nl.entreco.xmas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import nl.entreco.xmas.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FinaleScreen(
    player: FinalePlayer, state: PlaybackState, onToggle: () -> Unit, onReplay: () -> Unit, onResults: () -> Unit,
    surface: @Composable (Modifier) -> Unit = { FinaleSurface(player, it) },
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); first.requestFocus() }
    Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.MediaPlayPause) { onToggle(); true } else false
    }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            surface(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        }
        Column(Modifier.fillMaxWidth(0.15f).fillMaxHeight().padding(8.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            player.error?.let { Text(failureMessage(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.background(Color.Black).padding(8.dp)) }
            ActionButton(stringResource(if (state.playing) Res.string.pause else Res.string.play), onToggle, modifier = Modifier.focusRequester(first))
            ActionButton(stringResource(Res.string.replay_movie), onReplay)
            ActionButton(stringResource(Res.string.show_results), onResults)
        }
    }
}
