package com.example.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanPrimaryDark
import com.example.ui.theme.CyanPrimaryLight
import com.example.ui.theme.IndigoSecondaryDark
import com.example.ui.theme.IndigoSecondaryLight
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusViolet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed animated liquid glass ambient canvas behind every portal.
 * Soft radial aurora orbs drift slowly so translucent cards reveal shifting depth underneath.
 */
@Composable
fun LiquidGlassBackdrop(
  isDarkTheme: Boolean = isSystemInDarkTheme(),
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val transition = rememberInfiniteTransition(label = "liquid_backdrop")
  val phase by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec = infiniteRepeatable(tween(durationMillis = 18_000, easing = LinearEasing)),
      label = "aurora_phase",
    )
  val pulse by
    transition.animateFloat(
      initialValue = 0.88f,
      targetValue = 1.12f,
      animationSpec =
        infiniteRepeatable(
          tween(durationMillis = 6_500, easing = LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "aurora_pulse",
    )

  val baseTop = if (isDarkTheme) Color(0xFF050A14) else Color(0xFFEAF2FF)
  val baseBottom = if (isDarkTheme) Color(0xFF0B1325) else Color(0xFFF6F9FF)
  val cyanOrb = if (isDarkTheme) CyanPrimaryDark.copy(alpha = 0.24f) else CyanPrimaryLight.copy(alpha = 0.18f)
  val indigoOrb = if (isDarkTheme) IndigoSecondaryDark.copy(alpha = 0.22f) else IndigoSecondaryLight.copy(alpha = 0.14f)
  val violetOrb = if (isDarkTheme) StatusViolet.copy(alpha = 0.13f) else StatusViolet.copy(alpha = 0.08f)
  val emeraldOrb = if (isDarkTheme) StatusEmerald.copy(alpha = 0.11f) else StatusEmerald.copy(alpha = 0.08f)

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Brush.verticalGradient(colors = listOf(baseTop, baseBottom)))
        .drawBehind {
          val w = size.width
          val h = size.height

          val c1 = Offset(w * (0.18f + 0.09f * cos(phase)), h * (0.16f + 0.06f * sin(phase)))
          drawCircle(
            brush = Brush.radialGradient(colors = listOf(cyanOrb, Color.Transparent), center = c1, radius = w * 0.72f * pulse),
            radius = w * 0.72f * pulse,
            center = c1,
          )

          val c2 = Offset(w * (0.84f - 0.08f * sin(phase)), h * (0.34f + 0.08f * cos(phase)))
          drawCircle(
            brush = Brush.radialGradient(colors = listOf(indigoOrb, Color.Transparent), center = c2, radius = w * 0.68f),
            radius = w * 0.68f,
            center = c2,
          )

          val c3 = Offset(w * (0.30f + 0.10f * sin(phase * 0.7f)), h * (0.78f - 0.07f * cos(phase)))
          drawCircle(
            brush = Brush.radialGradient(colors = listOf(emeraldOrb, Color.Transparent), center = c3, radius = w * 0.65f * pulse),
            radius = w * 0.65f * pulse,
            center = c3,
          )

          val c4 = Offset(w * (0.76f + 0.06f * cos(phase)), h * (0.86f + 0.05f * sin(phase)))
          drawCircle(
            brush = Brush.radialGradient(colors = listOf(violetOrb, Color.Transparent), center = c4, radius = w * 0.55f),
            radius = w * 0.55f,
            center = c4,
          )
        },
    content = content,
  )
}

/**
 * Translucent frosted liquid-glass surface with diagonal glass depth,
 * luminous specular edge reflection, and subtle inner top sheen.
 */
@Composable
fun LiquidGlassSurface(
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(22.dp),
  cornerRadius: Dp = 22.dp,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  accentHighlighted: Boolean = false,
  contentPadding: Dp = 0.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val fillTop =
    if (isDark) Color(0xFF16233E).copy(alpha = 0.68f)
    else Color.White.copy(alpha = 0.78f)
  val fillBottom =
    if (isDark) Color(0xFF0D1528).copy(alpha = 0.54f)
    else Color(0xFFEEF5FF).copy(alpha = 0.64f)

  val specularStart =
    if (accentHighlighted) glowColor.copy(alpha = 0.65f)
    else if (isDark) Color.White.copy(alpha = 0.28f)
    else Color.White.copy(alpha = 0.92f)

  val specularMid =
    if (accentHighlighted) glowColor.copy(alpha = 0.24f)
    else glowColor.copy(alpha = if (isDark) 0.18f else 0.14f)

  val specularEnd =
    if (isDark) Color.White.copy(alpha = 0.06f)
    else glowColor.copy(alpha = 0.10f)

  val topSheenColor =
    if (isDark) Color.White.copy(alpha = 0.09f)
    else Color.White.copy(alpha = 0.62f)

  Surface(
    modifier = modifier.clip(shape),
    shape = shape,
    color = Color.Transparent,
    border =
      BorderStroke(
        width = 1.dp,
        brush = Brush.linearGradient(colors = listOf(specularStart, specularMid, specularEnd)),
      ),
    tonalElevation = 0.dp,
  ) {
    Box(
      modifier =
        Modifier
          .background(
            brush = Brush.linearGradient(colors = listOf(fillTop, fillBottom)),
          )
          .drawBehind {
            if (accentHighlighted) {
              drawCircle(
                brush =
                  Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.15f, 0f),
                    radius = size.width * 0.75f,
                  ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.15f, 0f),
              )
            }
            // Liquid glass top rim sheen
            val r = cornerRadius.toPx()
            drawRoundRect(
              brush = Brush.verticalGradient(colors = listOf(topSheenColor, Color.Transparent)),
              topLeft = Offset(1f, 1f),
              size = Size((size.width - 2f).coerceAtLeast(0f), size.height * 0.32f),
              cornerRadius = CornerRadius(r, r),
            )
          }
          .padding(contentPadding),
      content = content,
    )
  }
}

/**
 * Animated concentric translucent glow ripple rings for primary OTA actions & status emblems.
 */
@Composable
fun GlowingRippleOrb(
  glowColor: Color,
  isActivePulse: Boolean = true,
  size: Dp = 64.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val transition = rememberInfiniteTransition(label = "glow_ripple_orb")
  val rippleProgress by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(durationMillis = 2_400, easing = LinearEasing)),
      label = "ripple_ring_1",
    )
  val rippleProgress2 = (rippleProgress + 0.5f) % 1f

  Box(
    modifier = Modifier.padding(4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val center = Offset(this.size.width / 2f, this.size.height / 2f)
      val baseRadius = this.size.minDimension * 0.36f
      val maxExtra = this.size.minDimension * 0.24f

      // Ambient halo behind emblem
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(glowColor.copy(alpha = 0.28f), Color.Transparent),
            center = center,
            radius = baseRadius + maxExtra,
          ),
        radius = baseRadius + maxExtra,
        center = center,
      )

      if (isActivePulse) {
        listOf(rippleProgress, rippleProgress2).forEach { p ->
          val radius = baseRadius + maxExtra * p
          val alpha = (1f - p).coerceIn(0f, 1f) * 0.55f
          drawCircle(
            color = glowColor.copy(alpha = alpha),
            radius = radius,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
          )
        }
      }
    }

    Surface(
      shape = RoundedCornerShape(18.dp),
      color = glowColor.copy(alpha = 0.16f),
      border =
        BorderStroke(
          width = 1.dp,
          brush =
            Brush.linearGradient(
              colors = listOf(Color.White.copy(alpha = 0.45f), glowColor.copy(alpha = 0.35f)),
            ),
        ),
      modifier = Modifier.padding(8.dp),
    ) {
      Box(
        modifier = Modifier.padding(12.dp),
        contentAlignment = Alignment.Center,
        content = content,
      )
    }
  }
}
