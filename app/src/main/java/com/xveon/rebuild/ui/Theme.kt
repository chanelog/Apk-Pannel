package com.xveon.rebuild.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

enum class AppTheme(val label: String) {
    SYSTEM("Bawaan HP"), DARK("Gelap"), LIGHT("Terang"), SOFT_NIGHT("Malam Lembut"), PAPER("Krem Kertas")
}

fun schemeFor(t: AppTheme): ColorScheme = when (t) {
    AppTheme.SYSTEM -> schemeFor(AppTheme.DARK)
    AppTheme.DARK -> darkColorScheme(
        primary = Color(0xFF4FD1C5), onPrimary = Color(0xFF00201D),
        background = Color(0xFF0E1116), onBackground = Color(0xFFE6EDF3),
        surface = Color(0xFF161B22), onSurface = Color(0xFFE6EDF3),
        surfaceVariant = Color(0xFF222A33), onSurfaceVariant = Color(0xFF9AA7B4),
        outline = Color(0xFF39424D), error = Color(0xFFFF6B6B),
        secondaryContainer = Color(0xFF1F3A38), onSecondaryContainer = Color(0xFFBFF2EC)
    )
    AppTheme.LIGHT -> lightColorScheme(
        primary = Color(0xFF00796B), onPrimary = Color.White,
        background = Color(0xFFF6F8FA), onBackground = Color(0xFF14202B),
        surface = Color.White, onSurface = Color(0xFF14202B),
        surfaceVariant = Color(0xFFE7ECF1), onSurfaceVariant = Color(0xFF52606D),
        outline = Color(0xFFC3CCD5), error = Color(0xFFC62828),
        secondaryContainer = Color(0xFFCDEBE6), onSecondaryContainer = Color(0xFF00322C)
    )
    AppTheme.SOFT_NIGHT -> darkColorScheme(
        primary = Color(0xFF9DB4E8), onPrimary = Color(0xFF14203E),
        background = Color(0xFF1A1E2B), onBackground = Color(0xFFD6DAE6),
        surface = Color(0xFF222736), onSurface = Color(0xFFD6DAE6),
        surfaceVariant = Color(0xFF2C3246), onSurfaceVariant = Color(0xFF9CA3BA),
        outline = Color(0xFF444C66), error = Color(0xFFE59A9A),
        secondaryContainer = Color(0xFF343C5A), onSecondaryContainer = Color(0xFFDCE4FA)
    )
    AppTheme.PAPER -> lightColorScheme(
        primary = Color(0xFF8A5A2B), onPrimary = Color(0xFFFFF8EB),
        background = Color(0xFFF4ECD8), onBackground = Color(0xFF3A3024),
        surface = Color(0xFFFBF5E6), onSurface = Color(0xFF3A3024),
        surfaceVariant = Color(0xFFE9DFC6), onSurfaceVariant = Color(0xFF6E6150),
        outline = Color(0xFFC9BA98), error = Color(0xFFA33B2B),
        secondaryContainer = Color(0xFFE6D3AE), onSecondaryContainer = Color(0xFF4A3516)
    )
}

@Composable
fun XveonTheme(theme0: AppTheme, content: @Composable () -> Unit) {
    val theme = if (theme0 == AppTheme.SYSTEM) { if (isSystemInDarkTheme()) AppTheme.DARK else AppTheme.LIGHT } else theme0
    val base = Typography()
    val typo = if (theme == AppTheme.PAPER) {
        fun s(t: TextStyle) = t.copy(fontFamily = FontFamily.Serif)
        Typography(
            displayLarge = s(base.displayLarge), headlineMedium = s(base.headlineMedium),
            headlineSmall = s(base.headlineSmall), titleLarge = s(base.titleLarge),
            titleMedium = s(base.titleMedium), bodyLarge = s(base.bodyLarge),
            bodyMedium = s(base.bodyMedium), labelLarge = s(base.labelLarge)
        )
    } else base
    MaterialTheme(colorScheme = schemeFor(theme), typography = typo, content = content)
}
