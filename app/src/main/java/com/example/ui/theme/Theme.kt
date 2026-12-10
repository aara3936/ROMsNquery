package com.example.ui.theme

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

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
    onBackground = Color(0xFFF1F5F9),
    surface = ForgeSurfaceDark,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = ForgeSurfaceVariantDark,
    onSurfaceVariant = Color(0xFF9FB0C8),
    outline = ForgeOutlineDark,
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
    onBackground = Color(0xFF0F172A),
    surface = ForgeSurfaceLight,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = ForgeSurfaceVariantLight,
    onSurfaceVariant = Color(0xFF475569),
    outline = ForgeOutlineLight,
    error = StatusCoral,
    onError = Color.White,
  )

private val ForgeShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtaForgeTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false,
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

  val glowRippleConfig =
    RippleConfiguration(
      color = if (darkTheme) CyanPrimaryDark else CyanPrimaryLight,
      rippleAlpha =
        RippleAlpha(
          draggedAlpha = 0.20f,
          focusedAlpha = 0.24f,
          hoveredAlpha = 0.16f,
          pressedAlpha = 0.28f,
        ),
    )

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = ForgeShapes,
  ) {
    CompositionLocalProvider(LocalRippleConfiguration provides glowRippleConfig) {
      content()
    }
  }
}
