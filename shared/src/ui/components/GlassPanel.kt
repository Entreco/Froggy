package nl.entreco.xmas.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.material3.MaterialTheme
import kotlin.math.roundToInt

@Composable
internal fun GlassPanel(lower: ImageBitmap, upper: ImageBitmap, fraction: Float, viewport: Rect, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current
    val shape = MaterialTheme.shapes.large
    Box(modifier.onGloballyPositioned { bounds = it.boundsInRoot() }.shadow(12.dp, shape).clip(shape)) {
        if (viewport.width > 0 && viewport.height > 0) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                        .offset { IntOffset((viewport.left - bounds.left).roundToInt(), (viewport.top - bounds.top).roundToInt()) }
                        .requiredSize(with(density) { viewport.width.toDp() }, with(density) { viewport.height.toDp() })
                        .blur(20.dp),
                ) {
                    Image(lower, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth)
                    Image(upper, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth, alpha = fraction)
                }
            }
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xBC102A4E), Color(0xD5091429)))))
        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0x20FFFFFF), Color.Transparent))))
        Box(Modifier.matchParentSize().border(1.dp, Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x22FFFFFF))), shape))
        Box(Modifier.fillMaxWidth().padding(8.dp)) { content() }
    }
}
