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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanPrimaryDark
import com.example.ui.theme.CyanPrimaryLight
import com.example.ui.theme.ForgeBgDark
import com.example.ui.theme.ForgeBgLight
import com.example.ui.theme.ForgeCornerRadius
import com.example.ui.theme.ForgeMotionTokens
import com.example.ui.theme.ForgeShapeTokens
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
 * translucent layering on older Android releases. Applied ONLY to backdrop/halo layers.
 */
fun Modifier.forgeLiveBlur(radius: Dp): Modifier =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.dp) {
    this.blur(radius = radius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
  } else {
    this
  }

/**
 * Responsive glowy tactile interaction modifier for every interactive control across OTA Forge:
 * - Tracks press/hover/focus via [interactionSource] + non-consuming pointer coordinates.
 * - On press down: animates scale to 0.97f with spring(0.65f, 500f) + subtle haptic feedback.
 * - Animates border rim alpha from 0.20f to 0.55f + radial accent glow around tap/focus point,
 *   fading smoothly on release with tween(220, FastOutSlowInEasing).
 * - Renders persistent ambient accent glow when [isSelected] is true.
 */
fun Modifier.glowyInteractive(
  interactionSource: MutableInteractionSource,
  shape: Shape = ForgeShapeTokens.Small,
  cornerRadius: Dp = ForgeCornerRadius.Small,
  glowColor: Color? = null,
  isSelected: Boolean = false,
  enabled: Boolean = true,
  isPrimaryAction: Boolean = false,
  pressedScale: Float = 0.97f,
): Modifier = composed {
  val reducedMotion = LocalPrefersReducedMotion.current
  val haptics = LocalHapticFeedback.current
  val resolvedGlow = glowColor ?: MaterialTheme.colorScheme.primary
  val isPressed by interactionSource.collectIsPressedAsState()
  val isHovered by interactionSource.collectIsHoveredAsState()
  val isFocused by interactionSource.collectIsFocusedAsState()
  var touchOffset by remember { mutableStateOf<Offset?>(null) }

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
      label = "glowy_scale",
    )

  val pressOffsetY by
    animateFloatAsState(
      targetValue = if (enabled && isPressed && !reducedMotion) 2f else 0f,
      animationSpec =
        if (reducedMotion) tween(0)
        else
          spring(
            dampingRatio = ForgeMotionTokens.PRESS_DAMPING,
            stiffness = ForgeMotionTokens.PRESS_STIFFNESS,
          ),
      label = "glowy_press_depth",
    )

  val targetInteractionGlow =
    when {
      !enabled -> 0f
      isPressed -> 1f
      isFocused -> 0.72f
      isHovered -> 0.48f
      else -> 0f
    }
  val interactionGlow by
    animateFloatAsState(
      targetValue = targetInteractionGlow,
      animationSpec =
        if (reducedMotion) tween(0)
        else if (isPressed) spring(dampingRatio = 0.78f, stiffness = 540f)
        else tween(durationMillis = ForgeMotionTokens.RELEASE_GLOW_MS, easing = FastOutSlowInEasing),
      label = "glowy_touch_alpha",
    )

  val selectedGlow by
    animateFloatAsState(
      targetValue = if (isSelected) 1f else 0f,
      animationSpec =
        if (reducedMotion) tween(0)
        else tween(durationMillis = ForgeMotionTokens.RELEASE_GLOW_MS, easing = FastOutSlowInEasing),
      label = "glowy_selected_alpha",
    )

  val borderAlpha by
    animateFloatAsState(
      targetValue =
        when {
          !enabled -> 0.10f
          isPressed || isFocused -> 0.62f
          isSelected -> 0.48f
          isHovered -> 0.36f
          else -> 0.20f
        },
      animationSpec =
        if (reducedMotion) tween(0)
        else tween(durationMillis = ForgeMotionTokens.RELEASE_GLOW_MS, easing = FastOutSlowInEasing),
      label = "glowy_border_alpha",
    )

  this
    .graphicsLayer {
      scaleX = scale
      scaleY = scale
      translationY = pressOffsetY
    }
    .pointerInput(enabled) {
      if (!enabled) return@pointerInput
      awaitPointerEventScope {
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Initial)
          val change = event.changes.firstOrNull { it.pressed } ?: event.changes.firstOrNull()
          when (event.type) {
            PointerEventType.Press,
            PointerEventType.Move,
            PointerEventType.Enter,
            -> {
              if (change != null) touchOffset = change.position
            }
            else -> Unit
          }
        }
      }
    }
    .drawBehind {
      if (size.width <= 1f || size.height <= 1f) return@drawBehind
      val radiusPx = cornerRadius.toPx()
      if (selectedGlow > 0.01f) {
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val haloRadius = (size.maxDimension * 0.85f).coerceAtLeast(1f)
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(resolvedGlow.copy(alpha = 0.22f * selectedGlow), Color.Transparent),
              center = center,
              radius = haloRadius,
            ),
          radius = haloRadius,
          center = center,
        )
      }
      if (interactionGlow > 0.01f) {
        val center = touchOffset ?: Offset(size.width * 0.5f, size.height * 0.5f)
        val touchRadius = (size.maxDimension * 0.90f).coerceAtLeast(1f)
        drawCircle(
          brush =
            Brush.radialGradient(
              colors =
                listOf(
                  resolvedGlow.copy(alpha = 0.30f * interactionGlow),
                  resolvedGlow.copy(alpha = 0.10f * interactionGlow),
                  Color.Transparent,
                ),
              center = center,
              radius = touchRadius,
            ),
          radius = touchRadius,
          center = center,
        )
      }
      val rimStroke = if (isPressed || isSelected) 1.35.dp.toPx() else 1.dp.toPx()
      if (borderAlpha > 0.01f && (interactionGlow > 0.01f || selectedGlow > 0.01f)) {
        drawRoundRect(
          brush =
            Brush.linearGradient(
              colors =
                listOf(
                  resolvedGlow.copy(alpha = borderAlpha),
                  Color.White.copy(alpha = (borderAlpha * 0.65f).coerceAtMost(0.45f)),
                  resolvedGlow.copy(alpha = borderAlpha * 0.55f),
                ),
            ),
          cornerRadius = CornerRadius(radiusPx, radiusPx),
          style = Stroke(width = rimStroke),
        )
      }
    }
    .drawWithContent {
      drawContent()
      if (interactionGlow > 0.01f && size.width > 1f && size.height > 1f) {
        val center = touchOffset ?: Offset(size.width * 0.5f, size.height * 0.5f)
        val innerRadius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
        drawRect(
          brush =
            Brush.radialGradient(
              colors =
                listOf(
                  Color.White.copy(alpha = 0.14f * interactionGlow),
                  resolvedGlow.copy(alpha = 0.12f * interactionGlow),
                  Color.Transparent,
                ),
              center = center,
              radius = innerRadius,
            ),
        )
      }
    }
    .clip(shape)
}

/**
 * Uncluttered full-bleed base canvas (#070B14 dark, #F4F7FC light) with subtle live-blurred
 * ambient radial light washes layered cleanly behind foreground content.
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
  val pulse: Float
  if (reducedMotion || !ambientLightEnabled) {
    phase = 0.65f
    pulse = 1f
  } else {
    val transition = rememberInfiniteTransition(label = "liquid_backdrop")
    val animatedPhase by
      transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 28_000, easing = LinearEasing)),
        label = "aurora_phase",
      )
    val animatedPulse by
      transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec =
          infiniteRepeatable(
            tween(durationMillis = 8_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "aurora_pulse",
      )
    phase = animatedPhase
    pulse = animatedPulse
  }

  val baseTop = if (isDarkTheme) ForgeBgDark else ForgeBgLight
  val baseBottom = if (isDarkTheme) Color(0xFF0A1120) else Color(0xFFFFFFFF)
  val cyanOrb =
    if (isDarkTheme) CyanPrimaryDark.copy(alpha = 0.13f) else CyanPrimaryLight.copy(alpha = 0.085f)
  val indigoOrb =
    if (isDarkTheme) IndigoSecondaryDark.copy(alpha = 0.12f) else IndigoSecondaryLight.copy(alpha = 0.07f)
  val violetOrb =
    if (isDarkTheme) StatusViolet.copy(alpha = 0.07f) else StatusViolet.copy(alpha = 0.04f)
  val emeraldOrb =
    if (isDarkTheme) StatusEmerald.copy(alpha = 0.07f) else StatusEmerald.copy(alpha = 0.04f)
  val pointerOrbPrimary =
    if (isDarkTheme) CyanPrimaryDark.copy(alpha = 0.20f) else CyanPrimaryLight.copy(alpha = 0.12f)
  val pointerOrbSecondary =
    if (isDarkTheme) IndigoSecondaryDark.copy(alpha = 0.12f) else IndigoSecondaryLight.copy(alpha = 0.07f)

  CompositionLocalProvider(
    LocalLiveLightState provides (if (ambientLightEnabled) liveLight else null),
    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
  ) {
    Box(
      modifier =
        modifier
          .fillMaxSize()
          .background(Brush.verticalGradient(colors = listOf(baseTop, baseBottom)))
          .observeGlobalLiveLight(liveLight),
    ) {
      // Hardware-blurred ambient + live pointer-reactive radial light washes (isolated to backdrop layer)
      Canvas(modifier = Modifier.fillMaxSize().forgeLiveBlur(42.dp)) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Gentle atmospheric washes
        val r1 = (w * 0.72f * pulse).coerceAtLeast(1f)
        val c1 = Offset(w * (0.20f + 0.07f * cos(phase)), h * (0.16f + 0.04f * sin(phase)))
        drawCircle(
          brush = Brush.radialGradient(colors = listOf(cyanOrb, Color.Transparent), center = c1, radius = r1),
          radius = r1,
          center = c1,
        )

        val r2 = (w * 0.66f).coerceAtLeast(1f)
        val c2 = Offset(w * (0.84f - 0.06f * sin(phase)), h * (0.36f + 0.05f * cos(phase)))
        drawCircle(
          brush = Brush.radialGradient(colors = listOf(indigoOrb, Color.Transparent), center = c2, radius = r2),
          radius = r2,
          center = c2,
        )

        val r3 = (w * 0.60f * pulse).coerceAtLeast(1f)
        val c3 = Offset(w * (0.26f + 0.07f * sin(phase * 0.7f)), h * (0.78f - 0.04f * cos(phase)))
        drawCircle(
          brush = Brush.radialGradient(colors = listOf(emeraldOrb, Color.Transparent), center = c3, radius = r3),
          radius = r3,
          center = c3,
        )

        val r4 = (w * 0.52f).coerceAtLeast(1f)
        val c4 = Offset(w * (0.78f + 0.05f * cos(phase)), h * (0.88f + 0.03f * sin(phase)))
        drawCircle(
          brush = Brush.radialGradient(colors = listOf(violetOrb, Color.Transparent), center = c4, radius = r4),
          radius = r4,
          center = c4,
        )

        // Real-time touch/drag/hover light orb smoothly gliding behind glass surfaces
        val pointerAlpha = liveLight.intensity
        val pointerPos = liveLight.position
        if (pointerAlpha > 0.01f && pointerPos != Offset.Unspecified) {
          val pr1 = (w * 0.58f).coerceAtLeast(240f)
          drawCircle(
            brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    pointerOrbPrimary.copy(alpha = pointerOrbPrimary.alpha * pointerAlpha),
                    pointerOrbSecondary.copy(alpha = pointerOrbSecondary.alpha * pointerAlpha),
                    Color.Transparent,
                  ),
                center = pointerPos,
                radius = pr1,
              ),
            radius = pr1,
            center = pointerPos,
          )
        }
      }

      content()
    }
  }
}

/**
 * Clear Translucent Glass surface system:
 * - Multi-stop translucent gradient fill (alpha 0.10f..0.22f dark; 0.55f..0.78f light)
 * - Crisp 1.dp luminous rim border (white 0.32f top-left to white 0.06f bottom-right)
 * - Soft ambient radial light wash behind highlighted cards without muddying contrast.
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
  val animatedGlow by
    animateColorAsState(
      targetValue = glowColor,
      animationSpec = forgeSnappySpring(reducedMotion = reducedMotion),
      label = "glass_glow_color",
    )

  val isDark = MaterialTheme.colorScheme.background.red < 0.2f

  val fillTop =
    if (isDark) Color(0xFFD0E4FF).copy(alpha = if (accentHighlighted) 0.23f else 0.17f)
    else Color.White.copy(alpha = 0.90f)
  val fillMid =
    if (isDark) Color(0xFF476999).copy(alpha = if (accentHighlighted) 0.16f else 0.12f)
    else Color(0xFFF5F9FF).copy(alpha = 0.78f)
  val fillBottom =
    if (isDark) Color(0xFF14243D).copy(alpha = 0.14f)
    else Color(0xFFE7EFFC).copy(alpha = 0.68f)

  val rimTopLeft =
    if (accentHighlighted) {
      Color.White.copy(alpha = if (isDark) 0.42f else 0.92f)
    } else {
      Color.White.copy(alpha = if (isDark) 0.34f else 0.86f)
    }
  val rimMid =
    if (accentHighlighted) animatedGlow.copy(alpha = if (isDark) 0.50f else 0.40f)
    else Color.White.copy(alpha = if (isDark) 0.16f else 0.46f)
  val rimBottomRight =
    if (accentHighlighted) animatedGlow.copy(alpha = if (isDark) 0.22f else 0.18f)
    else Color.White.copy(alpha = if (isDark) 0.08f else 0.28f)

  val topSheenColor =
    if (isDark) Color.White.copy(alpha = 0.10f)
    else Color.White.copy(alpha = 0.68f)

  Box(modifier = modifier) {
    if (isModalBackdrop) {
      Box(
        modifier =
          Modifier
            .matchParentSize()
            .clip(shape)
            .background(
              if (isDark) ForgeBgDark.copy(alpha = 0.76f)
              else ForgeBgLight.copy(alpha = 0.84f),
            ),
      )
    }

    if (accentHighlighted) {
      Box(
        modifier =
          Modifier
            .matchParentSize()
            .padding(4.dp)
            .forgeLiveBlur(14.dp)
            .clip(shape)
            .drawBehind {
              if (size.width <= 1f || size.height <= 1f) return@drawBehind
              val haloRadius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
              drawRect(
                brush =
                  Brush.radialGradient(
                    colors =
                      listOf(
                        animatedGlow.copy(alpha = if (isDark) 0.12f else 0.07f),
                        Color.Transparent,
                      ),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = haloRadius,
                  ),
              )
            },
      )
    }

    Surface(
      modifier =
        Modifier
          .clip(shape)
          .liveLightReactivity(
            cornerRadius = cornerRadius,
            glowColor = animatedGlow,
            isDark = isDark,
            accentHighlighted = accentHighlighted,
          ),
      shape = shape,
      color = Color.Transparent,
      border =
        BorderStroke(
          width = 1.dp,
          brush = Brush.linearGradient(colors = listOf(rimTopLeft, rimMid, rimBottomRight)),
        ),
      tonalElevation = 0.dp,
    ) {
      Box(
        modifier =
          Modifier
            .background(brush = Brush.linearGradient(colors = listOf(fillTop, fillMid, fillBottom)))
            .drawBehind {
              if (size.width <= 2f || size.height <= 2f) return@drawBehind
              val r = cornerRadius.toPx()
              drawRoundRect(
                brush = Brush.verticalGradient(colors = listOf(topSheenColor, Color.Transparent)),
                topLeft = Offset(1f, 1f),
                size = Size((size.width - 2f).coerceAtLeast(1f), (size.height * 0.22f).coerceAtLeast(1f)),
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
 * Floating translucent glass chrome surface for top app bars, bottom navigation pills,
 * and navigation rails, combining soft frosted readability with live touch-reactive refraction.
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
  val fillTop =
    if (isDark) Color(0xFFC2DCFF).copy(alpha = 0.19f)
    else Color.White.copy(alpha = 0.82f)
  val fillMid =
    if (isDark) Color(0xFF4C6B99).copy(alpha = 0.14f)
    else Color(0xFFF6FAFF).copy(alpha = 0.72f)
  val fillBottom =
    if (isDark) Color(0xFF1D3050).copy(alpha = 0.11f)
    else Color(0xFFEAF2FC).copy(alpha = 0.62f)

  Box(modifier = modifier) {
    // Blurred luminous backing halo (never blurs foreground labels/icons)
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
                    glowColor.copy(alpha = if (isDark) 0.13f else 0.07f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = if (isDark) 0.10f else 0.05f),
                    glowColor.copy(alpha = if (isDark) 0.12f else 0.06f),
                  ),
              ),
            shape = shape,
          ),
    )

    // Subtle frosted readability tint so scrolling text under floating nav stays clean
    Box(
      modifier =
        Modifier
          .matchParentSize()
          .clip(shape)
          .background(
            if (isDark) ForgeBgDark.copy(alpha = 0.62f)
            else ForgeBgLight.copy(alpha = 0.72f),
          ),
    )

    Surface(
      modifier =
        Modifier
          .clip(shape)
          .liveLightReactivity(
            cornerRadius = cornerRadius,
            glowColor = glowColor,
            isDark = isDark,
            accentHighlighted = true,
            surfaceGlowBoost = 0.9f,
            borderGlowBoost = 1.15f,
          ),
      shape = shape,
      color = Color.Transparent,
      border =
        BorderStroke(
          width = 1.dp,
          brush =
            Brush.linearGradient(
              colors =
                listOf(
                  Color.White.copy(alpha = if (isDark) 0.28f else 0.78f),
                  glowColor.copy(alpha = if (isDark) 0.20f else 0.18f),
                  Color.White.copy(alpha = if (isDark) 0.06f else 0.24f),
                ),
            ),
        ),
      tonalElevation = 0.dp,
    ) {
      Box(
        modifier =
          Modifier.background(Brush.linearGradient(colors = listOf(fillTop, fillMid, fillBottom))),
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
 * Geometric translucent glow emblem orb with smooth live ripple rings,
 * respecting system reduced-motion preferences and strictly sizing to [size].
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
      if (this.size.minDimension <= 1f) return@Canvas
      val center = Offset(this.size.width / 2f, this.size.height / 2f)
      val baseRadius = (this.size.minDimension * 0.36f).coerceAtLeast(1f)
      val maxExtra = (this.size.minDimension * 0.25f).coerceAtLeast(0f)
      val outerRadius = (baseRadius + maxExtra).coerceAtLeast(1f)

      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(glowColor.copy(alpha = 0.32f), Color.Transparent),
            center = center,
            radius = outerRadius,
          ),
        radius = outerRadius,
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

    val coreSize = (size - 16.dp).coerceAtLeast(32.dp)
    Surface(
      shape = RoundedCornerShape(ForgeCornerRadius.ExtraSmall),
      color = glowColor.copy(alpha = 0.18f),
      border =
        BorderStroke(
          width = 1.dp,
          brush =
            Brush.linearGradient(
              colors = listOf(Color.White.copy(alpha = 0.36f), glowColor.copy(alpha = 0.32f)),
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
