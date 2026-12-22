package com.example.ui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyItemScope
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

object ForgeMotionTokens {
  const val SCREEN_ENTER_FADE_MS = 230
  const val SCREEN_EXIT_FADE_MS = 170
  const val TAB_ENTER_FADE_MS = 200
  const val TAB_EXIT_FADE_MS = 140
  const val RELEASE_GLOW_MS = 260
  const val LIGHT_DECAY_MS = 460
  const val LIGHT_FOLLOW_DAMPING = 0.86f
  const val LIGHT_FOLLOW_STIFFNESS = 420f
  const val FLOW_DAMPING = 0.82f
  const val FLOW_STIFFNESS = 300f
  const val EXPAND_DAMPING = 0.80f
  const val EXPAND_STIFFNESS = 340f
  const val SCREEN_SCALE_DAMPING = 0.84f
  const val SCREEN_SCALE_STIFFNESS = 340f
  const val PRESS_DAMPING = 0.68f
  const val PRESS_STIFFNESS = 480f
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
  durationMillis: Int = ForgeMotionTokens.RELEASE_GLOW_MS,
  reducedMotion: Boolean = false,
): FiniteAnimationSpec<T> =
  if (reducedMotion) snap()
  else tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)

fun <T> forgeSpring(
  dampingRatio: Float = ForgeMotionTokens.EXPAND_DAMPING,
  stiffness: Float = ForgeMotionTokens.EXPAND_STIFFNESS,
  reducedMotion: Boolean = false,
  visibilityThreshold: T? = null,
): FiniteAnimationSpec<T> =
  if (reducedMotion) snap()
  else spring(dampingRatio = dampingRatio, stiffness = stiffness, visibilityThreshold = visibilityThreshold)

fun <T> forgeFlowSpring(
  reducedMotion: Boolean = false,
  visibilityThreshold: T? = null,
): FiniteAnimationSpec<T> =
  if (reducedMotion) snap()
  else
    spring(
      dampingRatio = ForgeMotionTokens.FLOW_DAMPING,
      stiffness = ForgeMotionTokens.FLOW_STIFFNESS,
      visibilityThreshold = visibilityThreshold,
    )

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
  else
    spring(
      dampingRatio = ForgeMotionTokens.FLOW_DAMPING,
      stiffness = ForgeMotionTokens.FLOW_STIFFNESS,
    )

fun forgeListPlacementSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<IntOffset> =
  if (reducedMotion) snap()
  else
    spring(
      dampingRatio = ForgeMotionTokens.FLOW_DAMPING,
      stiffness = ForgeMotionTokens.FLOW_STIFFNESS,
    )

fun LazyItemScope.forgeItemMotion(reducedMotion: Boolean = false): Modifier =
  Modifier.animateItem(
    fadeInSpec = forgeTween<Float>(durationMillis = 220, reducedMotion = reducedMotion),
    placementSpec = forgeListPlacementSpring(reducedMotion),
    fadeOutSpec = forgeTween<Float>(durationMillis = 160, reducedMotion = reducedMotion),
  )

fun forgeExpandEnter(reducedMotion: Boolean = false): EnterTransition =
  fadeIn(forgeTween(ForgeMotionTokens.SCREEN_ENTER_FADE_MS, reducedMotion)) +
    expandVertically(forgeSpatialSpring(reducedMotion))

fun forgeCollapseExit(reducedMotion: Boolean = false): ExitTransition =
  fadeOut(forgeTween(ForgeMotionTokens.SCREEN_EXIT_FADE_MS, reducedMotion)) +
    shrinkVertically(forgeSpatialSpring(reducedMotion))

fun forgeTabTransition(
  forward: Boolean = true,
  reducedMotion: Boolean = false,
): ContentTransform =
  if (reducedMotion) {
    fadeIn(snap()) togetherWith fadeOut(snap())
  } else {
    val enter =
      fadeIn(tween(ForgeMotionTokens.TAB_ENTER_FADE_MS, easing = FastOutSlowInEasing)) +
        scaleIn(
          initialScale = 0.975f,
          animationSpec =
            spring(
              dampingRatio = ForgeMotionTokens.FLOW_DAMPING,
              stiffness = ForgeMotionTokens.FLOW_STIFFNESS,
            ),
        ) +
        slideInHorizontally(
          animationSpec =
            spring(
              dampingRatio = ForgeMotionTokens.SCREEN_SCALE_DAMPING,
              stiffness = ForgeMotionTokens.SCREEN_SCALE_STIFFNESS,
            ),
        ) { w -> if (forward) w / 18 else -w / 18 }

    val exit =
      fadeOut(tween(ForgeMotionTokens.TAB_EXIT_FADE_MS, easing = FastOutSlowInEasing)) +
        slideOutHorizontally(
          animationSpec = tween(ForgeMotionTokens.TAB_EXIT_FADE_MS, easing = FastOutSlowInEasing),
        ) { w -> if (forward) -w / 24 else w / 24 }

    enter togetherWith exit
  }

fun forgeScreenTransition(
  forward: Boolean = true,
  reducedMotion: Boolean = false,
): ContentTransform =
  if (reducedMotion) {
    fadeIn(snap()) togetherWith fadeOut(snap())
  } else {
    val enter =
      fadeIn(tween(ForgeMotionTokens.SCREEN_ENTER_FADE_MS, easing = FastOutSlowInEasing)) +
        scaleIn(
          initialScale = 0.965f,
          animationSpec =
            spring(
              dampingRatio = ForgeMotionTokens.SCREEN_SCALE_DAMPING,
              stiffness = ForgeMotionTokens.SCREEN_SCALE_STIFFNESS,
            ),
        ) +
        slideInHorizontally(
          animationSpec =
            spring(
              dampingRatio = ForgeMotionTokens.FLOW_DAMPING,
              stiffness = ForgeMotionTokens.FLOW_STIFFNESS,
            ),
        ) { w -> if (forward) w / 14 else -w / 14 }

    val exit =
      fadeOut(tween(ForgeMotionTokens.SCREEN_EXIT_FADE_MS, easing = FastOutSlowInEasing)) +
        slideOutHorizontally(
          animationSpec = tween(ForgeMotionTokens.SCREEN_EXIT_FADE_MS, easing = FastOutSlowInEasing),
        ) { w -> if (forward) -w / 18 else w / 18 }

    enter togetherWith exit
  }

fun Modifier.forgeAnimateSize(): Modifier = composed {
  val reducedMotion = LocalPrefersReducedMotion.current
  this.animateContentSize(animationSpec = forgeSpatialSpring(reducedMotion))
}

fun Modifier.forgePressScale(
  interactionSource: MutableInteractionSource,
  enabled: Boolean = true,
  pressedScale: Float = 0.97f,
): Modifier = composed {
  val reducedMotion = LocalPrefersReducedMotion.current
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (enabled && isPressed && !reducedMotion) pressedScale else 1f,
      animationSpec =
        forgeSpring(
          dampingRatio = ForgeMotionTokens.PRESS_DAMPING,
          stiffness = ForgeMotionTokens.PRESS_STIFFNESS,
          reducedMotion = reducedMotion,
        ),
      label = "forge_press_scale",
    )
  this.graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}
