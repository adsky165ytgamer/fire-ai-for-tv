package Com.fire_AI.`in`.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/**
 * Pure Compose for TV (`androidx.tv:tv-material:1.1.0`) theme.
 * Zero mobile `androidx.compose.material3` imports.
 */
private val NightSlateTv = darkColorScheme(
    primary = Color(0xFF9FCAFF),
    onPrimary = Color(0xFF00315B),
    primaryContainer = Color(0xFF1B4A7A),
    onPrimaryContainer = Color(0xFFD3E4FF),
    secondary = Color(0xFFBBC7DB),
    onSecondary = Color(0xFF253140),
    secondaryContainer = Color(0xFF3B4858),
    onSecondaryContainer = Color(0xFFD7E3F7),
    tertiary = Color(0xFFD9BAF5),
    onTertiary = Color(0xFF3C2455),
    tertiaryContainer = Color(0xFF543B6D),
    onTertiaryContainer = Color(0xFFF1DBFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1419),
    onBackground = Color(0xFFE0E2E8),
    surface = Color(0xFF0F1419),
    onSurface = Color(0xFFE0E2E8),
    surfaceVariant = Color(0xFF262A31),
    onSurfaceVariant = Color(0xFFC2C7CF),
    border = Color(0xFF42474E),
    borderVariant = Color(0xFF2F353D),
)

private fun typographyFor(isTv: Boolean): Typography {
    val base = Typography()
    if (!isTv) return base
    return base.copy(
        bodyLarge = base.bodyLarge.copy(fontSize = 20.sp, lineHeight = 28.sp),
        bodyMedium = base.bodyMedium.copy(fontSize = 17.sp, lineHeight = 24.sp),
        labelLarge = base.labelLarge.copy(fontSize = 17.sp, lineHeight = 22.sp),
        labelMedium = base.labelMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
    )
}

@Composable
fun FireAiTheme(isTv: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NightSlateTv,
        typography = typographyFor(isTv),
        content = content,
    )
}
