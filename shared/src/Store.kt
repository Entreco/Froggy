package nl.entreco.xmas

import androidx.compose.runtime.Composable
import nl.entreco.xmas.core.ContentStore

@Composable
expect fun rememberContentStore(): ContentStore

@Composable
expect fun GameBackHandler(enabled: Boolean, onBack: () -> Unit)
