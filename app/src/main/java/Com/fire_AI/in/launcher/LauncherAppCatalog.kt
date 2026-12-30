package Com.fire_AI.`in`.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import androidx.compose.runtime.Immutable

@Immutable
data class LauncherAppEntry(
    val packageName: String,
    val label: String,
    val isLeanback: Boolean,
)

/**
 * Zero-network app catalog for TV & phone QA compatibility:
 * Queries `CATEGORY_LEANBACK_LAUNCHER` first, falling back to `ACTION_MAIN` + `CATEGORY_LAUNCHER`
 * (excluding this app's own package) when empty.
 */
object LauncherAppCatalog {

    fun queryInstalledApps(context: Context): List<LauncherAppEntry> {
        val pm = context.packageManager
        val selfPkg = context.packageName

        val leanbackIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val leanbackResolved = queryIntentActivitiesCompat(pm, leanbackIntent)

        val entries = LinkedHashMap<String, LauncherAppEntry>()
        for (ri in leanbackResolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == selfPkg || entries.containsKey(pkg)) continue
            val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            entries[pkg] = LauncherAppEntry(packageName = pkg, label = label, isLeanback = true)
        }

        // Phone QA fallback: if no Leanback apps are present, query standard LAUNCHER apps.
        if (entries.isEmpty()) {
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val fallbackResolved = queryIntentActivitiesCompat(pm, launcherIntent)
            for (ri in fallbackResolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == selfPkg || entries.containsKey(pkg)) continue
                val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                entries[pkg] = LauncherAppEntry(packageName = pkg, label = label, isLeanback = false)
            }
        }

        return entries.values.sortedBy { it.label.lowercase() }
    }

    /**
     * Resolves a launch Intent for [packageName], preferring Leanback and guarding with `resolveActivity`.
     */
    fun resolveLaunchIntent(context: Context, packageName: String): Intent? {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (intent.resolveActivity(pm) != null) intent else null
    }

    @Suppress("DEPRECATION")
    private fun queryIntentActivitiesCompat(pm: PackageManager, intent: Intent): List<ResolveInfo> =
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
}
