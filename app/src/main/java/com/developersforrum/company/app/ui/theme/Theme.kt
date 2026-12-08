package com.developersforrum.company.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.unit.dp

@Immutable
data class TelefamPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val cardBackground: Color,
    val cardBorder: Color,
    val inputBackground: Color,
    val inputBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,
    val navBackground: Color,
    val navBorder: Color,
    val iconButtonBg: Color,
    val iconButtonBorder: Color,
    val crimsonBright: Color = TelefamCrimsonBright,
    val crimson: Color = TelefamCrimson,
    val crimsonDeep: Color = TelefamCrimsonDeep
)

private val DarkPalette = TelefamPalette(
    isDark = true,
    background = TelefamBlack,
    surface = TelefamSurface,
    cardBackground = TelefamCardBg,
    cardBorder = TelefamCardBorder,
    inputBackground = TelefamInputBg,
    inputBorder = TelefamInputBorder,
    textPrimary = TelefamWhite,
    textSecondary = TelefamTextSecondary,
    divider = TelefamDivider,
    navBackground = TelefamNavBarDark,
    navBorder = TelefamNavBorderDark,
    iconButtonBg = Color(0xFF17171D),
    iconButtonBorder = Color(0xFF282832)
)

private val LightPalette = TelefamPalette(
    isDark = false,
    background = TelefamLightBg,
    surface = TelefamLightSurface,
    cardBackground = TelefamLightCardBg,
    cardBorder = TelefamLightCardBorder,
    inputBackground = TelefamLightInputBg,
    inputBorder = TelefamLightInputBorder,
    textPrimary = TelefamLightTextPrimary,
    textSecondary = TelefamLightTextSecondary,
    divider = TelefamLightDivider,
    navBackground = TelefamNavBarLight,
    navBorder = TelefamNavBorderLight,
    iconButtonBg = Color(0xFFFFFFFF),
    iconButtonBorder = Color(0xFFE0E0EA)
)

val LocalTelefamPalette = staticCompositionLocalOf { DarkPalette }

private val TelefamDarkColorScheme = darkColorScheme(
    primary = TelefamCrimsonBright,
    onPrimary = TelefamWhite,
    primaryContainer = TelefamCrimsonDeep,
    onPrimaryContainer = TelefamWhite,
    secondary = TelefamCrimson,
    onSecondary = TelefamWhite,
    background = TelefamBlack,
    onBackground = TelefamWhite,
    surface = TelefamSurface,
    onSurface = TelefamWhite,
    surfaceVariant = TelefamCardBg,
    onSurfaceVariant = TelefamTextSecondary,
    outline = TelefamInputBorder,
    error = TelefamCrimsonBright,
    onError = TelefamWhite
)

private val TelefamLightColorScheme = lightColorScheme(
    primary = TelefamCrimson,
    onPrimary = TelefamWhite,
    primaryContainer = TelefamCrimsonBright,
    onPrimaryContainer = TelefamWhite,
    secondary = TelefamCrimsonDeep,
    onSecondary = TelefamWhite,
    background = TelefamLightBg,
    onBackground = TelefamLightTextPrimary,
    surface = TelefamLightSurface,
    onSurface = TelefamLightTextPrimary,
    surfaceVariant = TelefamLightCardBg,
    onSurfaceVariant = TelefamLightTextSecondary,
    outline = TelefamLightInputBorder,
    error = TelefamCrimson,
    onError = TelefamWhite
)

private val TelefamShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun TelefamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val colorScheme = if (darkTheme) TelefamDarkColorScheme else TelefamLightColorScheme

    CompositionLocalProvider(LocalTelefamPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TelefamTypography,
            shapes = TelefamShapes,
            content = content
        )
    }
}
