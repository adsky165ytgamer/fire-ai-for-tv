package Com.fire_AI.`in`.launcher

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.fireai.core.model.AgentAction
import com.fireai.core.model.PaneTarget
import com.fireai.core.model.ScrollDirection
import com.fireai.core.model.ToolResult

/**
 * Capability-checked, allowlisted executor for [AgentAction]s.
 * - Never retains an Activity reference; uses `applicationContext` for PackageManager/startActivity.
 * - Guards all system/TV intents with `resolveActivity`.
 * - `close_app` only performs best-effort return-to-home / overlay dismissal (never claims force-kill).
 */
class LauncherToolExecutor(
    context: Context,
    private val installedAppsProvider: () -> List<LauncherAppEntry>,
    private val onScroll: (ScrollDirection, Int) -> Unit,
    private val onFocusPane: (PaneTarget) -> Unit,
    private val onDismissOverlay: () -> Unit,
    private val onToggleInternalSetting: (setting: String, enabled: Boolean?) -> Boolean,
    private val isScreenCaptureOptIn: () -> Boolean,
    private val onCaptureDownscaledPreview: (reason: String?) -> Boolean,
) {
    private val appContext = context.applicationContext

    fun execute(action: AgentAction): ToolResult = when (action) {
        is AgentAction.OpenApp -> executeOpenApp(action)
        is AgentAction.CloseApp -> executeCloseApp(action)
        is AgentAction.Scroll -> {
            onScroll(action.direction, action.steps)
            ToolResult.Success("Scrolled ${action.direction.name.lowercase()}.", action)
        }
        is AgentAction.OpenSettings -> executeOpenSettings(action)
        is AgentAction.ToggleSetting -> executeToggleSetting(action)
        is AgentAction.CaptureScreen -> executeCaptureScreen(action)
        is AgentAction.FocusPane -> {
            onFocusPane(action.pane)
            ToolResult.Success("Focused ${action.pane.name.lowercase()} pane.", action)
        }
    }

    private fun executeOpenApp(action: AgentAction.OpenApp): ToolResult {
        val apps = installedAppsProvider()
        val pkgName = action.packageName
        val appName = action.appName
        val match = apps.firstOrNull { entry ->
            (!pkgName.isNullOrBlank() && entry.packageName.equals(pkgName, ignoreCase = true)) ||
                (!appName.isNullOrBlank() && entry.label.equals(appName, ignoreCase = true))
        } ?: apps.firstOrNull { entry ->
            !appName.isNullOrBlank() && entry.label.contains(appName, ignoreCase = true)
        } ?: return ToolResult.Error("App not found in installed allowlist.", action)

        val intent = LauncherAppCatalog.resolveLaunchIntent(appContext, match.packageName)
            ?: return ToolResult.Error("${match.label} cannot be launched on this device.", action)

        return runCatching {
            appContext.startActivity(intent)
            ToolResult.Success("Opened ${match.label}.", action)
        }.getOrElse {
            ToolResult.Error("Unable to open ${match.label}.", action)
        }
    }

    private fun executeCloseApp(action: AgentAction.CloseApp): ToolResult {
        onDismissOverlay()
        val homeIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launchedHome = if (homeIntent.resolveActivity(appContext.packageManager) != null) {
            runCatching { appContext.startActivity(homeIntent); true }.getOrDefault(false)
        } else {
            false
        }
        val msg = if (launchedHome) {
            "Dismissed overlay and returned to Home (apps are not force-killed)."
        } else {
            "Dismissed sidekick overlay (apps are not force-killed)."
        }
        return ToolResult.Success(msg, action)
    }

    private fun executeOpenSettings(action: AgentAction.OpenSettings): ToolResult {
        val settingsAction = when (action.section?.lowercase()?.trim()) {
            "wifi", "network", "internet" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "audio" -> Settings.ACTION_SOUND_SETTINGS
            "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val pm = appContext.packageManager
        val intent = Intent(settingsAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val resolved = if (intent.resolveActivity(pm) != null) {
            intent
        } else {
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .takeIf { it.resolveActivity(pm) != null }
        } ?: return ToolResult.Error("Settings screen is unavailable on this device.", action)

        return runCatching {
            appContext.startActivity(resolved)
            ToolResult.Success("Opened settings.", action)
        }.getOrElse {
            ToolResult.Error("Could not open settings.", action)
        }
    }

    private fun executeToggleSetting(action: AgentAction.ToggleSetting): ToolResult {
        val key = action.setting.lowercase().trim()
        if (onToggleInternalSetting(key, action.enabled)) {
            return ToolResult.Success("Updated $key.", action)
        }
        // System toggles cannot be flipped silently on modern Android; fall back safely to Settings.
        val fallbackSection = when {
            "wifi" in key || "network" in key -> "wifi"
            "bluetooth" in key -> "bluetooth"
            "display" in key -> "display"
            "sound" in key || "audio" in key -> "sound"
            else -> null
        }
        val settingsResult = executeOpenSettings(AgentAction.OpenSettings(fallbackSection))
        return if (settingsResult is ToolResult.Success) {
            ToolResult.FallbackToSettings("System toggle '$key' requires Settings; opened Settings.", action)
        } else {
            ToolResult.Denied("System toggle '$key' is not supported directly.", action)
        }
    }

    private fun executeCaptureScreen(action: AgentAction.CaptureScreen): ToolResult {
        if (!isScreenCaptureOptIn()) {
            return ToolResult.Denied("Screen capture is opt-in. Enable it in Settings before capturing.", action)
        }
        val ok = onCaptureDownscaledPreview(action.reason)
        return if (ok) {
            ToolResult.Success("Captured downscaled launcher preview.", action)
        } else {
            ToolResult.Error("Screen capture is unavailable right now.", action)
        }
    }
}
