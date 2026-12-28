package com.fireai.core.network

import com.fireai.core.model.TranscriptLimits
import java.io.IOException
import okio.BufferedSource

/**
 * Thrown when an SSE peer sends a line exceeding [TranscriptLimits.MAX_SSE_LINE_BYTES].
 * Prevents unbounded String allocation on low-RAM Android TV devices.
 */
class SseFrameTooLargeException(message: String) : IOException(message)

/**
 * Bounded UTF-8 line reader over an OkHttp/Okio [BufferedSource].
 * Unlike `source.readUtf8Line()`, enforces a strict byte limit BEFORE allocating a String.
 */
object SseLineReader {

    /**
     * Reads the next `\n` or `\r\n` terminated line, returning `null` at EOF.
     * Throws [SseFrameTooLargeException] if the line exceeds [maxLineBytes].
     */
    fun readLineBounded(
        source: BufferedSource,
        maxLineBytes: Int = TranscriptLimits.MAX_SSE_LINE_BYTES,
    ): String? {
        val newlineIndex = source.indexOf('\n'.code.toByte(), 0L, maxLineBytes.toLong() + 1L)
        if (newlineIndex == -1L) {
            // Check whether EOF was reached cleanly before maxLineBytes.
            val hasMore = source.request(maxLineBytes.toLong() + 1L)
            if (hasMore) {
                throw SseFrameTooLargeException("SSE line exceeded $maxLineBytes bytes")
            }
            val remaining = source.buffer.size
            if (remaining == 0L) return null
            if (remaining > maxLineBytes.toLong()) {
                throw SseFrameTooLargeException("SSE final line exceeded $maxLineBytes bytes")
            }
            val line = source.readUtf8(remaining)
            return line.removeSuffix("\r")
        }
        if (newlineIndex > maxLineBytes.toLong()) {
            throw SseFrameTooLargeException("SSE line exceeded $maxLineBytes bytes")
        }
        val line = source.readUtf8(newlineIndex)
        source.skip(1L) // consume '\n'
        return line.removeSuffix("\r")
    }
}
