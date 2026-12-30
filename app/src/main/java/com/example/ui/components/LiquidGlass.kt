package com.example.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ForgeBgDark
import com.example.ui.theme.ForgeBgLight
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeMotionTokens
import com.example.ui.theme.ForgeShapeTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.PrismBloomIrisDark
import com.example.ui.theme.PrismBloomIrisLight
import com.example.ui.theme.PrismBloomMintDark
import com.example.ui.theme.PrismBloomMintLight
import com.example.ui.theme.PrismBloomRoseDark
import com.example.ui.theme.PrismBloomRoseLight
import com.example.ui.theme.forgeSnappySpring
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Applies hardware RenderEffect blur on Android 12+ (API 31+) to diffuse atmospheric
 * background meshes cleanly without ever blurring foreground text or icons.
 */
fun Modifier.forgeLiveBlur(radius: Dp): Modifier =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.dp) {
    this.blur(radius = radius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
  } else {
    this
  }

/**
 * Refined frosted-glass tactile feedback: smooth spring scale-down, subtle prism rim
 * intensification on press/focus/selection, and light haptic tap.
 */
fun Modifier.glowyInteractive(
  interactionSource: MutableInteractionSource,
  shape: Shape = ForgeShapeTokens.Small,
  cornerRadius: Dp = ForgeCornerRadius.Small,
  glowColor: Color? = null,
  isSelected: Boolean = false,
  enabled: Boolean = true,
  isPrimaryAction: Boolean = false,
  pressedScale: Float = 0.98f,
): Modifier = composed {
  val reducedMotion = LocalPrefersReducedMotion.current
  val haptics = LocalHapticFeedback.current
  val resolvedGlow = glowColor ?: MaterialTheme.colorScheme.primary
  val isPressed by interactionSource.collectIsPressedAsState()
  val isHovered by interactionSource.collectIsHoveredAsState()
  val isFocused by interactionSource.collectIsFocusedAsState()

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
      label = "glass_press_scale",
    )

  val rimAlpha by
    animateFloatAsState(
      targetValue =
        when {
          !enabled -> 0f
          isPressed -> 0.56f
          isFocused -> 0.44f
          isSelected -> 0.38f
          isHovered -> 0.24f
          else -> 0f
        },
      animationSpec =
        if (reducedMotion) tween(0)
        else tween(durationMillis = ForgeMotionTokens.RELEASE_GLOW_MS, easing = FastOutSlowInEasing),
      label = "glass_rim_alpha",
    )

  this
    .graphicsLayer {
      scaleX = scale
      scaleY = scale
    }
    .drawBehind {
      if (rimAlpha > 0.01f && size.width > 1f && size.height > 1f) {
        val radiusPx = cornerRadius.toPx()
        drawRoundRect(
          brush =
            Brush.linearGradient(
              colors =
                listOf(
                  Color.White.copy(alpha = (rimAlpha * 0.65f).coerceAtMost(0.42f)),
                  resolvedGlow.copy(alpha = rimAlpha),
                  resolvedGlow.copy(alpha = rimAlpha * 0.40f),
                ),
            ),
          cornerRadius = CornerRadius(radiusPx, radiusPx),
          style = Stroke(width = 1.25.dp.toPx()),
        )
      }
    }
    .clip(shape)
}

/**
 * Classy seasonal frosted-glass backdrop:
 * deep smoked midnight canvas (dark) or luminous crystal porcelain canvas (light) layered with
 * gentle diffused iris-lavender, seafoam-mint, and rose-pearl light washes that breathe naturally
 * behind translucent glass surfaces.
 */
@Composable
fun LiquidGlassBackdrop(
  isDarkTheme: Boolean = isSystemInDarkTheme(),
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val reducedMotion = LocalPrefersReducedMotion.current
  val ambientLightEnabled = LocalAmbientLightEnabled.current
  val liveLight = rememberLiveLightState()

  val phase: Float
  val drift: Float
  if (reducedMotion || !ambientLightEnabled) {
    phase = 0.7f
    drift = 1f
  } else {
    val transition = rememberInfiniteTransition(label = "prism_backdrop")
    val animatedPhase by
      transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 32_000, easing = LinearEasing)),
        label = "prism_phase",
      )
    val animatedDrift by
      transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec =
          infiniteRepeatable(
            tween(durationMillis = 9_500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "prism_drift",
      )
    phase = animatedPhase
    drift = animatedDrift
  }

  val baseGradient =
    if (isDarkTheme) {
      listOf(Color(0xFF090A0F), Color(0xFF0F111A), Color(0xFF0B0D13))
    } else {
      listOf(Color(0xFFF6F7FB), Color(0xFFEFF1F7), Color(0xFFF4F5FA))
    }

  val irisBloom =
    if (isDarkTheme) PrismBloomIrisDark.copy(alpha = 0.16f)
    else PrismBloomIrisLight.copy(alpha = 0.11f)
  val mintBloom =
    if (isDarkTheme) PrismBloomMintDark.copy(alpha = 0.12f)
    else PrismBloomMintLight.copy(alpha = 0.10f)
  val roseBloom =
    if (isDarkTheme) PrismBloomRoseDark.copy(alpha = 0.09f)
    else PrismBloomRoseLight.copy(alpha = 0.08f)

  CompositionLocalProvider(
    LocalLiveLightState provides (if (ambientLightEnabled) liveLight else null),
    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
  ) {
    Box(
      modifier =
        modifier
          .fillMaxSize()
          .background(if (isDarkTheme) ForgeBgDark else ForgeBgLight)
          .background(Brush.verticalGradient(baseGradient))
          .observeGlobalLiveLight(liveLight),
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Top-right soft Iris prism sweep
        val c1 = Offset(w * (0.82f - 0.06f * cos(phase)), h * (0.14f + 0.04f * sin(phase)))
        val r1 = (w * 0.78f * drift).coerceAtLeast(1f)
        drawCircle(
          brush = Brush.radialGradient(listOf(irisBloom, Color.Transparent), center = c1, radius = r1),
          radius = r1,
          center = c1,
        )

        // Mid-left Seafoam Mint seasonal wash
        val c2 = Offset(w * (0.16f + 0.06f * sin(phase * 0.8f)), h * (0.44f - 0.04f * cos(phase)))
        val r2 = (w * 0.70f).coerceAtLeast(1f)
        drawCircle(
          brush = Brush.radialGradient(listOf(mintBloom, Color.Transparent), center = c2, radius = r2),
          radius = r2,
          center = c2,
        )

        // Lower-right Rose-Pearl horizon refraction
        val c3 = Offset(w * (0.76f + 0.05f * sin(phase * 0.6f)), h * (0.86f - 0.03f * sin(phase)))
        val r3 = (w * 0.66f * drift).coerceAtLeast(1f)
        drawCircle(
          brush = Brush.radialGradient(listOf(roseBloom, Color.Transparent), center = c3, radius = r3),
          radius = r3,
          center = c3,
        )

        val pointerAlpha = liveLight.intensity
        val pointerPos = liveLight.position
        if (ambientLightEnabled && pointerAlpha > 0.01f && pointerPos != Offset.Unspecified) {
          val pr = (w * 0.50f).coerceAtLeast(200f)
          drawCircle(
            brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    irisBloom.copy(alpha = (irisBloom.alpha * 1.4f) * pointerAlpha),
                    mintBloom.copy(alpha = mintBloom.alpha * pointerAlpha),
                    Color.Transparent,
                  ),
                center = pointerPos,
                radius = pr,
              ),
            radius = pr,
            center = pointerPos,
          )
        }
      }

      content()
    }
  }
}

/**
 * Spatial Frosted Glass panel with multi-stop translucent body, 1.dp specular bevel rim,
 * and delicate top-edge glass sheen. Zero muddy brown/cobalt fills.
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
  val animatedAccent by
    animateColorAsState(
      targetValue = glowColor,
      animationSpec = forgeSnappySpring(reducedMotion = reducedMotion),
      label = "glass_accent_color",
    )

  val isDark = MaterialTheme.colorScheme.background.red < 0.2f

  val fillColors =
    if (isDark) {
      listOf(
        Color(0xFF232736).copy(alpha = if (accentHighlighted) 0.78f else 0.68f),
        Color(0xFF171A24).copy(alpha = if (accentHighlighted) 0.72f else 0.62f),
        Color(0xFF11131B).copy(alpha = 0.66f),
      )
    } else {
      listOf(
        Color.White.copy(alpha = if (accentHighlighted) 0.90f else 0.84f),
        Color(0xFFFBFBFD).copy(alpha = if (accentHighlighted) 0.80f else 0.74f),
        Color(0xFFF2F4F9).copy(alpha = 0.72f),
      )
    }

  val borderColors =
    if (isDark) {
      listOf(
        Color.White.copy(alpha = if (accentHighlighted) 0.30f else 0.20f),
        if (accentHighlighted) animatedAccent.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.09f),
        Color.White.copy(alpha = 0.05f),
      )
    } else {
      listOf(
        Color.White.copy(alpha = 0.96f),
        if (accentHighlighted) animatedAccent.copy(alpha = 0.26f) else Color(0xFFCBD5E1).copy(alpha = 0.55f),
        Color(0xFF94A3B8).copy(alpha = 0.22f),
      )
    }

  val topSheen =
    if (isDark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.82f)

  Box(modifier = modifier) {
    if (isModalBackdrop) {
      Box(
        modifier =
          Modifier
            .matchParentSize()
            .clip(shape)
            .background(
              if (isDark) Color(0xFF0A0B10).copy(alpha = 0.86f)
              else Color(0xFFF7F8FC).copy(alpha = 0.90f),
            ),
      )
    }

    Surface(
      modifier =
        Modifier
          .clip(shape)
          .liveLightReactivity(
            cornerRadius = cornerRadius,
            glowColor = animatedAccent,
            isDark = isDark,
            accentHighlighted = accentHighlighted,
          ),
      shape = shape,
      color = Color.Transparent,
      border = BorderStroke(1.dp, Brush.linearGradient(borderColors)),
      tonalElevation = 0.dp,
      shadowElevation = 0.dp,
    ) {
      Box(
        modifier =
          Modifier
            .background(Brush.linearGradient(fillColors))
            .drawBehind {
              if (size.width <= 2f || size.height <= 2f) return@drawBehind
              val r = cornerRadius.toPx()
              drawRoundRect(
                brush = Brush.verticalGradient(listOf(topSheen, Color.Transparent)),
                topLeft = Offset(1f, 1f),
                size = Size((size.width - 2f).coerceAtLeast(1f), (size.height * 0.24f).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(r, r),
              )
            }
            .padding(contentPadding),
        content = {
          CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
          }
        },
      )
    }
  }
}

/**
 * Floating translucent prism glass bar for top navigation, bottom tabs, and workspace chrome.
 */
@Composable
fun FloatingGlassBarSurface(
  modifier: Modifier = Modifier,
  shape: Shape = ForgeShapeTokens.Medium,
  cornerRadius: Dp = ForgeCornerRadius.Medium,
  glowColor: Color = MaterialTheme.colorScheme.primary,
  content: @Composable BoxScope.() -> Unit,
) {
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val barFill =
    if (isDark) {
      listOf(
        Color(0xFF212533).copy(alpha = 0.86f),
        Color(0xFF151822).copy(alpha = 0.82f),
      )
    } else {
      listOf(
        Color.White.copy(alpha = 0.90f),
        Color(0xFFF5F7FC).copy(alpha = 0.84f),
      )
    }
  val barBorder =
    if (isDark) {
      listOf(
        Color.White.copy(alpha = 0.26f),
        glowColor.copy(alpha = 0.20f),
        Color.White.copy(alpha = 0.06f),
      )
    } else {
      listOf(
        Color.White.copy(alpha = 0.96f),
        Color(0xFFCBD5E1).copy(alpha = 0.52f),
        Color(0xFF94A3B8).copy(alpha = 0.20f),
      )
    }

  Surface(
    modifier =
      modifier
        .clip(shape)
        .liveLightReactivity(
          cornerRadius = cornerRadius,
          glowColor = glowColor,
          isDark = isDark,
          accentHighlighted = true,
        ),
    shape = shape,
    color = Color.Transparent,
    border = BorderStroke(1.dp, Brush.linearGradient(barBorder)),
    tonalElevation = 0.dp,
    shadowElevation = 0.dp,
  ) {
    Box(
      modifier = Modifier.background(Brush.linearGradient(barFill)),
      content = {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
          content()
        }
      },
    )
  }
}

/**
 * Refined crystal glass crest badge with soft optical ring and clean translucent core.
 */
@Composable
fun GlowingRippleOrb(
  glowColor: Color,
  isActivePulse: Boolean = true,
  size: Dp = 64.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val isDark = MaterialTheme.colorScheme.background.red < 0.2f
  val reducedMotion = LocalPrefersReducedMotion.current
  val showPulse = isActivePulse && !reducedMotion

  val breathingScale: Float
  if (showPulse) {
    val transition = rememberInfiniteTransition(label = "glass_crest_breath")
    val anim by
      transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.05f,
        animationSpec =
          infiniteRepeatable(
            tween(durationMillis = 2_800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "crest_scale",
      )
    breathingScale = anim
  } else {
    breathingScale = 1f
  }

  val coreSize = (size - 12.dp).coerceAtLeast(36.dp)
  Box(
    modifier = Modifier.size(size),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      if (this.size.minDimension <= 1f) return@Canvas
      val center = Offset(this.size.width / 2f, this.size.height / 2f)
      val haloRadius = (this.size.minDimension * 0.48f * breathingScale).coerceAtLeast(1f)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                glowColor.copy(alpha = if (isDark) 0.24f else 0.14f),
                Color.Transparent,
              ),
            center = center,
            radius = haloRadius,
          ),
        radius = haloRadius,
        center = center,
      )
      drawCircle(
        color = glowColor.copy(alpha = if (isDark) 0.22f else 0.18f),
        radius = (this.size.minDimension * 0.42f).coerceAtLeast(1f),
        center = center,
        style = Stroke(width = 1.dp.toPx()),
      )
    }

    Surface(
      shape = CircleShape,
      color =
        if (isDark) glowColor.copy(alpha = 0.16f)
        else glowColor.copy(alpha = 0.10f),
      border =
        BorderStroke(
          width = 1.dp,
          brush =
            Brush.linearGradient(
              listOf(
                Color.White.copy(alpha = if (isDark) 0.34f else 0.88f),
                glowColor.copy(alpha = 0.32f),
              ),
            ),
        ),
      modifier = Modifier.size(coreSize),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        content = content,
      )
    }
  }
}
