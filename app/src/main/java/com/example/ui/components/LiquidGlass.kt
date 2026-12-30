package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeMotionTokens
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.forgeSnappySpring

/**
 * Intentionally no-op: flagship matte UI avoids heavy blurred layers behind text.
 */
fun Modifier.forgeLiveBlur(radius: Dp): Modifier = this

/**
 * Restrained native-grade press feedback inspired by One UI, ColorOS, HyperOS, and X:
 * crisp subtle scale-down + light haptic tap, zero neon halos or floating spotlights.
 */
fun Modifier.glowyInteractive(
  interactionSource: MutableInteractionSource,
  shape: Shape = ForgeShapeTokens.Small,
  cornerRadius: Dp = ForgeCornerRadius.Small,
  glowColor: Color? = null,
  isSelected: Boolean = false,
  enabled: Boolean = true,
  isPrimaryAction: Boolean = false,
  pressedScale: Float = 0.985f,
): Modifier = composed {
  val reducedMotion = LocalPrefersReducedMotion.current
  val haptics = LocalHapticFeedback.current
  val isPressed by interactionSource.collectIsPressedAsState()

  LaunchedEffect(isPressed, enabled) {
    if (isPressed && enabled) {
      haptics.performHapticFeedback(
        if (isPrimaryAction) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
      )
    }
  }

  val scale by
    animateFloatAsState(
      targetValue = if (enabled && isPressed && !reducedMotion) pressedScale else 1f,
      animationSpec =
        if (reducedMotion) tween(0)
        else
          spring(
            dampingRatio = ForgeMotionTokens.PRESS_DAMPING,
            stiffness = ForgeMotionTokens.PRESS_STIFFNESS,
          ),
      label = "press_scale",
    )

  this
    .graphicsLayer {
      scaleX = scale
      scaleY = scale
    }
    .clip(shape)
}

/**
 * Clean, distraction-free solid canvas driven strictly by the active NextOS UI style
 * and Day/Dark mode — zero wallpapers, zero moving blobs, zero muddy overlays.
 */
@Composable
fun LiquidGlassBackdrop(
  isDarkTheme: Boolean = isSystemInDarkTheme(),
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  CompositionLocalProvider(
    LocalLiveLightState provides null,
    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
  ) {
    Box(
      modifier =
        modifier
          .fillMaxSize()
          .background(MaterialTheme.colorScheme.background),
      content = content,
    )
  }
}

/**
 * Clean flat elevated card surface with a razor-thin 1.dp hairline border.
 * Matches the clarity and calm balance of Samsung One UI, ColorOS, HyperOS, and X.
 */
@Composable
fun LiquidGlassSurface(
  modifier: Modifier = Modifier,
  shape: Shape = ForgeShapeTokens.Medium,
  cornerRadius: Dp = ForgeCornerRadius.Medium,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  accentHighlighted: Boolean = false,
  isModalBackdrop: Boolean = false,
  contentPadding: Dp = 0.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val targetBorder =
    if (accentHighlighted) MaterialTheme.colorScheme.outline
    else MaterialTheme.colorScheme.outlineVariant
  val borderColor by
    animateColorAsState(
      targetValue = targetBorder,
      animationSpec = forgeSnappySpring(reducedMotion = reducedMotion),
      label = "surface_border",
    )

  Surface(
    modifier = modifier,
    shape = shape,
    color = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
    border = BorderStroke(1.dp, borderColor),
    tonalElevation = 0.dp,
    shadowElevation = 0.dp,
  ) {
    Box(
      modifier = Modifier.padding(contentPadding),
      content = {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
          content()
        }
      },
    )
  }
}

/**
 * Clean flat chrome surface for top app bars, bottom bars, and rails — zero blue tint glass.
 */
@Composable
fun FloatingGlassBarSurface(
  modifier: Modifier = Modifier,
  shape: Shape = ForgeShapeTokens.Medium,
  cornerRadius: Dp = ForgeCornerRadius.Medium,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  content: @Composable BoxScope.() -> Unit,
) {
  Surface(
    modifier = modifier,
    shape = shape,
    color = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    tonalElevation = 0.dp,
    shadowElevation = 0.dp,
  ) {
    Box(
      content = {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
          content()
        }
      },
    )
  }
}

/**
 * Clean flat rounded-square icon badge (no pulsing radar rings or neon halos).
 */
@Composable
fun GlowingRippleOrb(
  glowColor: Color,
  isActivePulse: Boolean = true,
  size: Dp = 64.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val coreSize = (size - 8.dp).coerceAtLeast(36.dp)
  Box(
    modifier = Modifier.size(size),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = glowColor.copy(alpha = 0.12f),
      border = BorderStroke(1.dp, glowColor.copy(alpha = 0.22f)),
      modifier = Modifier.size(coreSize),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        content = content,
      )
    }
  }
}
