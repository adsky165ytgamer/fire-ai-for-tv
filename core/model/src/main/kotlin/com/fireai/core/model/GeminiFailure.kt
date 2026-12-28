package com.fireai.core.model

/**
 * Pure-JVM, reflection-free failures for streaming/network operations.
 * Mapped to localized or user-facing strings only at the UI boundary.
 */
sealed interface GeminiFailure {
    data object NoModel : GeminiFailure
    data object MissingKey : GeminiFailure
    data object InvalidKey : GeminiFailure
    data object Network : GeminiFailure
    data object Timeout : GeminiFailure
    data object Quota : GeminiFailure
    data object Server : GeminiFailure
    data class UnsupportedModel(val model: String) : GeminiFailure
    data object Malformed : GeminiFailure
    data object Empty : GeminiFailure
    data class Blocked(val reason: String) : GeminiFailure
    data class Other(val detail: String) : GeminiFailure
}

fun GeminiFailure.userMessage(): String = when (this) {
    GeminiFailure.NoModel -> "No model selected. Open Models and choose one."
    GeminiFailure.MissingKey -> "No API key is set. Open Settings and add your Gemini API key."
    GeminiFailure.InvalidKey -> "Gemini rejected the API key. Check the key in Settings, make sure it is enabled in Google AI Studio, then save it again."
    GeminiFailure.Network -> "Can't reach Gemini. Check the internet connection and try again."
    GeminiFailure.Timeout -> "The request timed out. Try again in a moment."
    GeminiFailure.Quota -> "Quota or rate limit reached for this API key. Wait a bit, or check your usage and billing in Google AI Studio. You can also pick a different model in Settings."
    GeminiFailure.Server -> "Gemini had a server problem. Try again shortly."
    is GeminiFailure.UnsupportedModel -> "The model \"$model\" isn't available for this key. Open Settings and choose another model."
    GeminiFailure.Malformed -> "Gemini sent a reply the app couldn't read."
    GeminiFailure.Empty -> "Gemini returned an empty reply. Try rephrasing your message."
    is GeminiFailure.Blocked -> "Gemini declined to answer ($reason). Try rephrasing your message."
    is GeminiFailure.Other -> if (detail.isBlank()) "Something went wrong. Try again." else "Request failed: $detail"
}
