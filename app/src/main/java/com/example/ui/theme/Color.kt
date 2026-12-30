package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

// NextOS Prism Glass — Midnight Smoked Obsidian & Frosted Iris / Mineral Mint (Dark)
val ForgeBgDark = Color(0xFF0A0B10)
val ForgeSurfaceDark = Color(0xFF151821)
val ForgeSurfaceVariantDark = Color(0xFF1E222E)
val ForgeOutlineDark = Color(0xFF33394A)

val CyanPrimaryDark = Color(0xFFA78BFA)      // Frosted Prism Iris
val OnCyanDark = Color(0xFF110B24)
val CyanContainerDark = Color(0xFF251F3D)
val OnCyanContainerDark = Color(0xFFEDE9FE)

val IndigoSecondaryDark = Color(0xFF2DD4BF)  // Seasonal Seafoam Mint
val OnIndigoDark = Color(0xFF04221E)
val IndigoContainerDark = Color(0xFF113330)
val OnIndigoContainerDark = Color(0xFFCCFBF1)

// NextOS Prism Glass — Crystal Porcelain Mist & Deep Plum / Sea-Teal (Light)
val ForgeBgLight = Color(0xFFF3F4F8)
val ForgeSurfaceLight = Color(0xFFFFFFFF)
val ForgeSurfaceVariantLight = Color(0xFFE9ECF3)
val ForgeOutlineLight = Color(0xFFD0D5E2)

val CyanPrimaryLight = Color(0xFF5B21B6)     // Deep Crystal Violet
val OnCyanLight = Color(0xFFFFFFFF)
val CyanContainerLight = Color(0xFFEDE9FE)
val OnCyanContainerLight = Color(0xFF2E1065)

val IndigoSecondaryLight = Color(0xFF0F766E) // Deep Seafoam Teal
val OnIndigoLight = Color(0xFFFFFFFF)
val IndigoContainerLight = Color(0xFFCCFBF1)
val OnIndigoContainerLight = Color(0xFF0A3633)

// Seasonal atmosphere prism tints (subtle seasonal glass light)
val PrismBloomIrisDark = Color(0xFF8B5CF6)
val PrismBloomMintDark = Color(0xFF2DD4BF)
val PrismBloomRoseDark = Color(0xFFF472B6)

val PrismBloomIrisLight = Color(0xFF8B5CF6)
val PrismBloomMintLight = Color(0xFF14B8A6)
val PrismBloomRoseLight = Color(0xFFF43F5E)

// Semantic Status Colors
val StatusEmerald = Color(0xFF10B981)
val StatusAmber = Color(0xFFF59E0B)
val StatusCoral = Color(0xFFEF4444)
val StatusViolet = Color(0xFF8B5CF6)
val StatusSlate = Color(0xFF64748B)

/**
 * Ensures semantic status colors (emerald, amber, coral, violet, slate, or custom accents)
 * keep accessible contrast when rendered as text/icons on bright light frosted glass.
 */
fun adaptiveSemanticInk(base: Color, isDark: Boolean): Color {
  if (isDark) return base
  return when (base) {
    StatusEmerald -> Color(0xFF047857)
    StatusAmber -> Color(0xFFB45309)
    StatusCoral -> Color(0xFFDC2626)
    StatusViolet -> Color(0xFF6D28D9)
    StatusSlate -> Color(0xFF475569)
    else -> if (base.luminance() > 0.32f) lerp(base, Color(0xFF0F172A), 0.38f) else base
  }
}
