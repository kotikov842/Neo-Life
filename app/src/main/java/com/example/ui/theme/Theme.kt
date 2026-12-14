package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class NeoExtendedColors(
    val glassSurface: Color,
    val glassBorder: Color,
    val glassBorderAccent: Color,
    val aiAccent: Color,
    val aiAccentSecondary: Color,
    val aiContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val topGlow: Color,
    val isDark: Boolean
)

@Immutable
data class NeoSpacing(
    val cardPadding: Dp,
    val itemGap: Dp,
    val sectionGap: Dp,
    val cardRadius: Dp
)

val LocalNeoColors = staticCompositionLocalOf {
    NeoExtendedColors(
        glassSurface = NeoGlassSurface,
        glassBorder = NeoGlassBorder,
        glassBorderAccent = NeoGlassBorderStrong,
        aiAccent = NeoAiLime,
        aiAccentSecondary = NeoAiEmerald,
        aiContainer = NeoAiContainer,
        warning = NeoAmber,
        warningContainer = NeoAmberContainer,
        danger = NeoCoral,
        dangerContainer = NeoCoralContainer,
        info = NeoCyan,
        infoContainer = NeoCyanContainer,
        topGlow = Color(0xFF12231D),
        isDark = true
    )
}

val LocalNeoSpacing = staticCompositionLocalOf {
    NeoSpacing(
        cardPadding = 18.dp,
        itemGap = 12.dp,
        sectionGap = 20.dp,
        cardRadius = 24.dp
    )
}

private val GraphiteDarkScheme = darkColorScheme(
    primary = NeoEmerald,
    onPrimary = Color(0xFF042217),
    primaryContainer = NeoEmeraldContainer,
    onPrimaryContainer = NeoEmeraldOnContainer,
    secondary = NeoEmeraldMuted,
    onSecondary = Color(0xFF031E14),
    secondaryContainer = Color(0xFF192723),
    onSecondaryContainer = NeoTextPrimary,
    tertiary = NeoAiLime,
    onTertiary = Color(0xFF122305),
    background = NeoObsidian,
    onBackground = NeoTextPrimary,
    surface = NeoGraphiteSurface,
    onSurface = NeoTextPrimary,
    surfaceVariant = NeoGraphiteElevated,
    onSurfaceVariant = NeoTextSecondary,
    outline = NeoDivider,
    outlineVariant = NeoGlassBorder,
    error = NeoCoral,
    onError = Color(0xFF2B070C),
    errorContainer = NeoCoralContainer,
    onErrorContainer = Color(0xFFFFD9DC)
)

private val AmoledDarkScheme = GraphiteDarkScheme.copy(
    background = NeoPureBlack,
    surface = Color(0xFF0C0F11),
    surfaceVariant = Color(0xFF151A1E)
)

private val SoftLightScheme = lightColorScheme(
    primary = NeoLightEmerald,
    onPrimary = Color.White,
    primaryContainer = NeoLightEmeraldContainer,
    onPrimaryContainer = Color(0xFF063A27),
    secondary = Color(0xFF1D7A58),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EFEA),
    onSecondaryContainer = NeoLightTextPrimary,
    tertiary = Color(0xFF4D9E18),
    onTertiary = Color.White,
    background = NeoLightBg,
    onBackground = NeoLightTextPrimary,
    surface = NeoLightSurface,
    onSurface = NeoLightTextPrimary,
    surfaceVariant = NeoLightElevated,
    onSurfaceVariant = NeoLightTextSecondary,
    outline = Color(0xFFD5DFDC),
    outlineVariant = NeoLightBorder,
    error = Color(0xFFD63848),
    onError = Color.White,
    errorContainer = Color(0xFFFFE5E8),
    onErrorContainer = Color(0xFF5A0A14)
)

val NeoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NeoLifeTheme(
    themeModeName: String = "GRAPHITE",
    uiDensityName: String = "COMFORTABLE",
    content: @Composable () -> Unit
) {
    val isLight = themeModeName == "LIGHT"
    val isAmoled = themeModeName == "AMOLED"
    val colorScheme = when {
        isLight -> SoftLightScheme
        isAmoled -> AmoledDarkScheme
        else -> GraphiteDarkScheme
    }

    val extendedColors = if (isLight) {
        NeoExtendedColors(
            glassSurface = Color(0xE6FFFFFF),
            glassBorder = NeoLightBorder,
            glassBorderAccent = Color(0x400F9D6E),
            aiAccent = Color(0xFF5EC41B),
            aiAccentSecondary = Color(0xFF16A34A),
            aiContainer = Color(0xFFE9F9DF),
            warning = Color(0xFFD97706),
            warningContainer = Color(0xFFFEF3C7),
            danger = Color(0xFFDC2626),
            dangerContainer = Color(0xFFFEE2E2),
            info = Color(0xFF0284C7),
            infoContainer = Color(0xFFE0F2FE),
            topGlow = Color(0xFFDCF5EC),
            isDark = false
        )
    } else {
        NeoExtendedColors(
            glassSurface = if (isAmoled) Color(0xCC111619) else NeoGlassSurface,
            glassBorder = NeoGlassBorder,
            glassBorderAccent = NeoGlassBorderStrong,
            aiAccent = NeoAiLime,
            aiAccentSecondary = NeoAiEmerald,
            aiContainer = NeoAiContainer,
            warning = NeoAmber,
            warningContainer = NeoAmberContainer,
            danger = NeoCoral,
            dangerContainer = NeoCoralContainer,
            info = NeoCyan,
            infoContainer = NeoCyanContainer,
            topGlow = if (isAmoled) Color(0xFF0A1A14) else Color(0xFF12231D),
            isDark = true
        )
    }

    val spacing = if (uiDensityName == "COMPACT") {
        NeoSpacing(cardPadding = 14.dp, itemGap = 8.dp, sectionGap = 14.dp, cardRadius = 20.dp)
    } else {
        NeoSpacing(cardPadding = 18.dp, itemGap = 12.dp, sectionGap = 20.dp, cardRadius = 24.dp)
    }

    CompositionLocalProvider(
        LocalNeoColors provides extendedColors,
        LocalNeoSpacing provides spacing
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NeoTypography,
            shapes = NeoShapes,
            content = content
        )
    }
}
