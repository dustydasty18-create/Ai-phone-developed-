package com.example.ui.theme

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
data class TelemetryColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val thinking: Color,
    val border: Color,
    val heroScrim: Color,
    val heroTextPrimary: Color,
    val heroTextSecondary: Color,
    val heroSuccessBg: Color,
    val heroSuccessFg: Color,
    val heroErrorBg: Color,
    val heroErrorFg: Color,
    val heroModelBg: Color,
    val heroModelFg: Color,
    val heroCtaBg: Color,
    val heroCtaFg: Color,
    val terminalSurface: Color,
    val terminalText: Color
)

private val DarkTelemetryColors = TelemetryColors(
    success = MintSecondary,
    successContainer = MintContainer,
    onSuccessContainer = MintOnContainer,
    warning = AmberTertiary,
    warningContainer = AmberContainer,
    onWarningContainer = AmberOnContainer,
    thinking = Color(0xFFA78BFA),
    border = ObsidianBorder,
    heroScrim = ObsidianBg,
    heroTextPrimary = Color(0xFFF1F5F9),
    heroTextSecondary = Color(0xFFCBD5E1),
    heroSuccessBg = Color(0xCC064E3B),
    heroSuccessFg = Color(0xFFA7F3D0),
    heroErrorBg = Color(0xCC4C1121),
    heroErrorFg = Color(0xFFFECDD3),
    heroModelBg = Color(0xCC0C4A6E),
    heroModelFg = Color(0xFFBAE6FD),
    heroCtaBg = CyanPrimary,
    heroCtaFg = CyanPrimaryDark,
    terminalSurface = Color(0xFF0B1220),
    terminalText = Color(0xFFCBD5E1)
)

private val LightTelemetryColors = TelemetryColors(
    success = LightMintSecondary,
    successContainer = LightMintContainer,
    onSuccessContainer = LightMintOnContainer,
    warning = LightAmberTertiary,
    warningContainer = LightAmberContainer,
    onWarningContainer = LightAmberOnContainer,
    thinking = Color(0xFF7C3AED),
    border = LightBorder,
    heroScrim = Color(0xFF090E1A),
    heroTextPrimary = Color(0xFFF1F5F9),
    heroTextSecondary = Color(0xFFCBD5E1),
    heroSuccessBg = Color(0xCC064E3B),
    heroSuccessFg = Color(0xFFA7F3D0),
    heroErrorBg = Color(0xCC4C1121),
    heroErrorFg = Color(0xFFFECDD3),
    heroModelBg = Color(0xCC0C4A6E),
    heroModelFg = Color(0xFFBAE6FD),
    heroCtaBg = CyanPrimary,
    heroCtaFg = CyanPrimaryDark,
    terminalSurface = Color(0xFF0F172A),
    terminalText = Color(0xFFE2E8F0)
)

val LocalTelemetryColors = staticCompositionLocalOf { DarkTelemetryColors }

private val DarkColorScheme = darkColorScheme(
    primary = CyanPrimary,
    onPrimary = CyanPrimaryDark,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanOnContainer,
    secondary = MintSecondary,
    onSecondary = MintOnSecondary,
    secondaryContainer = MintContainer,
    onSecondaryContainer = MintOnContainer,
    tertiary = AmberTertiary,
    onTertiary = AmberOnTertiary,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberOnContainer,
    error = CoralError,
    onError = CoralOnError,
    errorContainer = CoralContainer,
    onErrorContainer = CoralOnContainer,
    background = ObsidianBg,
    onBackground = SlateTextPrimary,
    surface = ObsidianSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = Color(0xFF23324D),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1C2940)
)

private val LightColorScheme = lightColorScheme(
    primary = LightCyanPrimary,
    onPrimary = Color.White,
    primaryContainer = LightCyanContainer,
    onPrimaryContainer = LightCyanOnContainer,
    secondary = LightMintSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightMintContainer,
    onSecondaryContainer = LightMintOnContainer,
    tertiary = LightAmberTertiary,
    onTertiary = Color.White,
    tertiaryContainer = LightAmberContainer,
    onTertiaryContainer = LightAmberOnContainer,
    error = LightCoralError,
    onError = Color.White,
    errorContainer = LightCoralContainer,
    onErrorContainer = LightCoralOnContainer,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightCard,
    surfaceContainerHigh = LightCardHigh,
    surfaceContainerHighest = Color(0xFFD5E0EC),
    outline = LightBorder,
    outlineVariant = Color(0xFFE2E8F0)
)

val PhoneAgentShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

@Composable
fun PhoneAgentTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val telemetry = if (darkTheme) DarkTelemetryColors else LightTelemetryColors

    CompositionLocalProvider(LocalTelemetryColors provides telemetry) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = PhoneAgentShapes,
            content = content
        )
    }
}

object PhoneAgentThemeTokens {
    val telemetry: TelemetryColors
        @Composable get() = LocalTelemetryColors.current
}
