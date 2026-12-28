package com.fireai.core.model

/**
 * Hard memory budgets for low-RAM Android TV devices (1–1.5 GB RAM class).
 */
object TranscriptLimits {
    /** Maximum completed messages retained in UI state; older turns stay on disk. */
    const val MAX_VISIBLE_MESSAGES = 40

    /** Maximum prior turns sent as prompt context per request. */
    const val MAX_CONTEXT_MESSAGES = 20

    /** Hard cap on characters buffered for a single active streamed reply (~32 KiB UTF-16). */
    const val MAX_TAIL_CHARS = 16_384

    /** ~12.5 Hz flush interval so weak TV GPUs are never flooded per token. */
    const val BATCH_INTERVAL_MS = 80L

    /** Hard byte cap for a single SSE line before allocating a String. */
    const val MAX_SSE_LINE_BYTES = 64 * 1024

    /** Hard byte cap for an accumulated SSE event frame. */
    const val MAX_SSE_FRAME_BYTES = 128 * 1024
}

/**
 * Lifecycle phase of the single tail reply currently being streamed.
 */
sealed interface StreamPhase {
    data object Idle : StreamPhase
    data object Connecting : StreamPhase
    data object Streaming : StreamPhase
    data class Failed(val failure: GeminiFailure) : StreamPhase
}

/**
 * Tail-only state isolated from the completed transcript list so only ONE
 * LazyColumn item recomposes during token streaming.
 */
data class StreamTail(
    val epoch: Int = 0,
    val revision: Long = 0L,
    val text: String = "",
    val phase: StreamPhase = StreamPhase.Idle,
    val truncated: Boolean = false,
) {
    val isActive: Boolean
        get() = phase is StreamPhase.Connecting || phase is StreamPhase.Streaming
}

/**
 * Bounded mutable buffer used strictly inside the streaming coroutine to avoid
 * unbounded heap growth on runaway SSE responses. Not exposed to the UI directly.
 */
class BoundedStreamBuffer(
    private val maxChars: Int = TranscriptLimits.MAX_TAIL_CHARS,
) {
    private val sb = StringBuilder(minOf(256, maxChars))
    private var dirty = false

    var wasTruncated: Boolean = false
        private set

    fun append(chunk: String): Boolean {
        if (chunk.isEmpty() || wasTruncated) return false
        val remaining = maxChars - sb.length
        if (remaining <= 0) {
            wasTruncated = true
            return false
        }
        if (chunk.length <= remaining) {
            sb.append(chunk)
        } else {
            sb.append(chunk, 0, remaining)
            wasTruncated = true
        }
        dirty = true
        return true
    }

    /** Returns a snapshot only if new characters arrived since the last snapshot. */
    fun snapshotIfDirty(): String? {
        if (!dirty) return null
        dirty = false
        return sb.toString()
    }

    fun buildFinalAndClear(): String {
        val out = sb.toString()
        sb.setLength(0)
        // Release backing array if it grew large during a long reply.
        if (sb.capacity() > 1024) {
            sb.trimToSize()
        }
        dirty = false
        wasTruncated = false
        return out
    }
}
