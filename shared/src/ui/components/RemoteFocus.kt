package nl.entreco.xmas.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun Modifier.remoteNavigation(): Modifier {
    val focus = LocalFocusManager.current
    return onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) false
        else when (event.key) {
            Key.DirectionDown, Key.DirectionRight -> focus.moveFocus(FocusDirection.Next)
            Key.DirectionUp, Key.DirectionLeft -> focus.moveFocus(FocusDirection.Previous)
            else -> false
        }
    }
}

@Composable
internal fun Modifier.readingFocus(): Modifier {
    var focused by remember { mutableStateOf(false) }
    return onFocusChanged { focused = it.isFocused }
        .border(if (focused) 2.dp else 0.dp, if (focused) Color.White else Color.Transparent, MaterialTheme.shapes.small)
        .focusable()
}

internal fun Modifier.scrollKeys(scroll: ScrollState, scope: CoroutineScope): Modifier = onPreviewKeyEvent { event ->
    val step = (scroll.viewportSize / 3).coerceAtLeast(1)
    if (event.type != KeyEventType.KeyDown) false
    else when (event.key) {
        Key.DirectionDown -> if (scroll.canScrollForward) {
            scope.launch { scroll.scrollTo((scroll.value + step).coerceAtMost(scroll.maxValue)) }
            true
        } else false
        Key.DirectionUp -> if (scroll.canScrollBackward) {
            scope.launch { scroll.scrollTo((scroll.value - step).coerceAtLeast(0)) }
            true
        } else false
        else -> false
    }
}
