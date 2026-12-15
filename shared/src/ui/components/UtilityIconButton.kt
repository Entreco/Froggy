package nl.entreco.xmas.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal enum class UtilityIcon { Fullscreen, ImageOnly, ShowQuiz, Content }

@Composable
internal fun UtilityIconButton(label: String, icon: UtilityIcon, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Button(
        onClick = onClick,
        modifier = modifier.size(48.dp).onFocusChanged { focused = it.isFocused }
            .border(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color(0x668FAAC2), shape)
            .semantics { contentDescription = label },
        shape = shape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xDF102D59), contentColor = Color.White),
    ) {
        Canvas(Modifier.size(24.dp)) {
            val scale = size.width / 24f
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(
                Color.White, Offset(x1 * scale, y1 * scale), Offset(x2 * scale, y2 * scale),
                strokeWidth = 2f * scale, cap = StrokeCap.Round,
            )
            when (icon) {
                UtilityIcon.Fullscreen -> {
                    line(4f, 9f, 4f, 4f); line(4f, 4f, 9f, 4f)
                    line(15f, 4f, 20f, 4f); line(20f, 4f, 20f, 9f)
                    line(4f, 15f, 4f, 20f); line(4f, 20f, 9f, 20f)
                    line(15f, 20f, 20f, 20f); line(20f, 20f, 20f, 15f)
                }
                UtilityIcon.ImageOnly -> {
                    drawRoundRect(Color.White, Offset(3f * scale, 4f * scale), Size(18f * scale, 16f * scale),
                        androidx.compose.ui.geometry.CornerRadius(2f * scale), style = Stroke(2f * scale))
                    drawCircle(Color.White, 1.5f * scale, Offset(8f * scale, 9f * scale))
                    line(5f, 17f, 10f, 12f); line(10f, 12f, 13f, 15f)
                    line(13f, 15f, 16f, 12f); line(16f, 12f, 19f, 16f)
                }
                UtilityIcon.ShowQuiz -> {
                    line(4f, 6f, 6f, 6f); line(10f, 6f, 20f, 6f)
                    line(4f, 12f, 6f, 12f); line(10f, 12f, 20f, 12f)
                    line(4f, 18f, 6f, 18f); line(10f, 18f, 20f, 18f)
                }
                UtilityIcon.Content -> {
                    line(10f, 5f, 4f, 12f); line(4f, 12f, 10f, 19f)
                    line(4f, 12f, 18f, 12f); line(18f, 5f, 20f, 5f); line(20f, 5f, 20f, 19f)
                }
            }
        }
    }
}
