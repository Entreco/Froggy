package nl.entreco.xmas

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import nl.entreco.xmas.core.*
import nl.entreco.xmas.data.ContentLoader
import nl.entreco.xmas.data.SessionRepository
import nl.entreco.xmas.navigation.AppNavigation
import nl.entreco.xmas.playback.PlaybackState
import nl.entreco.xmas.presentation.AppUiState
import nl.entreco.xmas.presentation.AppViewModel
import nl.entreco.xmas.ui.components.remoteNavigation
import nl.entreco.xmas.ui.finale.FinaleScreen
import nl.entreco.xmas.ui.theme.AppTheme
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ScreenTest {
    @Test
    fun `navigation entry renders current state without changing the route key`() = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val store = MemoryStore()
        val sessions = SessionRepository(store, Dispatchers.Unconfined)
        val loader = ContentLoader(
            remote = { error("unused") }, bundled = { error("unused") },
            bundledMovie = { error("unused") }, fetchMovie = { error("unused") },
            movies = object : MovieCache {
                override suspend fun find(key: String): String? = null
                override suspend fun store(key: String, bytes: ByteArray): String = error("unused")
            },
            sessions = sessions,
        )
        val model = AppViewModel(loader, sessions, scopeOverride = scope)
        val state = mutableStateOf(AppUiState(loading = true))
        try {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(960.dp, 540.dp)) {
                        AppNavigation(model, state.value, television = true, onFullscreen = null)
                    }
                }
            }
            onNodeWithText("Gedicht, beelden en finalefilm vooraf laden…").assertExists()
            runOnIdle { state.value = state.value.copy(loading = false) }
            mainClock.advanceTimeBy(200)
            onNodeWithText("Gedicht, beelden en finalefilm vooraf laden…").assertDoesNotExist()
            onNodeWithText("Voorbeeld spelen").assertIsEnabled().assertIsFocused()
            runOnIdle { state.value = state.value.copy(url = "https://example.org/manifest.json") }
            onNodeWithText("Inhoud laden").assertIsEnabled()
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `finale controls render without a media engine and accept remote commands`() = runComposeUiTest {
        val player = FakePlayer()
        val playback = mutableStateOf(PlaybackState(visible = true, playing = true))
        var toggles = 0
        var replays = 0
        var results = 0
        setContent {
            AppTheme {
                Box(Modifier.requiredSize(960.dp, 540.dp).remoteNavigation()) {
                    FinaleScreen(
                        player, playback.value,
                        onToggle = { toggles++; playback.value = playback.value.copy(playing = !playback.value.playing) },
                        onReplay = { replays++ }, onResults = { results++ },
                        surface = {},
                    )
                }
            }
        }
        mainClock.advanceTimeBy(200)
        onNodeWithText("Pauzeren").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("Afspelen").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.MediaPlayPause) }
        kotlin.test.assertEquals(2, toggles)
        onRoot().performKeyInput { pressKey(Key.DirectionDown); pressKey(Key.Enter) }
        kotlin.test.assertEquals(1, replays)
        onRoot().performKeyInput { pressKey(Key.DirectionDown); pressKey(Key.Enter) }
        kotlin.test.assertEquals(1, results)
    }
}
