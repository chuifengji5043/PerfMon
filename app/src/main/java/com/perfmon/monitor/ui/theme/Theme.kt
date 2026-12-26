package com.perfmon.monitor.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.perfmon.monitor.data.ThemeMode

data class PerfColors(
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceMuted: Color,
    val tile: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val primary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val cpu: Color,
    val memory: Color,
    val storage: Color,
    val download: Color,
    val upload: Color,
    val battery: Color,
    val device: Color,
    val chartGrid: Color,
    val chartAxis: Color,
)

private val DarkPerfColors = PerfColors(
    isDark = true,
    backgroundTop = Color(0xFF0B1320),
    backgroundBottom = Color(0xFF070B12),
    glowPrimary = Color(0xFF1A5A7D),
    glowSecondary = Color(0xFF412E75),
    surface = Color(0xFF111C2A),
    surfaceElevated = Color(0xFF172536),
    surfaceMuted = Color(0xFF0D1724),
    tile = Color(0xFF0F1B29),
    border = Color(0xFF213349),
    borderStrong = Color(0xFF30475F),
    textPrimary = Color(0xFFF0F6FC),
    textSecondary = Color(0xFFA3B7CD),
    textTertiary = Color(0xFF758BA5),
    primary = Color(0xFF62C8FF),
    success = Color(0xFF49DEA7),
    warning = Color(0xFFFFC45C),
    danger = Color(0xFFFF7279),
    cpu = Color(0xFF5BCBFF),
    memory = Color(0xFFAD9BFF),
    storage = Color(0xFFFFC45C),
    download = Color(0xFF38DBAE),
    upload = Color(0xFFFF9270),
    battery = Color(0xFFA7E05C),
    device = Color(0xFF9DB6D0),
    chartGrid = Color(0xFF24364A),
    chartAxis = Color(0xFF8298B0),
)

private val LightPerfColors = PerfColors(
    isDark = false,
    backgroundTop = Color(0xFFF5F9FD),
    backgroundBottom = Color(0xFFEAF1F8),
    glowPrimary = Color(0xFFB8E2FA),
    glowSecondary = Color(0xFFDCD1FF),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFEEF4FA),
    tile = Color(0xFFF5F9FD),
    border = Color(0xFFDCE7F1),
    borderStrong = Color(0xFFC4D6E7),
    textPrimary = Color(0xFF102135),
    textSecondary = Color(0xFF51667E),
    textTertiary = Color(0xFF7A8DA2),
    primary = Color(0xFF087EBE),
    success = Color(0xFF087E5B),
    warning = Color(0xFFA86308),
    danger = Color(0xFFC33442),
    cpu = Color(0xFF087CB7),
    memory = Color(0xFF624AD7),
    storage = Color(0xFFA4640A),
    download = Color(0xFF087F63),
    upload = Color(0xFFC64F24),
    battery = Color(0xFF4D810F),
    device = Color(0xFF4E6884),
    chartGrid = Color(0xFFE1EAF3),
    chartAxis = Color(0xFF657B94),
)

val LocalPerfColors = staticCompositionLocalOf { DarkPerfColors }

private val PerfShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

private val BaseTypography = Typography()

private val PerfTypography = BaseTypography.copy(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 52.sp,
        lineHeight = 56.sp,
        letterSpacing = (-1.5).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 42.sp,
        lineHeight = 46.sp,
        letterSpacing = (-1).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 25.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.25).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.1.sp,
    ),
)

private fun colorScheme(perf: PerfColors) = if (perf.isDark) {
    darkColorScheme(
        primary = perf.primary,
        onPrimary = Color(0xFF042030),
        primaryContainer = Color(0xFF133A52),
        onPrimaryContainer = Color(0xFFC8EDFF),
        secondary = perf.memory,
        onSecondary = Color(0xFF160D46),
        tertiary = perf.download,
        background = perf.backgroundTop,
        onBackground = perf.textPrimary,
        surface = perf.surface,
        onSurface = perf.textPrimary,
        surfaceVariant = perf.surfaceMuted,
        onSurfaceVariant = perf.textSecondary,
        outline = perf.borderStrong,
        outlineVariant = perf.border,
        error = perf.danger,
        onError = Color(0xFF35070B),
    )
} else {
    lightColorScheme(
        primary = perf.primary,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFCDEBFD),
        onPrimaryContainer = Color(0xFF052D45),
        secondary = perf.memory,
        onSecondary = Color.White,
        tertiary = perf.download,
        background = perf.backgroundTop,
        onBackground = perf.textPrimary,
        surface = perf.surface,
        onSurface = perf.textPrimary,
        surfaceVariant = perf.surfaceMuted,
        onSurfaceVariant = perf.textSecondary,
        outline = perf.borderStrong,
        outlineVariant = perf.border,
        error = perf.danger,
        onError = Color.White,
    )
}.copy(
    surfaceContainerLowest = perf.surfaceMuted,
    surfaceContainerLow = perf.surface,
    surfaceContainer = perf.surface,
    surfaceContainerHigh = perf.surfaceElevated,
    surfaceContainerHighest = perf.surfaceElevated,
    inverseSurface = perf.textPrimary,
    inverseOnSurface = perf.surface,
    surfaceTint = Color.Transparent,
)

@Composable
fun PerfMonTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val perfColors = if (darkTheme) DarkPerfColors else LightPerfColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    CompositionLocalProvider(LocalPerfColors provides perfColors) {
        MaterialTheme(
            colorScheme = colorScheme(perfColors),
            typography = PerfTypography,
            shapes = PerfShapes,
            content = content,
        )
    }
}
