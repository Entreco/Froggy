package nl.entreco.xmas.ui.setup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.entreco.xmas.presentation.AppUiState
import nl.entreco.xmas.resources.*
import nl.entreco.xmas.ui.components.ActionButton
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SetupScreen(
    state: AppUiState,
    television: Boolean,
    onStart: () -> Unit,
) {
    LaunchedEffect(state.loading) {
        if (!state.loading) {
            delay(80)
            onStart()
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(if (television) 24.dp else 12.dp)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (state.loading) {
                CircularProgressIndicator()
                Text(stringResource(Res.string.preloading))
            }
        }
    }
}
