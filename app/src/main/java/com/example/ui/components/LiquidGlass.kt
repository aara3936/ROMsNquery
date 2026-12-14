package com.example.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanPrimaryDark
import com.example.ui.theme.CyanPrimaryLight
import com.example.ui.theme.IndigoSecondaryDark
import com.example.ui.theme.IndigoSecondaryLight
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusViolet
import com.example.ui.theme.forgeSnappySpring
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Applies hardware RenderEffect blur on Android 12+ (API 31+) while gracefully keeping clean
 * frosted layering on older Android releases.
 */
fun Modifier.forgeLiveBlur(radius: Dp): Modifier =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.dp) {
    this.blur(radius = radius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
  } else {
    this
  }

/**
 * Full-bleed calm frosted-glass ambient canvas behind every portal.
 * Soft live-blurred aurora orbs + crisp subtle hairline grid + gentle luminous drift
 * give organic depth beneath translucent cards without ever harming text contrast.
 */
@Composable
fun LiquidGlassBackdrop(
  isDarkTheme: Boolean = isSystemInDarkTheme(),
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val phase: Float
  val pulse: Float
  if (reducedMotion) {
    phase = 0.65f
    pulse = 1f
  } else {
    val transition = rememberInfiniteTransition(label = "liquid_backdrop")
    val animatedPhase by
      transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 22_000, easing = LinearEasing)),
        label = "aurora_phase",
      )
    val animatedPulse by
      transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.12f,
        animationSpec =
          infiniteRepeatable(
            tween(durationMillis = 6_800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "aurora_pulse",
      )
    phase = animatedPhase
    pulse = animatedPulse
  }

  val baseTop = if (isDarkTheme) Color(0xFF070E1C) else Color(0xFFEEF4FC)
  val baseBottom = if (isDarkTheme) Color(0xFF0D182B) else Color(0xFFF9FBFF)
  val cyanOrb =
    if (isDarkTheme) CyanPrimaryDark.copy(alpha = 0.19f) else CyanPrimaryLight.copy(alpha = 0.12f)
  val indigoOrb =
    if (isDarkTheme) IndigoSecondaryDark.copy(alpha = 0.17f) else IndigoSecondaryLight.copy(alpha = 0.09f)
  val violetOrb =
    if (isDarkTheme) StatusViolet.copy(alpha = 0.095f) else StatusViolet.copy(alpha = 0.055f)
  val emeraldOrb =
    if (isDarkTheme) StatusEmerald.copy(alpha = 0.095f) else StatusEmerald.copy(alpha = 0.055f)
  val gridLineColor =
    if (isDarkTheme) CyanPrimaryDark.copy(alpha = 0.025f) else IndigoSecondaryLight.copy(alpha = 0.022f)

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Brush.verticalGradient(colors = listOf(baseTop, baseBottom))),
  ) {
    // Soft hardware-blurred aurora bokeh layer (kept separate from crisp foreground content)
    Canvas(modifier = Modifier.fillMaxSize().forgeLiveBlur(34.dp)) {
      val w = size.width
      val h = size.height

      val c1 = Offset(w * (0.18f + 0.08f * cos(phase)), h * (0.16f + 0.05f * sin(phase)))
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(cyanOrb, Color.Transparent),
            center = c1,
            radius = w * 0.72f * pulse,
          ),
        radius = w * 0.72f * pulse,
        center = c1,
      )

      val c2 = Offset(w * (0.84f - 0.07f * sin(phase)), h * (0.34f + 0.07f * cos(phase)))
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(indigoOrb, Color.Transparent),
            center = c2,
            radius = w * 0.68f,
          ),
        radius = w * 0.68f,
        center = c2,
      )

      val c3 = Offset(w * (0.28f + 0.09f * sin(phase * 0.7f)), h * (0.78f - 0.06f * cos(phase)))
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(emeraldOrb, Color.Transparent),
            center = c3,
            radius = w * 0.65f * pulse,
          ),
        radius = w * 0.65f * pulse,
        center = c3,
      )

      val c4 = Offset(w * (0.76f + 0.05f * cos(phase)), h * (0.86f + 0.05f * sin(phase)))
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(violetOrb, Color.Transparent),
            center = c4,
            radius = w * 0.56f,
          ),
        radius = w * 0.56f,
        center = c4,
      )
    }

    // Crisp architectural hairline grid over the blurred aurora
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      val step = 36.dp.toPx()
      var x = step
      while (x < w) {
        drawLine(
          color = gridLineColor,
          start = Offset(x, 0f),
          end = Offset(x, h),
          strokeWidth = 1f,
        )
        x += step
      }
      var y = step
      while (y < h) {
        drawLine(
          color = gridLineColor,
          start = Offset(0f, y),
          end = Offset(w, y),
          strokeWidth = 1f,
        )
        y += step
      }
    }

    content()
  }
}

/**
 * Translucent glassmorphic surface with crisp specular border reflection,
 * soft glowing ambient highlight on active/accent cards, and smooth color transitions.
 */
@Composable
fun LiquidGlassSurface(
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(18.dp),
  cornerRadius: Dp = 18.dp,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  accentHighlighted: Boolean = false,
  contentPadding: Dp = 0.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val animatedGlow by
    animateColorAsState(
      targetValue = glowColor,
      animationSpec = forgeSnappySpring(reducedMotion = reducedMotion),
      label = "glass_glow_color",
    )

  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val fillTop =
    if (isDark) Color(0xFF13223E).copy(alpha = 0.74f)
    else Color.White.copy(alpha = 0.86f)
  val fillBottom =
    if (isDark) Color(0xFF0C162A).copy(alpha = 0.62f)
    else Color(0xFFF1F7FF).copy(alpha = 0.74f)

  val specularStart =
    if (accentHighlighted) animatedGlow.copy(alpha = if (isDark) 0.72f else 0.56f)
    else if (isDark) Color.White.copy(alpha = 0.24f)
    else animatedGlow.copy(alpha = 0.24f)

  val specularMid =
    if (accentHighlighted) animatedGlow.copy(alpha = 0.28f)
    else animatedGlow.copy(alpha = if (isDark) 0.16f else 0.13f)

  val specularEnd =
    if (isDark) Color.White.copy(alpha = 0.10f)
    else animatedGlow.copy(alpha = 0.13f)

  val topSheenColor =
    if (isDark) Color.White.copy(alpha = 0.085f)
    else Color.White.copy(alpha = 0.75f)

  Surface(
    modifier = modifier.clip(shape),
    shape = shape,
    color = Color.Transparent,
    border =
      BorderStroke(
        width = if (accentHighlighted) 1.3.dp else 1.dp,
        brush = Brush.linearGradient(colors = listOf(specularStart, specularMid, specularEnd)),
      ),
    tonalElevation = if (accentHighlighted) 4.dp else 0.dp,
  ) {
    Box(
      modifier =
        Modifier
          .background(
            brush = Brush.linearGradient(colors = listOf(fillTop, fillBottom)),
          )
          .drawBehind {
            // Subtle inner atmospheric glow for depth
            val glowAlpha =
              if (accentHighlighted) (if (isDark) 0.18f else 0.11f)
              else (if (isDark) 0.05f else 0.03f)
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(animatedGlow.copy(alpha = glowAlpha), Color.Transparent),
                  center = Offset(size.width * 0.16f, 0f),
                  radius = size.width * 0.82f,
                ),
              radius = size.width * 0.82f,
              center = Offset(size.width * 0.16f, 0f),
            )
            val r = cornerRadius.toPx()
            drawRoundRect(
              brush = Brush.verticalGradient(colors = listOf(topSheenColor, Color.Transparent)),
              topLeft = Offset(1f, 1f),
              size = Size((size.width - 2f).coerceAtLeast(0f), size.height * 0.28f),
              cornerRadius = CornerRadius(r, r),
            )
            if (accentHighlighted) {
              val tick = 10.dp.toPx()
              val tickColor = animatedGlow.copy(alpha = if (isDark) 0.60f else 0.45f)
              val inset = 5.dp.toPx()
              drawLine(
                tickColor,
                Offset(inset, inset + tick),
                Offset(inset, inset),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
              )
              drawLine(
                tickColor,
                Offset(inset, inset),
                Offset(inset + tick, inset),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
              )
              drawLine(
                tickColor,
                Offset(size.width - inset - tick, size.height - inset),
                Offset(size.width - inset, size.height - inset),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
              )
              drawLine(
                tickColor,
                Offset(size.width - inset, size.height - inset - tick),
                Offset(size.width - inset, size.height - inset),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
              )
            }
          }
          .padding(contentPadding),
      content = content,
    )
  }
}

/**
 * Floating translucent glass chrome surface for top app bars, bottom navigation pills,
 * and navigation rails, combining a soft blurred glow halo with crisp specular borders.
 */
@Composable
fun FloatingGlassBarSurface(
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(22.dp),
  glowColor: Color = MaterialTheme.colorScheme.primary,
  content: @Composable BoxScope.() -> Unit,
) {
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val fillTop =
    if (isDark) Color(0xFF101D36).copy(alpha = 0.84f)
    else Color.White.copy(alpha = 0.88f)
  val fillBottom =
    if (isDark) Color(0xFF0B1427).copy(alpha = 0.80f)
    else Color(0xFFF3F8FF).copy(alpha = 0.84f)

  Box(modifier = modifier) {
    // Blurred luminous backing halo
    Box(
      modifier =
        Modifier
          .matchParentSize()
          .padding(horizontal = 8.dp, vertical = 4.dp)
          .forgeLiveBlur(18.dp)
          .background(
            brush =
              Brush.horizontalGradient(
                colors =
                  listOf(
                    glowColor.copy(alpha = if (isDark) 0.16f else 0.08f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = if (isDark) 0.12f else 0.06f),
                    glowColor.copy(alpha = if (isDark) 0.14f else 0.07f),
                  ),
              ),
            shape = shape,
          ),
    )

    Surface(
      modifier = Modifier.clip(shape),
      shape = shape,
      color = Color.Transparent,
      border =
        BorderStroke(
          width = 1.dp,
          brush =
            Brush.linearGradient(
              colors =
                listOf(
                  if (isDark) Color.White.copy(alpha = 0.28f) else glowColor.copy(alpha = 0.30f),
                  glowColor.copy(alpha = 0.20f),
                  if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.65f),
                ),
            ),
        ),
      tonalElevation = 6.dp,
    ) {
      Box(
        modifier =
          Modifier.background(Brush.verticalGradient(colors = listOf(fillTop, fillBottom))),
        content = content,
      )
    }
  }
}

/**
 * Geometric translucent glow emblem orb with smooth live ripple rings,
 * respecting system reduced-motion preferences.
 */
@Composable
fun GlowingRippleOrb(
  glowColor: Color,
  isActivePulse: Boolean = true,
  size: Dp = 64.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val showPulse = isActivePulse && !reducedMotion

  val rippleProgress: Float
  if (showPulse) {
    val transition = rememberInfiniteTransition(label = "glow_ripple_orb")
    val progress by
      transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2_400, easing = LinearEasing)),
        label = "ripple_ring_1",
      )
    rippleProgress = progress
  } else {
    rippleProgress = 0.25f
  }
  val rippleProgress2 = (rippleProgress + 0.5f) % 1f

  Box(
    modifier = Modifier.size(size).padding(4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val center = Offset(this.size.width / 2f, this.size.height / 2f)
      val baseRadius = this.size.minDimension * 0.36f
      val maxExtra = this.size.minDimension * 0.25f

      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(glowColor.copy(alpha = 0.32f), Color.Transparent),
            center = center,
            radius = baseRadius + maxExtra,
          ),
        radius = baseRadius + maxExtra,
        center = center,
      )

      if (showPulse) {
        listOf(rippleProgress, rippleProgress2).forEach { p ->
          val radius = baseRadius + maxExtra * p
          val alpha = (1f - p).coerceIn(0f, 1f) * 0.54f
          drawCircle(
            color = glowColor.copy(alpha = alpha),
            radius = radius,
            center = center,
            style = Stroke(width = 1.75.dp.toPx()),
          )
        }
      } else {
        drawCircle(
          color = glowColor.copy(alpha = 0.28f),
          radius = baseRadius + maxExtra * 0.35f,
          center = center,
          style = Stroke(width = 1.5.dp.toPx()),
        )
      }
    }

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = glowColor.copy(alpha = 0.18f),
      border =
        BorderStroke(
          width = 1.dp,
          brush =
            Brush.linearGradient(
              colors = listOf(Color.White.copy(alpha = 0.48f), glowColor.copy(alpha = 0.42f)),
            ),
        ),
      modifier = Modifier.padding(8.dp),
    ) {
      Box(
        modifier = Modifier.padding(11.dp),
        contentAlignment = Alignment.Center,
        content = content,
      )
    }
  }
}
