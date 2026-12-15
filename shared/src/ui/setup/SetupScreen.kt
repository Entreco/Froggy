package nl.entreco.xmas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.entreco.xmas.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SetupScreen(
    state: AppUiState, television: Boolean, onUrl: (String) -> Unit, onLoad: () -> Unit,
    onSample: () -> Unit, onOffline: () -> Unit, onResume: () -> Unit,
    onMotion: () -> Unit, onFullscreen: (() -> Unit)?,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(state.loading) { if (!state.loading) { delay(80); focus.requestFocus() } }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(if (television) 24.dp else 12.dp)) {
        val noticeHeight = maxHeight * 0.2f
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.app_title), fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (onFullscreen != null) UtilityIconButton(stringResource(Res.string.fullscreen), UtilityIcon.Fullscreen, onFullscreen)
            }
            Notices(state.notice, state.error, noticeHeight)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(Res.string.setup_intro), fontSize = 22.sp)
                Text(stringResource(Res.string.setup_help))
                OutlinedTextField(state.url, onUrl, label = { Text(stringResource(Res.string.manifest_url)) },
                    enabled = !state.loading, singleLine = true, modifier = Modifier.fillMaxWidth())
                ActionButton(stringResource(Res.string.load_content), onLoad, !state.loading && state.url.isNotBlank(),
                    modifier = if (state.url.isNotBlank()) Modifier.focusRequester(focus) else Modifier, television = television)
                ActionButton(stringResource(Res.string.play_sample), onSample, !state.loading,
                    modifier = if (state.url.isBlank()) Modifier.focusRequester(focus) else Modifier, television = television)
                state.cachedRevision?.let {
                    ActionButton(stringResource(Res.string.play_offline, it), onOffline, !state.loading, television = television)
                    if (state.canResume) ActionButton(stringResource(Res.string.resume_quiz), onResume, !state.loading, television = television)
                }
                ActionButton(stringResource(if (state.reducedMotion) Res.string.enable_motion else Res.string.reduce_motion), onMotion, television = television)
                if (state.loading) {
                    CircularProgressIndicator()
                    Text(stringResource(Res.string.preloading))
                }
            }
        }
    }
}
