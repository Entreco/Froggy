package nl.entreco.xmas.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit

@Composable
internal fun ActionButton(label: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier, television: Boolean = false, quiz: Boolean = false, feedback: Boolean? = null) {
    var focused by remember { mutableStateOf(false) }
    val shape = if (quiz) RoundedCornerShape(8.dp) else MaterialTheme.shapes.extraLarge
    val feedbackColor = feedback?.let { if (it) Color(0xFF75E9B1) else Color(0xFFFFA6A6) }
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp)
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 3.dp else 1.dp, if (focused) Color.White else feedbackColor ?: if (quiz) Color(0x668FAAC2) else Color(0x55FFFFFF), shape),
        shape = shape,
        contentPadding = PaddingValues(horizontal = if (quiz) 8.dp else 12.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (quiz) Color(0xDF102D59) else Color(0x9923313D),
            contentColor = Color.White,
            disabledContainerColor = when (feedback) {
                true -> Color(0xE020594E)
                false -> Color(0xE06A3546)
                null -> if (quiz) Color(0xD03A4D5C) else ButtonDefaults.buttonColors().disabledContainerColor
            },
            disabledContentColor = if (quiz) Color(0xFFE0E7EC) else ButtonDefaults.buttonColors().disabledContentColor,
        ),
    ) { Text(label, modifier = if (quiz) Modifier.fillMaxWidth() else Modifier, textAlign = if (quiz) TextAlign.Start else TextAlign.Center,
        fontSize = if (television) 18.sp else 14.sp, lineHeight = if (!quiz) TextUnit.Unspecified else if (television) 22.sp else 18.sp) }
}

@Composable
internal fun QuizButton(label: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier, television: Boolean = false, feedback: Boolean? = null) {
    ActionButton(label, onClick, enabled, modifier, television, quiz = true, feedback = feedback)
}
