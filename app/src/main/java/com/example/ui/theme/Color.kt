package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.system.AppMetadataResolver

// Precision Telemetry Palette — Obsidian + Electric Mint + Precision Cyan
val ObsidianBackground = Color(0xFF0A0D10)
val ObsidianSurface = Color(0xFF12171D)
val ObsidianSurfaceElevated = Color(0xFF192028)
val ObsidianSurfaceHigh = Color(0xFF212A34)
val ObsidianOutline = Color(0xFF2A3542)
val ObsidianOutlineSubtle = Color(0xFF1D2630)

val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF0C1014)
val AmoledSurfaceElevated = Color(0xFF131920)

val ElectricMint = Color(0xFF2EF2B8)
val ElectricMintContainer = Color(0xFF0E3A2E)
val OnElectricMint = Color(0xFF022018)

val PrecisionCyan = Color(0xFF38BDF8)
val PrecisionCyanContainer = Color(0xFF0D2F45)
val OnPrecisionCyan = Color(0xFF031E2D)

val TelemetryAmber = Color(0xFFF59E0B)
val TelemetryAmberContainer = Color(0xFF3B2606)

val TelemetryCoral = Color(0xFFF43F5E)
val TelemetryCoralContainer = Color(0xFF3D0E1A)

val TelemetryViolet = Color(0xFFA78BFA)
val TelemetryEmerald = Color(0xFF34D399)
val TelemetrySlate = Color(0xFF94A3B8)

val TextPrimaryDark = Color(0xFFF1F5F9)
val TextSecondaryDark = Color(0xFF94A3B8)
val TextMutedDark = Color(0xFF64748B)

// Light fallback palette (for Dynamic Color / light mode users)
val LightBackground = Color(0xFFF5F8FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEAF0F5)
val LightMintPrimary = Color(0xFF007A5B)
val LightCyanSecondary = Color(0xFF0369A1)

object CategoryPalette {
    fun colorFor(category: String): Color = when (category) {
        AppMetadataResolver.CATEGORY_SOCIAL -> TelemetryCoral
        AppMetadataResolver.CATEGORY_ENTERTAINMENT -> TelemetryViolet
        AppMetadataResolver.CATEGORY_PRODUCTIVITY -> ElectricMint
        AppMetadataResolver.CATEGORY_COMMUNICATION -> PrecisionCyan
        AppMetadataResolver.CATEGORY_GAMES -> TelemetryAmber
        AppMetadataResolver.CATEGORY_UTILITIES -> TelemetryEmerald
        else -> TelemetrySlate
    }
}
