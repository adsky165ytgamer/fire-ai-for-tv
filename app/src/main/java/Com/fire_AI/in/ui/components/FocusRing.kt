package Com.fire_AI.`in`.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme

/** False while the last input was a touch or mouse press, so pointer users don't see remote-style focus outlines. */
val LocalShowFocus = compositionLocalOf { true }

/** Bold outline that shows while this element (or a child) has focus. Essential for D-pad use. */
@Composable
fun Modifier.focusRing(shape: Shape): Modifier {
    var focused by remember { mutableStateOf(false) }
    val show = LocalShowFocus.current
    val color by animateColorAsState(
        targetValue = if (focused && show) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(durationMillis = 120),
        label = "focusRing",
    )
    return this
        .onFocusChanged { focused = it.hasFocus }
        .border(3.dp, color, shape)
}
