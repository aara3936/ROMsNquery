package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Switchable NextOS visual design presets inspired by flagship OS updaters:
 * - [MONOCHROME]: Pure OLED black / crisp porcelain white with stark monochrome controls (default).
 * - [ONE_UI]: Deep graphite / cool off-white with refined royal accent.
 * - [HYPER]: Calm charcoal / gallery white with clean mineral emerald accent.
 */
enum class NextOsUiStyle(val id: String, val label: String, val subtitle: String) {
  MONOCHROME("monochrome", "Classic", "OLED & Porcelain"),
  ONE_UI("one_ui", "One UI", "Graphite & Azure"),
  HYPER("hyper", "Emerald", "Charcoal & Mint");

  companion object {
    fun fromId(raw: String?): NextOsUiStyle =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: MONOCHROME
  }
}

// Default neutral tokens (Classic — Pure OLED Black & Crisp Porcelain White)
val ForgeBgDark = Color(0xFF000000)
val ForgeSurfaceDark = Color(0xFF121214)
val ForgeSurfaceVariantDark = Color(0xFF1C1C1F)
val ForgeOutlineDark = Color(0xFF2B2B30)

val CyanPrimaryDark = Color(0xFFFFFFFF)
val OnCyanDark = Color(0xFF09090B)
val CyanContainerDark = Color(0xFF27272A)
val OnCyanContainerDark = Color(0xFFF4F4F5)

val IndigoSecondaryDark = Color(0xFFA1A1AA)
val OnIndigoDark = Color(0xFF09090B)
val IndigoContainerDark = Color(0xFF222226)
val OnIndigoContainerDark = Color(0xFFE4E4E7)

val ForgeBgLight = Color(0xFFF5F5F7)
val ForgeSurfaceLight = Color(0xFFFFFFFF)
val ForgeSurfaceVariantLight = Color(0xFFEEEEF1)
val ForgeOutlineLight = Color(0xFFDCDCE2)

val CyanPrimaryLight = Color(0xFF111114)
val OnCyanLight = Color(0xFFFFFFFF)
val CyanContainerLight = Color(0xFFE8E8ED)
val OnCyanContainerLight = Color(0xFF111114)

val IndigoSecondaryLight = Color(0xFF52525B)
val OnIndigoLight = Color(0xFFFFFFFF)
val IndigoContainerLight = Color(0xFFECECF0)
val OnIndigoContainerLight = Color(0xFF18181B)

// One UI Style accents (Samsung One UI 7 restrained clarity)
val OneUiBgDark = Color(0xFF0B0C0E)
val OneUiSurfaceDark = Color(0xFF16181C)
val OneUiSurfaceVariantDark = Color(0xFF202329)
val OneUiOutlineDark = Color(0xFF2E323C)
val OneUiPrimaryDark = Color(0xFF4E8BFF)
val OneUiContainerDark = Color(0xFF1A2844)
val OneUiBgLight = Color(0xFFF2F4F8)
val OneUiSurfaceVariantLight = Color(0xFFE9EDF4)
val OneUiOutlineLight = Color(0xFFD7DCE6)
val OneUiPrimaryLight = Color(0xFF006CE6)
val OneUiContainerLight = Color(0xFFE1EDFF)

// Emerald Style accents (ColorOS / HyperOS calm hardware clarity)
val HyperBgDark = Color(0xFF0A0C0B)
val HyperSurfaceDark = Color(0xFF141816)
val HyperSurfaceVariantDark = Color(0xFF1D2320)
val HyperOutlineDark = Color(0xFF2B3430)
val HyperPrimaryDark = Color(0xFF22C55E)
val HyperContainerDark = Color(0xFF0F2D1C)
val HyperBgLight = Color(0xFFF4F6F5)
val HyperSurfaceVariantLight = Color(0xFFE9EEEB)
val HyperOutlineLight = Color(0xFFD6DDD9)
val HyperPrimaryLight = Color(0xFF0D8A4B)
val HyperContainerLight = Color(0xFFDCF5E7)

// Restrained WCAG-tuned semantic status colors
val StatusEmerald = Color(0xFF10B981)
val StatusAmber = Color(0xFFD97706)
val StatusCoral = Color(0xFFEF4444)
val StatusViolet = Color(0xFF71717A)
val StatusSlate = Color(0xFF71717A)
