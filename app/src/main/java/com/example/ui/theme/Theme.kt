package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.ui.i18n.AppLocale

val LocalNextOsUiStyle = staticCompositionLocalOf { NextOsUiStyle.MONOCHROME }

object ForgeCornerRadius {
  val ExtraSmall = 10.dp
  val Small = 12.dp
  val Medium = 16.dp
  val Large = 22.dp
}

object ForgeShapeTokens {
  val ExtraSmall = RoundedCornerShape(ForgeCornerRadius.ExtraSmall)
  val Small = RoundedCornerShape(ForgeCornerRadius.Small)
  val Medium = RoundedCornerShape(ForgeCornerRadius.Medium)
  val Large = RoundedCornerShape(ForgeCornerRadius.Large)
  val SheetTop =
    RoundedCornerShape(
      topStart = ForgeCornerRadius.Large,
      topEnd = ForgeCornerRadius.Large,
    )
}

private fun darkSchemeFor(style: NextOsUiStyle): ColorScheme =
  when (style) {
    NextOsUiStyle.MONOCHROME ->
      darkColorScheme(
        primary = CyanPrimaryDark,
        onPrimary = OnCyanDark,
        primaryContainer = CyanContainerDark,
        onPrimaryContainer = OnCyanContainerDark,
        secondary = IndigoSecondaryDark,
        onSecondary = OnIndigoDark,
        secondaryContainer = IndigoContainerDark,
        onSecondaryContainer = OnIndigoContainerDark,
        background = ForgeBgDark,
        onBackground = Color(0xFFF5F5F7),
        surface = ForgeSurfaceDark,
        onSurface = Color(0xFFF5F5F7),
        surfaceVariant = ForgeSurfaceVariantDark,
        onSurfaceVariant = Color(0xFF9A9AA2),
        outline = ForgeOutlineDark,
        outlineVariant = Color(0xFF222226),
        error = StatusCoral,
        onError = Color.White,
      )
    NextOsUiStyle.ONE_UI ->
      darkColorScheme(
        primary = OneUiPrimaryDark,
        onPrimary = Color.White,
        primaryContainer = OneUiContainerDark,
        onPrimaryContainer = Color(0xFFDCE8FF),
        secondary = Color(0xFF8B95A7),
        onSecondary = Color(0xFF0B0C0E),
        secondaryContainer = OneUiSurfaceVariantDark,
        onSecondaryContainer = Color(0xFFE5E9F0),
        background = OneUiBgDark,
        onBackground = Color(0xFFF5F6F8),
        surface = OneUiSurfaceDark,
        onSurface = Color(0xFFF5F6F8),
        surfaceVariant = OneUiSurfaceVariantDark,
        onSurfaceVariant = Color(0xFF969FAD),
        outline = OneUiOutlineDark,
        outlineVariant = Color(0xFF232730),
        error = StatusCoral,
        onError = Color.White,
      )
    NextOsUiStyle.HYPER ->
      darkColorScheme(
        primary = HyperPrimaryDark,
        onPrimary = Color(0xFF052010),
        primaryContainer = HyperContainerDark,
        onPrimaryContainer = Color(0xFFD2F7E0),
        secondary = Color(0xFF8EA197),
        onSecondary = Color(0xFF0A0C0B),
        secondaryContainer = HyperSurfaceVariantDark,
        onSecondaryContainer = Color(0xFFE4ECE8),
        background = HyperBgDark,
        onBackground = Color(0xFFF3F6F4),
        surface = HyperSurfaceDark,
        onSurface = Color(0xFFF3F6F4),
        surfaceVariant = HyperSurfaceVariantDark,
        onSurfaceVariant = Color(0xFF93A19A),
        outline = HyperOutlineDark,
        outlineVariant = Color(0xFF212824),
        error = StatusCoral,
        onError = Color.White,
      )
  }

private fun lightSchemeFor(style: NextOsUiStyle): ColorScheme =
  when (style) {
    NextOsUiStyle.MONOCHROME ->
      lightColorScheme(
        primary = CyanPrimaryLight,
        onPrimary = OnCyanLight,
        primaryContainer = CyanContainerLight,
        onPrimaryContainer = OnCyanContainerLight,
        secondary = IndigoSecondaryLight,
        onSecondary = OnIndigoLight,
        secondaryContainer = IndigoContainerLight,
        onSecondaryContainer = OnIndigoContainerLight,
        background = ForgeBgLight,
        onBackground = Color(0xFF111114),
        surface = ForgeSurfaceLight,
        onSurface = Color(0xFF111114),
        surfaceVariant = ForgeSurfaceVariantLight,
        onSurfaceVariant = Color(0xFF63636B),
        outline = ForgeOutlineLight,
        outlineVariant = Color(0xFFE6E6EC),
        error = StatusCoral,
        onError = Color.White,
      )
    NextOsUiStyle.ONE_UI ->
      lightColorScheme(
        primary = OneUiPrimaryLight,
        onPrimary = Color.White,
        primaryContainer = OneUiContainerLight,
        onPrimaryContainer = Color(0xFF002F6C),
        secondary = Color(0xFF4B5565),
        onSecondary = Color.White,
        secondaryContainer = OneUiSurfaceVariantLight,
        onSecondaryContainer = Color(0xFF1A202C),
        background = OneUiBgLight,
        onBackground = Color(0xFF111318),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF111318),
        surfaceVariant = OneUiSurfaceVariantLight,
        onSurfaceVariant = Color(0xFF5A6475),
        outline = OneUiOutlineLight,
        outlineVariant = Color(0xFFE3E7F0),
        error = StatusCoral,
        onError = Color.White,
      )
    NextOsUiStyle.HYPER ->
      lightColorScheme(
        primary = HyperPrimaryLight,
        onPrimary = Color.White,
        primaryContainer = HyperContainerLight,
        onPrimaryContainer = Color(0xFF05381D),
        secondary = Color(0xFF4B5E54),
        onSecondary = Color.White,
        secondaryContainer = HyperSurfaceVariantLight,
        onSecondaryContainer = Color(0xFF16201B),
        background = HyperBgLight,
        onBackground = Color(0xFF111614),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF111614),
        surfaceVariant = HyperSurfaceVariantLight,
        onSurfaceVariant = Color(0xFF56655D),
        outline = HyperOutlineLight,
        outlineVariant = Color(0xFFE1E7E4),
        error = StatusCoral,
        onError = Color.White,
      )
  }

private val NextOsShapes =
  Shapes(
    extraSmall = ForgeShapeTokens.ExtraSmall,
    small = ForgeShapeTokens.Small,
    medium = ForgeShapeTokens.Medium,
    large = ForgeShapeTokens.Large,
    extraLarge = ForgeShapeTokens.Large,
  )

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NextOsTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  uiStyle: NextOsUiStyle = NextOsUiStyle.MONOCHROME,
  dynamicColor: Boolean = false,
  appLocale: AppLocale = AppLocale.EN,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> darkSchemeFor(uiStyle)
      else -> lightSchemeFor(uiStyle)
    }

  val prefersReducedMotion = rememberPrefersReducedMotion()
  val view = LocalView.current

  if (!view.isInEditMode) {
    SideEffect {
      val activity = view.context.findActivity() ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(activity.window, view)
      controller.isAppearanceLightStatusBars = !darkTheme
      controller.isAppearanceLightNavigationBars = !darkTheme
    }
  }

  val cleanRippleConfig =
    RippleConfiguration(
      color = colorScheme.onSurface,
      rippleAlpha =
        RippleAlpha(
          draggedAlpha = 0.08f,
          focusedAlpha = 0.10f,
          hoveredAlpha = 0.06f,
          pressedAlpha = 0.12f,
        ),
    )

  MaterialTheme(
    colorScheme = colorScheme,
    typography = typographyForLocale(appLocale),
    shapes = NextOsShapes,
  ) {
    CompositionLocalProvider(
      LocalNextOsUiStyle provides uiStyle,
      LocalRippleConfiguration provides cleanRippleConfig,
      LocalPrefersReducedMotion provides prefersReducedMotion,
    ) {
      content()
    }
  }
}
