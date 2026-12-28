package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ForgeMotionTokens
import com.example.ui.theme.LocalPrefersReducedMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * GPU-friendly shared live light state driven by real-time pointer/touch/drag/hover events.
 * Read exclusively inside draw/graphicsLayer phases so continuous finger movement never triggers
 * Compose recomposition storms. When idle and faded out, no frame animations run.
 */
@Stable
class LiveLightState(
  private val scope: CoroutineScope,
  private val reducedMotion: Boolean,
) {
  private val positionAnim = Animatable(Offset.Unspecified, Offset.VectorConverter)
  private val intensityAnim = Animatable(0f)
  private var moveJob: Job? = null
  private var fadeJob: Job? = null

  /** Smoothed root-space light coordinates (read inside draw phase). */
  val position: Offset
    get() = positionAnim.value

  /** Current luminous intensity in 0f..1f (read inside draw phase). */
  val intensity: Float
    get() = intensityAnim.value

  fun onPointerUpdate(rootPosition: Offset, activeStrength: Float = 1f) {
    if (!rootPosition.x.isFinite() || !rootPosition.y.isFinite()) return
    val targetAlpha = activeStrength.coerceIn(0f, 1f)
    if (reducedMotion) {
      moveJob?.cancel()
      fadeJob?.cancel()
      scope.launch {
        positionAnim.snapTo(rootPosition)
        intensityAnim.snapTo(targetAlpha * 0.55f)
      }
      return
    }
    moveJob?.cancel()
    moveJob =
      scope.launch {
        if (positionAnim.value == Offset.Unspecified || intensityAnim.value < 0.04f) {
          positionAnim.snapTo(rootPosition)
        } else {
          positionAnim.animateTo(
            targetValue = rootPosition,
            animationSpec =
              spring(
                dampingRatio = ForgeMotionTokens.LIGHT_FOLLOW_DAMPING,
                stiffness = ForgeMotionTokens.LIGHT_FOLLOW_STIFFNESS,
              ),
          )
        }
      }
    fadeJob?.cancel()
    fadeJob =
      scope.launch {
        intensityAnim.animateTo(
          targetValue = targetAlpha,
          animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
        )
      }
  }

  fun onPointerRelease() {
    fadeJob?.cancel()
    if (reducedMotion) {
      scope.launch { intensityAnim.snapTo(0f) }
      return
    }
    fadeJob =
      scope.launch {
        intensityAnim.animateTo(
          targetValue = 0f,
          animationSpec =
            tween(
              durationMillis = ForgeMotionTokens.LIGHT_DECAY_MS,
              easing = FastOutSlowInEasing,
            ),
        )
      }
  }
}

val LocalLiveLightState = compositionLocalOf<LiveLightState?> { null }

/**
 * Battery-friendly ambient/touch light adaptation flag. Defaults to false for calm,
 * zero-overhead rendering; users can enable subtle live lighting anytime.
 */
val LocalAmbientLightEnabled = compositionLocalOf { false }

@Composable
fun rememberLiveLightState(): LiveLightState {
  val scope = rememberCoroutineScope()
  val reducedMotion = LocalPrefersReducedMotion.current
  return remember(scope, reducedMotion) { LiveLightState(scope = scope, reducedMotion = reducedMotion) }
}

/**
 * Installs a non-consuming pointer observer on the root canvas so every touch, drag, slide,
 * scroll, or mouse hover moves the live light field smoothly without interfering with taps or scrolls.
 * Becomes a zero-cost no-op when [LocalAmbientLightEnabled] is false.
 */
fun Modifier.observeGlobalLiveLight(state: LiveLightState): Modifier = composed {
  if (!LocalAmbientLightEnabled.current) return@composed this
  val originHolder = remember { floatArrayOf(0f, 0f) }
  this
    .onGloballyPositioned { coords ->
      val p = coords.positionInRoot()
      originHolder[0] = p.x
      originHolder[1] = p.y
    }
    .pointerInput(state) {
      awaitPointerEventScope {
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Initial)
          val firstChange = event.changes.firstOrNull { it.pressed } ?: event.changes.firstOrNull()
          val rootPosition =
            firstChange?.let {
              Offset(it.position.x + originHolder[0], it.position.y + originHolder[1])
            }
          when (event.type) {
            PointerEventType.Press -> {
              if (rootPosition != null) {
                state.onPointerUpdate(rootPosition, activeStrength = 1f)
              }
            }
            PointerEventType.Move -> {
              if (rootPosition != null) {
                val strength = if (firstChange.pressed) 1f else 0.62f
                state.onPointerUpdate(rootPosition, activeStrength = strength)
              }
            }
            PointerEventType.Enter -> {
              if (rootPosition != null) {
                state.onPointerUpdate(rootPosition, activeStrength = 0.55f)
              }
            }
            PointerEventType.Scroll -> {
              if (rootPosition != null) {
                state.onPointerUpdate(rootPosition, activeStrength = 0.72f)
              }
            }
            PointerEventType.Release,
            PointerEventType.Exit,
            -> {
              val anyPressed = event.changes.any { it.pressed }
              if (!anyPressed) {
                state.onPointerRelease()
              }
            }
            else -> Unit
          }
        }
      }
    }
}

/**
 * Renders live, GPU-accelerated touch-reactive radial lighting and directional luminous rim
 * refraction directly on a glass surface based on [LocalLiveLightState]. When no pointer is active,
 * the light gently rests at zero intensity — no hardcoded static corner glow orb.
 */
fun Modifier.liveLightReactivity(
  cornerRadius: Dp,
  glowColor: Color,
  isDark: Boolean,
  accentHighlighted: Boolean = false,
  surfaceGlowBoost: Float = 1f,
  borderGlowBoost: Float = 1f,
): Modifier = composed {
  val liveLight = LocalLiveLightState.current ?: return@composed this
  val originHolder = remember { floatArrayOf(0f, 0f) }

  this
    .onGloballyPositioned { coords ->
      val p = coords.positionInRoot()
      originHolder[0] = p.x
      originHolder[1] = p.y
    }
    .drawWithContent {
      drawContent()
      val alpha = liveLight.intensity
      val rootPos = liveLight.position
      if (alpha <= 0.008f || rootPos == Offset.Unspecified || size.width <= 2f || size.height <= 2f) {
        return@drawWithContent
      }

      val localX = rootPos.x - originHolder[0]
      val localY = rootPos.y - originHolder[1]
      val localCenter = Offset(localX, localY)

      // Smooth falloff so nearby cards subtly catch light while touched cards glow crisply.
      val maxReach = (size.maxDimension * 1.45f).coerceAtLeast(360f)
      val clampedDx = when {
        localX < 0f -> -localX
        localX > size.width -> localX - size.width
        else -> 0f
      }
      val clampedDy = when {
        localY < 0f -> -localY
        localY > size.height -> localY - size.height
        else -> 0f
      }
      val distSq = clampedDx * clampedDx + clampedDy * clampedDy
      val reachSq = maxReach * maxReach
      if (distSq >= reachSq) return@drawWithContent

      val proximity = (1f - (distSq / reachSq)).coerceIn(0f, 1f)
      val smoothProx = proximity * proximity * (3f - 2f * proximity) // smoothstep
      val effAlpha = alpha * smoothProx
      if (effAlpha <= 0.01f) return@drawWithContent

      val r = cornerRadius.toPx()
      val poolRadius = (size.maxDimension * 0.88f).coerceAtLeast(220f)
      val baseSurfacePeak =
        when {
          isDark && accentHighlighted -> 0.19f
          isDark -> 0.145f
          accentHighlighted -> 0.14f
          else -> 0.10f
        } * surfaceGlowBoost

      // Soft inner light pool that tracks the finger smoothly across the glass plane.
      drawRoundRect(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                Color.White.copy(alpha = baseSurfacePeak * 0.55f * effAlpha),
                glowColor.copy(alpha = baseSurfacePeak * effAlpha),
                Color.Transparent,
              ),
            center = localCenter,
            radius = poolRadius,
          ),
        cornerRadius = CornerRadius(r, r),
      )

      // Dynamic luminous border catching light directly toward the pointer coordinate.
      val rimPeak = (if (isDark) 0.62f else 0.50f) * borderGlowBoost * effAlpha
      val rimRadius = (size.maxDimension * 0.72f).coerceAtLeast(180f)
      drawRoundRect(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                Color.White.copy(alpha = (rimPeak * 0.92f).coerceAtMost(0.75f)),
                glowColor.copy(alpha = rimPeak * 0.85f),
                Color.Transparent,
              ),
            center = localCenter,
            radius = rimRadius,
          ),
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = 1.25.dp.toPx()),
      )
    }
}
