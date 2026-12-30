package com.fireai.core.model

enum class ScrollDirection { UP, DOWN, LEFT, RIGHT }

enum class PaneTarget { LAUNCHER, SIDEKICK, INPUT }

/**
 * Closed allowlist of launcher & sidekick actions the AI may propose.
 * Zero reflection; parsed explicitly by [ToolCallParser].
 */
sealed interface AgentAction {
    val isSideEffecting: Boolean

    data class OpenApp(
        val packageName: String? = null,
        val appName: String? = null,
    ) : AgentAction {
        override val isSideEffecting: Boolean = true
    }

    /** Best-effort return-to-home / dismiss overlay; never claims force-kill. */
    data class CloseApp(
        val packageName: String? = null,
    ) : AgentAction {
        override val isSideEffecting: Boolean = true
    }

    data class Scroll(
        val direction: ScrollDirection,
        val steps: Int = 1,
    ) : AgentAction {
        override val isSideEffecting: Boolean = false
    }

    data class OpenSettings(
        val section: String? = null,
    ) : AgentAction {
        override val isSideEffecting: Boolean = true
    }

    data class ToggleSetting(
        val setting: String,
        val enabled: Boolean? = null,
    ) : AgentAction {
        override val isSideEffecting: Boolean = true
    }

    /** Opt-in, gated, downscaled screen-capture request. */
    data class CaptureScreen(
        val reason: String? = null,
    ) : AgentAction {
        override val isSideEffecting: Boolean = true
    }

    data class FocusPane(
        val pane: PaneTarget,
    ) : AgentAction {
        override val isSideEffecting: Boolean = false
    }
}

data class PendingActionProposal(
    val id: Long,
    val action: AgentAction,
    val summary: String,
    val requiresConfirmation: Boolean = action.isSideEffecting,
)

sealed interface ToolResult {
    data class Success(val message: String, val action: AgentAction) : ToolResult
    data class NeedsConfirmation(val proposal: PendingActionProposal) : ToolResult
    data class FallbackToSettings(val message: String, val action: AgentAction) : ToolResult
    data class Denied(val reason: String, val action: AgentAction) : ToolResult
    data class Error(val message: String, val action: AgentAction? = null) : ToolResult
}

data class ParsedAssistantTurn(
    val displayText: String,
    val actions: List<PendingActionProposal>,
)
