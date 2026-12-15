package nl.entreco.xmas.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
internal fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFECCB86), onPrimary = Color(0xFF16202A), surface = Color(0xFF17202A),
        ),
        content = content,
    )
}
