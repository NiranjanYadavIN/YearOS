package com.yearos.android.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LimeAccent = Color(0xFFC8F76B)
val SoftGreen = Color(0xFFDCE9CF)
val ForestGreen = Color(0xFF2D4F12)
val SuccessGreen = Color(0xFF2D6A2E)
val WarningAmber = Color(0xFF855600)

// Crystal Glass (Light Mode)
val LightPrimary = Color(0xFF2D4F12)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFC8F76B)
val LightOnPrimaryContainer = Color(0xFF171C16)
val LightSecondary = Color(0xFF4A6800)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFDCE9CF)
val LightOnSecondaryContainer = Color(0xFF171C16)
val LightBackground = Color(0xFFF5F7F2)
val LightOnBackground = Color(0xFF171C16)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF171C16)
val LightSurfaceContainerLow = Color(0xFFEDF1E8)
val LightSurfaceContainer = Color(0xFFDCE9CF)
val LightSurfaceContainerHigh = Color(0xFFD1DFC3)
val LightOnSurfaceVariant = Color(0xFF4C5549)
val LightOutline = Color(0xFF5D665A)
val LightOutlineVariant = Color(0xFFD6DED0)
val LightError = Color(0xFFBA1A1A)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFFDAD6)
val LightOnErrorContainer = Color(0xFF93000A)

// Obsidian Glass (Dark Mode)
val DarkPrimary = Color(0xFFC8F76B)
val DarkOnPrimary = Color(0xFF101210)
val DarkPrimaryContainer = Color(0xFF2C4312)
val DarkOnPrimaryContainer = Color(0xFFC8F76B)
val DarkSecondary = Color(0xFFA8D54E)
val DarkOnSecondary = Color(0xFF101210)
val DarkSecondaryContainer = Color(0xFF293227)
val DarkOnSecondaryContainer = Color(0xFFDCE9CF)
val DarkBackground = Color(0xFF101210)
val DarkOnBackground = Color(0xFFF4F5EF)
val DarkSurface = Color(0xFF1E211E)
val DarkOnSurface = Color(0xFFF4F5EF)
val DarkSurfaceContainerLow = Color(0xFF171A17)
val DarkSurfaceContainer = Color(0xFF282D27)
val DarkSurfaceContainerHigh = Color(0xFF333932)
val DarkOnSurfaceVariant = Color(0xFFA7AFA3)
val DarkOutline = Color(0xFF949C90)
val DarkOutlineVariant = Color(0xFF343B33)
val DarkError = Color(0xFFFFB4AB)
val DarkOnError = Color(0xFF690005)
val DarkErrorContainer = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

val YearOsLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainerLow,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
)

val YearOsDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainerLow,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
)

@Immutable
data class YearOsExtendedColors(
    val isDark: Boolean,
    val limeAccent: Color,
    val softGreen: Color,
    val forestGreen: Color,
    val success: Color,
    val warning: Color,
    val glassSurface: Color,
    val glassSurfaceFallback: Color,
    val glassBorder: Color,
    val primaryButtonLip: Color,
    val accentButtonLip: Color,
    val surfaceButtonLip: Color,
    val subtleCardBorder: Color,
    val pixelRest: Color,
    val pixelLevel1: Color,
    val pixelLevel2: Color,
    val pixelLevel3: Color,
)

val LightExtendedColors = YearOsExtendedColors(
    isDark = false,
    limeAccent = LimeAccent,
    softGreen = SoftGreen,
    forestGreen = ForestGreen,
    success = SuccessGreen,
    warning = WarningAmber,
    glassSurface = Color(0xD6FFFFFF),
    glassSurfaceFallback = Color(0xF2FFFFFF),
    glassBorder = Color(0xB8FFFFFF),
    primaryButtonLip = Color(0xFF1D350A),
    accentButtonLip = Color(0xFFA1CE45),
    surfaceButtonLip = Color(0xFFDCE3D5),
    subtleCardBorder = Color(0xFFE7EDE1),
    pixelRest = LightSurfaceContainerLow,
    pixelLevel1 = LightSurfaceContainer,
    pixelLevel2 = LightPrimaryContainer,
    pixelLevel3 = LightPrimary,
)

val DarkExtendedColors = YearOsExtendedColors(
    isDark = true,
    limeAccent = LimeAccent,
    softGreen = SoftGreen,
    forestGreen = ForestGreen,
    success = Color(0xFF7FD97F),
    warning = Color(0xFFE9BA56),
    glassSurface = Color(0xD61E211E),
    glassSurfaceFallback = Color(0xF21E211E),
    glassBorder = Color(0x18FFFFFF),
    primaryButtonLip = Color(0xFF8AB539),
    accentButtonLip = Color(0xFF1A2909),
    surfaceButtonLip = Color(0xFF121412),
    subtleCardBorder = Color(0xFF282D27),
    pixelRest = DarkSurfaceContainerHigh,
    pixelLevel1 = DarkPrimaryContainer,
    pixelLevel2 = DarkSecondary,
    pixelLevel3 = DarkPrimary,
)

val LocalYearOsColors = staticCompositionLocalOf { LightExtendedColors }
