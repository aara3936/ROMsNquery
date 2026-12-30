package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.ui.i18n.AppLocale

object ForgeCornerRadius {
  val ExtraSmall = 12.dp
  val Small = 16.dp
  val Medium = 22.dp
  val Large = 28.dp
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

private val DarkColorScheme =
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
    onBackground = Color(0xFFF5F6FA),
    surface = ForgeSurfaceDark,
    onSurface = Color(0xFFF5F6FA),
    surfaceVariant = ForgeSurfaceVariantDark,
    onSurfaceVariant = Color(0xFFA5ACBE),
    outline = ForgeOutlineDark,
    outlineVariant = Color(0xFF262B38),
    error = StatusCoral,
    onError = Color.White,
  )

private val LightColorScheme =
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
    onBackground = Color(0xFF11131A),
    surface = ForgeSurfaceLight,
    onSurface = Color(0xFF11131A),
    surfaceVariant = ForgeSurfaceVariantLight,
    onSurfaceVariant = Color(0xFF565E70),
    outline = ForgeOutlineLight,
    outlineVariant = Color(0xFFDDE2ED),
    error = StatusCoral,
    onError = Color.White,
  )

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
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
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

  val prismRippleConfig =
    RippleConfiguration(
      color = colorScheme.primary,
      rippleAlpha =
        RippleAlpha(
          draggedAlpha = 0.14f,
          focusedAlpha = 0.16f,
          hoveredAlpha = 0.10f,
          pressedAlpha = 0.18f,
        ),
    )

  MaterialTheme(
    colorScheme = colorScheme,
    typography = typographyForLocale(appLocale),
    shapes = NextOsShapes,
  ) {
    CompositionLocalProvider(
      LocalRippleConfiguration provides prismRippleConfig,
      LocalPrefersReducedMotion provides prefersReducedMotion,
    ) {
      content()
    }
  }
}
