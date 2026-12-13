package nl.entreco.xmas

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import org.jetbrains.compose.resources.painterResource
import desktopapp.generated.resources.Res
import desktopapp.generated.resources.AppIcon256

fun main() {
    System.setProperty("compose.interop.blending", "true")
    application {
        val state = rememberWindowState()
        Window(
            onCloseRequest = ::exitApplication,
            title = "Froggy",
            icon = painterResource(Res.drawable.AppIcon256),
            state = state,
            onPreviewKeyEvent = { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && state.placement == WindowPlacement.Fullscreen) {
                    state.placement = WindowPlacement.Floating
                    true
                } else false
            },
        ) {
            App(onFullscreen = {
                state.placement = if (state.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
            })
        }
    }
}
