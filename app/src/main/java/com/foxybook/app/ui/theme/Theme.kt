package com.foxybook.app.ui.theme

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = FoxPrimary,
    onPrimary = FoxOnPrimary,
    primaryContainer = FoxPrimaryContainer,
    onPrimaryContainer = FoxOnPrimaryContainer,
    secondary = FoxSecondary,
    onSecondary = FoxOnSecondary,
    secondaryContainer = FoxSecondaryContainer,
    onSecondaryContainer = FoxOnSecondaryContainer,
    tertiary = FoxTertiary,
    onTertiary = FoxOnTertiary,
    tertiaryContainer = FoxTertiaryContainer,
    onTertiaryContainer = FoxOnTertiaryContainer,
    background = FoxBackground,
    onBackground = FoxOnBackground,
    surface = FoxSurface,
    onSurface = FoxOnSurface,
    surfaceVariant = FoxSurfaceVariant,
    onSurfaceVariant = FoxOnSurfaceVariant,
    outline = FoxOutline,
    outlineVariant = FoxOutlineVariant,
)

private val DarkColorScheme = darkColorScheme(
    primary = FoxPrimaryDark,
    onPrimary = FoxOnPrimaryDark,
    primaryContainer = FoxPrimaryContainerDark,
    onPrimaryContainer = FoxOnPrimaryContainerDark,
    secondary = FoxSecondaryDark,
    onSecondary = FoxOnSecondaryDark,
    secondaryContainer = FoxSecondaryContainerDark,
    onSecondaryContainer = FoxOnSecondaryContainerDark,
    tertiary = FoxTertiaryDark,
    onTertiary = FoxOnTertiaryDark,
    tertiaryContainer = FoxTertiaryContainerDark,
    onTertiaryContainer = FoxOnTertiaryContainerDark,
    background = FoxBackgroundDark,
    onBackground = FoxOnBackgroundDark,
    surface = FoxSurfaceDark,
    onSurface = FoxOnSurfaceDark,
    surfaceVariant = FoxSurfaceVariantDark,
    onSurfaceVariant = FoxOnSurfaceVariantDark,
    outline = FoxOutlineDark,
    outlineVariant = FoxOutlineVariantDark,
)

private val AmoledColorScheme = darkColorScheme(
    primary = FoxPrimaryDark,
    onPrimary = FoxOnPrimaryDark,
    primaryContainer = FoxPrimaryContainerDark,
    onPrimaryContainer = FoxOnPrimaryContainerDark,
    secondary = FoxSecondaryDark,
    onSecondary = FoxOnSecondaryDark,
    secondaryContainer = FoxSecondaryContainerDark,
    onSecondaryContainer = FoxOnSecondaryContainerDark,
    tertiary = FoxTertiaryDark,
    onTertiary = FoxOnTertiaryDark,
    tertiaryContainer = FoxTertiaryContainerDark,
    onTertiaryContainer = FoxOnTertiaryContainerDark,
    background = FoxBackgroundAmoled,
    onBackground = FoxOnBackgroundAmoled,
    surface = FoxSurfaceAmoled,
    onSurface = FoxOnSurfaceAmoled,
    surfaceVariant = FoxSurfaceVariantAmoled,
    onSurfaceVariant = FoxOnSurfaceVariantAmoled,
    outline = FoxOutlineAmoled,
    outlineVariant = FoxOutlineVariantAmoled,
)

@Immutable
data class FoxyExtendedColors(
    val isDark: Boolean,
    val cardBackground: Color,
    val cardBorder: Color,
    val chipBackground: Color,
    val chipBorder: Color,
    val heroGradientStart: Color,
    val heroGradientMid: Color,
    val heroGradientEnd: Color,
    val bannerGradientStart: Color,
    val bannerGradientEnd: Color,
    val navBarBackground: Color,
    val navBarDivider: Color,
    val accentSoft: Color
)

private val LightExtendedColors = FoxyExtendedColors(
    isDark = false,
    cardBackground = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE7DFD6),
    chipBackground = Color(0xFFF3ECE4),
    chipBorder = Color(0xFFE2D7CC),
    heroGradientStart = Color(0xFFFFF1E6),
    heroGradientMid = Color(0xFFFCE6D5),
    heroGradientEnd = Color(0xFFF7D9C4),
    bannerGradientStart = Color(0xFFFFF0E4),
    bannerGradientEnd = Color(0xFFFBE0C9),
    navBarBackground = Color(0xFFFFFFFF),
    navBarDivider = Color(0xFFE7DFD6),
    accentSoft = Color(0x1FE06D22)
)

private val DarkExtendedColors = FoxyExtendedColors(
    isDark = true,
    cardBackground = Color(0xFF1A1A1F),
    cardBorder = Color(0xFF2B2B32),
    chipBackground = Color(0xFF1E1E24),
    chipBorder = Color(0xFF32323A),
    heroGradientStart = Color(0xFF231B18),
    heroGradientMid = Color(0xFF1C1F2B),
    heroGradientEnd = Color(0xFF181A22),
    bannerGradientStart = Color(0xFF1B1A1F),
    bannerGradientEnd = Color(0xFF2D1E14),
    navBarBackground = Color(0xFF141417),
    navBarDivider = Color(0xFF26262C),
    accentSoft = Color(0x24FF9F5A)
)

private val AmoledExtendedColors = FoxyExtendedColors(
    isDark = true,
    cardBackground = Color(0xFF111114),
    cardBorder = Color(0xFF25252B),
    chipBackground = Color(0xFF141418),
    chipBorder = Color(0xFF2C2C33),
    heroGradientStart = Color(0xFF1C1512),
    heroGradientMid = Color(0xFF141722),
    heroGradientEnd = Color(0xFF101118),
    bannerGradientStart = Color(0xFF121215),
    bannerGradientEnd = Color(0xFF261810),
    navBarBackground = Color(0xFF000000),
    navBarDivider = Color(0xFF202025),
    accentSoft = Color(0x26FF9F5A)
)

val LocalFoxyColors = staticCompositionLocalOf { DarkExtendedColors }

object FoxyTheme {
    val colors: FoxyExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalFoxyColors.current
}

private val AppTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = (-0.25).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp),
)

@Composable
fun FoxyBookAppTheme(
    themeMode: String = "system",
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (themeMode) {
        "light" -> false
        "dark", "amoled" -> true
        else -> systemDark
    }

    val colorScheme = when (themeMode) {
        "amoled" -> AmoledColorScheme
        "dark" -> DarkColorScheme
        "light" -> LightColorScheme
        else -> if (systemDark) DarkColorScheme else LightColorScheme
    }

    val extendedColors = when (themeMode) {
        "amoled" -> AmoledExtendedColors
        "dark" -> DarkExtendedColors
        "light" -> LightExtendedColors
        else -> if (systemDark) DarkExtendedColors else LightExtendedColors
    }

    val view = LocalView.current
    // Sync status bar icon appearance with the app theme
    LaunchedEffect(useDarkTheme) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !useDarkTheme
    }

    // Theme switch animation — only on actual theme change, not initial composition
    val overlayAlpha = remember { Animatable(0f) }
    var previousDarkTheme by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(useDarkTheme) {
        if (previousDarkTheme != null && previousDarkTheme != useDarkTheme) {
            overlayAlpha.snapTo(0.6f)
            overlayAlpha.animateTo(0f, animationSpec = tween(350))
        }
        previousDarkTheme = useDarkTheme
    }

    CompositionLocalProvider(LocalFoxyColors provides extendedColors) {
        Box(modifier = Modifier.fillMaxSize()) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = AppTypography,
                content = content,
            )
            if (overlayAlpha.value > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (useDarkTheme) Color.Black.copy(alpha = overlayAlpha.value * 0.7f)
                            else Color.White.copy(alpha = overlayAlpha.value * 0.7f)
                        )
                )
            }
        }
    }
}
