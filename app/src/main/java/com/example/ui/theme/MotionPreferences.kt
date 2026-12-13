package com.example.ui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize

object ForgeMotionTokens {
  const val FAST_MS = 160
  const val STANDARD_MS = 220
  const val EMPHASIZED_MS = 270
}

val LocalPrefersReducedMotion = compositionLocalOf { false }

@Composable
fun rememberPrefersReducedMotion(): Boolean {
  val context = LocalContext.current
  val resolver = context.contentResolver

  fun readScale(): Boolean {
    val animatorScale =
      runCatching {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
      }.getOrDefault(1f)
    val transitionScale =
      runCatching {
        Settings.Global.getFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f)
      }.getOrDefault(1f)
    return animatorScale <= 0f || transitionScale <= 0f
  }

  var prefersReduced by remember { mutableStateOf(readScale()) }

  DisposableEffect(resolver) {
    val observer =
      object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
          prefersReduced = readScale()
        }
      }
    runCatching {
      resolver.registerContentObserver(
        Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
        false,
        observer,
      )
      resolver.registerContentObserver(
        Settings.Global.getUriFor(Settings.Global.TRANSITION_ANIMATION_SCALE),
        false,
        observer,
      )
    }
    onDispose {
      runCatching { resolver.unregisterContentObserver(observer) }
    }
  }

  return prefersReduced
}

fun <T> forgeTween(
  durationMillis: Int = ForgeMotionTokens.STANDARD_MS,
  reducedMotion: Boolean = false,
): FiniteAnimationSpec<T> =
  if (reducedMotion) snap()
  else tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)

fun <T> forgeSpring(
  dampingRatio: Float = 0.78f,
  stiffness: Float = Spring.StiffnessMediumLow,
  reducedMotion: Boolean = false,
  visibilityThreshold: T? = null,
): FiniteAnimationSpec<T> =
  if (reducedMotion) snap()
  else spring(dampingRatio = dampingRatio, stiffness = stiffness, visibilityThreshold = visibilityThreshold)

fun <T> forgeSnappySpring(
  reducedMotion: Boolean = false,
  visibilityThreshold: T? = null,
): FiniteAnimationSpec<T> =
  if (reducedMotion) snap()
  else
    spring(
      dampingRatio = Spring.DampingRatioNoBouncy,
      stiffness = Spring.StiffnessMedium,
      visibilityThreshold = visibilityThreshold,
    )

fun forgeSpatialSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<IntSize> =
  if (reducedMotion) snap()
  else spring(dampingRatio = 0.84f, stiffness = 420f)

fun Modifier.forgeAnimateSize(): Modifier = composed {
  val reducedMotion = LocalPrefersReducedMotion.current
  this.animateContentSize(animationSpec = forgeSpatialSpring(reducedMotion))
}

fun Modifier.forgePressScale(
  interactionSource: MutableInteractionSource,
  enabled: Boolean = true,
  pressedScale: Float = 0.978f,
): Modifier = composed {
  val reducedMotion = LocalPrefersReducedMotion.current
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (enabled && isPressed && !reducedMotion) pressedScale else 1f,
      animationSpec =
        forgeSpring(
          dampingRatio = 0.68f,
          stiffness = Spring.StiffnessMedium,
          reducedMotion = reducedMotion,
        ),
      label = "forge_press_scale",
    )
  this.graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}
