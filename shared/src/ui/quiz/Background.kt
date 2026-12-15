package nl.entreco.xmas.ui.quiz

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import nl.entreco.xmas.core.ImageBlend

internal val QuizFeedbackBorderWidth = 6.dp

@Composable
internal fun Background(images: List<ImageBitmap>, blend: ImageBlend, feedback: Boolean?, modifier: Modifier = Modifier) {
    Box(modifier) {
        Image(images[blend.lower], null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth)
        Image(images[blend.upper], null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth, alpha = blend.fraction)
        feedback?.let {
            Box(Modifier.fillMaxSize().border(QuizFeedbackBorderWidth, if (it) Color(0xFF38CF80) else Color(0xFFE56060)))
        }
    }
}
