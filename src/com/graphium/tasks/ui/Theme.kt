package com.graphium.tasks.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.graphium.tasks.R
import com.graphium.tasks.data.FontChoice
import com.graphium.tasks.data.Settings
import com.graphium.tasks.data.ThemeMode

val LocalSettings = staticCompositionLocalOf { Settings() }

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF06263A),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF153448),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = Color(0xFFA7F3D0),
    onTertiary = Color(0xFF064E3B),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = Color(0xFFD1FAE5),
    background = Color(0xFF060B14),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF0B1220),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF162436),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF04080F),
    surfaceContainerLow = Color(0xFF0B1220),
    surfaceContainer = Color(0xFF101B2D),
    surfaceContainerHigh = Color(0xFF162438),
    surfaceContainerHighest = Color(0xFF1E3048),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E2E45),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF006494),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCBE6FF),
    onPrimaryContainer = Color(0xFF001E30),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFF0D9488),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCCFBF1),
    onTertiaryContainer = Color(0xFF134E4A),
    background = Color(0xFFF3F4F8),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFEEF2F7),
    surfaceContainerHigh = Color(0xFFE5ECF4),
    surfaceContainerHighest = Color(0xFFDCE5F0),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private fun ColorScheme.withAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF1E1E1E),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF080808),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF181818),
    surfaceContainerHighest = Color(0xFF222222),
    surfaceVariant = Color(0xFF1D1D1D),
)

private fun ColorScheme.withAccent(accent: Color, dark: Boolean): ColorScheme {
    val container = lerp(accent, background, if (dark) 0.68f else 0.8f)
    val onContainer = lerp(accent, if (dark) Color.White else Color.Black, if (dark) 0.75f else 0.6f)
    return copy(
        primary = accent,
        onPrimary = if (dark) Color(0xFF0B1220) else Color.White,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = accent,
        onSecondary = if (dark) Color(0xFF0B1220) else Color.White,
        secondaryContainer = lerp(container, background, 0.3f),
        onSecondaryContainer = onContainer,
    )
}

@OptIn(ExperimentalTextApi::class)
private fun gflex(weight: FontWeight) = Font(
    resId = R.font.gflex_variable,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.Setting("ROND", 100f)),
)

private val GraphiumRoundedFont = FontFamily(
    gflex(FontWeight.Light), gflex(FontWeight.Normal), gflex(FontWeight.Medium),
    gflex(FontWeight.SemiBold), gflex(FontWeight.Bold), gflex(FontWeight.ExtraBold),
)

private fun typography(family: FontFamily, scale: Float): Typography {
    fun style(size: Int, line: Int, weight: FontWeight) = TextStyle(
        fontFamily = family, fontWeight = weight, fontSize = (size * scale).sp, lineHeight = (line * scale).sp,
    )
    return Typography(
        displayLarge = style(48, 52, FontWeight.Bold),
        displayMedium = style(36, 42, FontWeight.Bold),
        displaySmall = style(28, 34, FontWeight.SemiBold),
        headlineLarge = style(30, 36, FontWeight.Bold),
        headlineMedium = style(24, 30, FontWeight.SemiBold),
        headlineSmall = style(20, 26, FontWeight.SemiBold),
        titleLarge = style(19, 24, FontWeight.SemiBold),
        titleMedium = style(16, 22, FontWeight.Medium),
        titleSmall = style(14, 18, FontWeight.Medium),
        bodyLarge = style(15, 22, FontWeight.Normal),
        bodyMedium = style(14, 20, FontWeight.Normal),
        bodySmall = style(12, 16, FontWeight.Normal),
        labelLarge = style(14, 18, FontWeight.SemiBold),
        labelMedium = style(12, 16, FontWeight.Medium),
        labelSmall = style(11, 14, FontWeight.Medium),
    )
}

@Composable
fun GraphiumTasksTheme(settings: Settings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    var scheme = if (settings.dynamicColor) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        val accent = Color(if (dark) settings.accent.dark else settings.accent.light)
        (if (dark) DarkScheme else LightScheme).withAccent(accent, dark)
    }
    if (settings.theme == ThemeMode.AMOLED) scheme = scheme.withAmoledBlack()

    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    val family = when (settings.font) {
        FontChoice.GRAPHIUM -> GraphiumRoundedFont
        FontChoice.SYSTEM -> FontFamily.Default
        FontChoice.MONO -> FontFamily.Monospace
        FontChoice.SERIF -> FontFamily.Serif
    }
    val c = settings.corners.scale
    CompositionLocalProvider(LocalSettings provides settings) {
        MaterialTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = typography(family, settings.textSize.scale),
            shapes = Shapes(
                extraSmall = RoundedCornerShape((8 * c).dp),
                small = RoundedCornerShape((14 * c).dp),
                medium = RoundedCornerShape((22 * c).dp),
                large = RoundedCornerShape((28 * c).dp),
                extraLarge = RoundedCornerShape((36 * c).dp),
            ),
            content = content,
        )
    }
}

@Composable
fun segmentedShape(index: Int, count: Int): RoundedCornerShape {
    val c = LocalSettings.current.corners.scale
    val outer = (24 * c).dp
    val inner = (6 * c).dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(outer, outer, inner, inner)
        index == count - 1 -> RoundedCornerShape(inner, inner, outer, outer)
        else -> RoundedCornerShape(inner)
    }
}
