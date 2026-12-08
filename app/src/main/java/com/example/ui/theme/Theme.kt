package com.example.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val ObsidianColorScheme = darkColorScheme(
    primary = ElectricMint,
    onPrimary = OnElectricMint,
    primaryContainer = ElectricMintContainer,
    onPrimaryContainer = ElectricMint,
    secondary = PrecisionCyan,
    onSecondary = OnPrecisionCyan,
    secondaryContainer = PrecisionCyanContainer,
    onSecondaryContainer = PrecisionCyan,
    tertiary = TelemetryAmber,
    onTertiary = Color(0xFF1F1300),
    tertiaryContainer = TelemetryAmberContainer,
    onTertiaryContainer = TelemetryAmber,
    error = TelemetryCoral,
    onError = Color(0xFFFFFFFF),
    errorContainer = TelemetryCoralContainer,
    onErrorContainer = TelemetryCoral,
    background = ObsidianBackground,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = Color(0xFF283340),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle
)

private val AmoledColorScheme = ObsidianColorScheme.copy(
    background = AmoledBackground,
    surface = AmoledSurface,
    surfaceVariant = AmoledSurfaceElevated,
    surfaceContainerLowest = AmoledBackground,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledSurfaceElevated,
    surfaceContainerHigh = Color(0xFF1B232C),
    outline = Color(0xFF26303B),
    outlineVariant = Color(0xFF161D24)
)

@Composable
fun PulseZeroTheme(
    amoledBlack: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dynamic = dynamicDarkColorScheme(context)
            if (amoledBlack) {
                dynamic.copy(
                    background = AmoledBackground,
                    surface = AmoledSurface,
                    surfaceContainerLowest = AmoledBackground,
                    surfaceContainerLow = AmoledSurface
                )
            } else {
                dynamic
            }
        }
        amoledBlack -> AmoledColorScheme
        else -> ObsidianColorScheme
    }

    MaterialTheme(
        colorScheme = baseScheme,
        typography = PulseZeroTypography,
        content = content
    )
}
