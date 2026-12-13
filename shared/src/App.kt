package nl.entreco.xmas

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.reload.DevelopmentEntryPoint

@Composable
@DevelopmentEntryPoint
fun App(television: Boolean = false, onFullscreen: (() -> Unit)? = null) {
    val model = rememberAppViewModel()
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(model) {
        model.foreground(true)
        onStopOrDispose { model.foreground(false) }
    }
    GameBackHandler(state.quiz != null || state.confirmation != null, model::back)
    AppTheme {
        Surface(
            modifier = Modifier.fillMaxSize().remoteNavigation().onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown && it.key == Key.Escape) { model.back(); true } else false
            },
            color = Color(0xFF101925), contentColor = Color.White,
        ) {
            AppNavigation(model, state, television, onFullscreen)
            state.confirmation?.let {
                ConfirmationDialog(it, television, model::confirm, model::dismissConfirmation)
            }
        }
    }
}
