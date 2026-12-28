package com.fireai.tv.input

import androidx.compose.runtime.Immutable

/**
 * Active input modality driving focus-outline visibility and hover affordances.
 */
@Immutable
sealed interface InputMode {
    data object Dpad : InputMode
    data object Pointer : InputMode
    data object Keyboard : InputMode
}
