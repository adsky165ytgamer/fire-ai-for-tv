package com.fireai.tv.input

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface

@Immutable
data class TvSurfaceTokens(
    val containerColor: Color,
    val focusedContainerColor: Color,
    val hoveredContainerColor: Color,
    val focusBorderColor: Color,
    val hoverBorderColor: Color,
    val shape: Shape = RoundedCornerShape(14.dp),
    /** Bounded <= 1.05f to avoid overdraw/re-rasterization on low-RAM TV GPUs. */
    val focusScale: Float = 1.03f,
)

/**
 * Unified interactive surface for D-pad remotes and air-mouse / USB-BT pointers.
 * - Uses `androidx.tv.material3.Surface` exclusively (zero mobile `material3` imports).
 * - Hover state is intentionally quieter than focus state (1.5dp border, scale 1.0f).
 * - Syncs focus on pointer press without consuming the event or double-firing `onClick`.
 * - Suppresses repeated D-pad select `KeyDown` events.
 */
@Composable
fun TvInteractiveSurface(
    onClick: () -> Unit,
    tokens: TvSurfaceTokens,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.(focused: Boolean, hovered: Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()

    val containerColor = when {
        focused -> tokens.focusedContainerColor
        hovered -> tokens.hoveredContainerColor
        else -> tokens.containerColor
    }
    val border = when {
        focused -> Border(BorderStroke(2.5.dp, tokens.focusBorderColor), shape = tokens.shape)
        hovered -> Border(BorderStroke(1.5.dp, tokens.hoverBorderColor), shape = tokens.shape)
        else -> Border.None
    }

    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape = tokens.shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerColor,
            focusedContainerColor = tokens.focusedContainerColor,
        ),
        border = ClickableSurfaceDefaults.border(
            border = border,
            focusedBorder = Border(BorderStroke(2.5.dp, tokens.focusBorderColor), shape = tokens.shape),
        ),
        // Disable tv-material's internal scale so we keep a single bounded graphicsLayer.
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
        modifier = modifier
            .focusRequester(focusRequester)
            .hoverable(interactionSource = interactionSource, enabled = enabled)
            .pointerInput(enabled, focusRequester) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val isMousePress = event.type == PointerEventType.Press &&
                            event.changes.any { it.type == PointerType.Mouse }
                        if (isMousePress && !focused) {
                            runCatching { focusRequester.requestFocus() }
                        }
                    }
                }
            }
            .onPreviewKeyEvent { keyEvent ->
                val isSelect = keyEvent.key == Key.DirectionCenter ||
                    keyEvent.key == Key.Enter ||
                    keyEvent.key == Key.NumPadEnter
                if (isSelect && keyEvent.type == KeyEventType.KeyDown && keyEvent.nativeKeyEvent.repeatCount > 0) {
                    true
                } else {
                    false
                }
            }
            .graphicsLayer {
                val s = if (focused) tokens.focusScale else 1f
                scaleX = s
                scaleY = s
            },
    ) {
        Box { content(focused, hovered) }
    }
}

/**
 * Scroll-wheel aware modifier for LazyColumn / transcript containers on air-mouse & BT mice.
 * Converts discrete wheel ticks to pixel deltas without interfering with D-pad navigation.
 */
fun Modifier.pointerWheelScroll(
    onScrollDeltaPx: (Float) -> Unit,
    pxPerTick: Float = 96f,
): Modifier = this.pointerInput(onScrollDeltaPx, pxPerTick) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            if (event.type == PointerEventType.Scroll) {
                val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                if (deltaY != 0f) {
                    onScrollDeltaPx(deltaY * pxPerTick)
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }
}

/**
 * Remote media key dispatcher for stopping/resuming active streaming replies.
 */
fun handleMediaKey(
    event: KeyEvent,
    isStreaming: Boolean,
    onStopStream: () -> Unit,
    onToggleVoice: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown || event.nativeKeyEvent.repeatCount > 0) return false
    return when (event.key) {
        Key.MediaStop -> if (isStreaming) { onStopStream(); true } else false
        Key.MediaPlayPause -> {
            if (isStreaming) onStopStream() else onToggleVoice()
            true
        }
        else -> false
    }
}
