package com.fireai.tv.input

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer

/**
 * Stable identifier for a focusable slot or group. Never holds View/Context/Lambda refs.
 */
@JvmInline
value class FocusSlot(val id: String)

/**
 * Destination-scoped registry of [FocusRequester]s.
 * Call [clear] inside `DisposableEffect.onDispose` so zero focus references outlive a screen.
 */
class FocusRegistry {
    private val groupRequesters = HashMap<FocusSlot, FocusRequester>(8)
    private val lastChildRequesters = HashMap<FocusSlot, FocusRequester>(8)

    fun requesterFor(slot: FocusSlot): FocusRequester =
        groupRequesters.getOrPut(slot) { FocusRequester() }

    fun recordFocusedChild(group: FocusSlot, child: FocusRequester) {
        lastChildRequesters[group] = child
    }

    fun lastFocusedIn(group: FocusSlot): FocusRequester? =
        lastChildRequesters[group]

    fun clearGroup(group: FocusSlot) {
        lastChildRequesters.remove(group)
        groupRequesters.remove(group)
    }

    fun clear() {
        lastChildRequesters.clear()
        groupRequesters.clear()
    }
}

@Composable
fun rememberFocusRegistry(): FocusRegistry {
    val registry = remember { FocusRegistry() }
    DisposableEffect(registry) {
        onDispose { registry.clear() }
    }
    return registry
}

/**
 * Focus boundary host built on Compose TV 1.1.0 focus APIs (`onEnter`, `onExit`, `cancelFocusChange()`).
 * Restores focus to the last focused child in [groupSlot] and optionally traps focus inside while a
 * modal/voice overlay is active.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FocusGroupHost(
    groupSlot: FocusSlot,
    registry: FocusRegistry,
    modifier: Modifier = Modifier,
    lockFocusInside: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val fallback = remember(groupSlot, registry) { registry.requesterFor(groupSlot) }
    Box(
        modifier = modifier
            .focusRestorer(fallback = fallback)
            .focusProperties {
                onEnter = {
                    val target = registry.lastFocusedIn(groupSlot)
                    if (target != null) {
                        runCatching { target.requestFocus() }
                    }
                }
                onExit = {
                    if (lockFocusInside) {
                        cancelFocusChange()
                    }
                }
            }
            .focusGroup(),
        content = content,
    )
}
