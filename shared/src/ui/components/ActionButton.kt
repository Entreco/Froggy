package nl.entreco.xmas

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ActionButton(label: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier, television: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp)
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color(0x55FFFFFF), MaterialTheme.shapes.extraLarge),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0x9923313D), contentColor = Color.White),
    ) { Text(label, fontSize = if (television) 18.sp else 14.sp) }
}
