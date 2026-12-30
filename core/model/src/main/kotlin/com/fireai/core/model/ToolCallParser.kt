package com.fireai.core.model

import java.util.concurrent.atomic.AtomicLong

/**
 * Strict-yet-fault-tolerant JSON tool call parser with zero reflection.
 * Extracts allowlisted JSON tool objects (raw or inside ```json fences) and
 * falls back safely to plain chat text if JSON is malformed or unknown.
 */
object ToolCallParser {
    private val ids = AtomicLong(1L)
    private val fenceRegex = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```", RegexOption.IGNORE_CASE)

    fun parse(rawText: String): ParsedAssistantTurn {
        if (rawText.isBlank()) return ParsedAssistantTurn("", emptyList())

        val proposals = ArrayList<PendingActionProposal>(2)
        var cleaned = rawText

        // 1. Check fenced ```json { ... } ``` blocks first.
        for (match in fenceRegex.findAll(rawText)) {
            val json = match.groupValues[1]
            val action = parseJsonObject(json)
            if (action != null) {
                proposals += toProposal(action)
                cleaned = cleaned.replace(match.value, "").trim()
            }
        }

        // 2. If no fenced tool matched, check if the whole reply or a trailing {...} is a tool call.
        if (proposals.isEmpty()) {
            val trimmed = rawText.trim()
            val candidate = if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                trimmed
            } else {
                extractTopLevelObject(trimmed)
            }
            if (candidate != null) {
                val action = parseJsonObject(candidate)
                if (action != null) {
                    proposals += toProposal(action)
                    cleaned = cleaned.replace(candidate, "").trim()
                }
            }
        }

        val finalDisplay = if (cleaned.isNotBlank()) {
            cleaned
        } else if (proposals.isNotEmpty()) {
            proposals.joinToString("\n") { it.summary }
        } else {
            rawText.trim()
        }

        return ParsedAssistantTurn(displayText = finalDisplay, actions = proposals)
    }

    private fun extractTopLevelObject(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
        }
        return null
    }

    private fun parseJsonObject(json: String): AgentAction? {
        val fields = parseFlatJsonMap(json) ?: return null
        val toolName = (fields["tool"] ?: fields["action"] ?: fields["name"])?.lowercase()?.trim() ?: return null
        return when (toolName) {
            "open_app" -> {
                val pkg = fields["package"] ?: fields["package_name"] ?: fields["packageName"]
                val app = fields["app"] ?: fields["app_name"] ?: fields["appName"] ?: fields["name"]?.takeIf { fields.containsKey("tool") || fields.containsKey("action") }
                if (pkg.isNullOrBlank() && app.isNullOrBlank()) null else AgentAction.OpenApp(pkg?.takeIf { it.isNotBlank() }, app?.takeIf { it.isNotBlank() })
            }
            "close_app" -> {
                val pkg = fields["package"] ?: fields["package_name"] ?: fields["packageName"]
                AgentAction.CloseApp(pkg?.takeIf { it.isNotBlank() })
            }
            "scroll" -> {
                val dir = when (fields["direction"]?.lowercase()?.trim()) {
                    "up" -> ScrollDirection.UP
                    "down" -> ScrollDirection.DOWN
                    "left" -> ScrollDirection.LEFT
                    "right" -> ScrollDirection.RIGHT
                    else -> return null
                }
                val steps = fields["steps"]?.toIntOrNull()?.coerceIn(1, 5) ?: 1
                AgentAction.Scroll(dir, steps)
            }
            "open_settings" -> {
                val section = fields["section"] ?: fields["target"]
                AgentAction.OpenSettings(section?.takeIf { it.isNotBlank() })
            }
            "toggle_setting" -> {
                val setting = fields["setting"] ?: fields["name"]?.takeIf { fields.containsKey("tool") || fields.containsKey("action") } ?: return null
                val enabled = when (fields["enabled"]?.lowercase()?.trim()) {
                    "true", "1", "on" -> true
                    "false", "0", "off" -> false
                    else -> null
                }
                AgentAction.ToggleSetting(setting.trim(), enabled)
            }
            "capture_screen" -> {
                val reason = fields["reason"]
                AgentAction.CaptureScreen(reason?.takeIf { it.isNotBlank() })
            }
            "focus_pane" -> {
                val pane = when (fields["pane"]?.lowercase()?.trim()) {
                    "launcher", "apps", "grid" -> PaneTarget.LAUNCHER
                    "sidekick", "chat", "ai" -> PaneTarget.SIDEKICK
                    "input", "prompt", "composer" -> PaneTarget.INPUT
                    else -> return null
                }
                AgentAction.FocusPane(pane)
            }
            else -> null
        }
    }

    /** Minimal, fault-tolerant flat/nested-safe JSON string/boolean/number reader. */
    private fun parseFlatJsonMap(json: String): Map<String, String>? {
        val s = json.trim()
        if (!s.startsWith("{") || !s.endsWith("}")) return null
        val out = LinkedHashMap<String, String>()
        var i = 1
        val end = s.length - 1

        fun skipWs() {
            while (i < end && s[i].isWhitespace()) i++
        }

        fun readString(): String? {
            if (i >= end || s[i] != '"') return null
            i++
            val sb = StringBuilder()
            while (i < end) {
                val c = s[i++]
                if (c == '\\' && i < end) {
                    val esc = s[i++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'r' -> sb.append('\r')
                        else -> sb.append(esc)
                    }
                } else if (c == '"') {
                    return sb.toString()
                } else {
                    sb.append(c)
                }
            }
            return null
        }

        fun readPrimitiveOrSkip(): String? {
            skipWs()
            if (i >= end) return null
            return when (s[i]) {
                '"' -> readString()
                '{', '[' -> {
                    val open = s[i]
                    val close = if (open == '{') '}' else ']'
                    var depth = 0
                    var inStr = false
                    var esc = false
                    val start = i
                    while (i < end) {
                        val c = s[i++]
                        if (esc) { esc = false; continue }
                        if (c == '\\' && inStr) { esc = true; continue }
                        if (c == '"') { inStr = !inStr; continue }
                        if (!inStr) {
                            if (c == open) depth++
                            else if (c == close) {
                                depth--
                                if (depth == 0) break
                            }
                        }
                    }
                    s.substring(start, i)
                }
                else -> {
                    val start = i
                    while (i < end && s[i] != ',' && !s[i].isWhitespace()) i++
                    s.substring(start, i)
                }
            }
        }

        while (i < end) {
            skipWs()
            if (i >= end) break
            if (s[i] == ',') { i++; continue }
            val key = readString() ?: return null
            skipWs()
            if (i >= end || s[i] != ':') return null
            i++
            val value = readPrimitiveOrSkip() ?: return null
            out[key] = value
        }
        return out
    }

    private fun toProposal(action: AgentAction): PendingActionProposal {
        val summary = when (action) {
            is AgentAction.OpenApp -> "Open ${action.appName ?: action.packageName ?: "app"}"
            is AgentAction.CloseApp -> "Return home / dismiss overlay"
            is AgentAction.Scroll -> "Scroll ${action.direction.name.lowercase()}"
            is AgentAction.OpenSettings -> "Open ${action.section ?: "system"} settings"
            is AgentAction.ToggleSetting -> "Toggle ${action.setting}"
            is AgentAction.CaptureScreen -> "Capture downscaled screen preview"
            is AgentAction.FocusPane -> "Focus ${action.pane.name.lowercase()} pane"
        }
        return PendingActionProposal(
            id = ids.getAndIncrement(),
            action = action,
            summary = summary,
            requiresConfirmation = action.isSideEffecting,
        )
    }
}
