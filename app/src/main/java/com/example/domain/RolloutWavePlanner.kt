package com.example.domain

import com.example.data.model.RolloutSlab

enum class RolloutWavePlan(
  val label: String,
  val subtitle: String,
  val endPercents: List<Int>,
) {
  CANARY("Canary", "5% → 25% → 50% → 100%", listOf(5, 25, 50, 100)),
  STANDARD("Standard", "10% → 25% → 50% → 100%", listOf(10, 25, 50, 100)),
  FAST("Fast", "25% → 50% → 100%", listOf(25, 50, 100)),
  HOLD("Hold", "0% paused wave", listOf(0)),
}

/**
 * Pure, deterministic Phase 3 Rollout Wave Planner helpers for Developer Studio.
 */
object RolloutWavePlanner {

  fun currentEndPercent(slab: RolloutSlab): Int =
    slab.endPercent.coerceIn(0, 100)

  fun activeWaveStepLabel(plan: RolloutWavePlan, slab: RolloutSlab): String {
    val end = currentEndPercent(slab)
    if (plan == RolloutWavePlan.HOLD || end == 0) return "Held at 0%"
    val idx = plan.endPercents.indexOfFirst { end <= it }
    return if (idx == -1) "Complete (100%)"
    else "Wave ${idx + 1}/${plan.endPercents.size} ($end%)"
  }

  fun nextWaveSlab(plan: RolloutWavePlan, slab: RolloutSlab): RolloutSlab? {
    if (plan == RolloutWavePlan.HOLD) return RolloutSlab(0, 0)
    val currentEnd = currentEndPercent(slab)
    val nextEnd = plan.endPercents.firstOrNull { it > currentEnd } ?: return null
    return RolloutSlab(0, nextEnd)
  }

  fun waveProgressFraction(slab: RolloutSlab): Float =
    (currentEndPercent(slab) / 100f).coerceIn(0f, 1f)

  fun formatWaveSchedule(
    plan: RolloutWavePlan,
    releaseLabel: String,
    currentSlab: RolloutSlab,
  ): String =
    buildString {
      appendLine("NextOS Rollout Wave Plan — ${plan.label}")
      appendLine("Target: $releaseLabel")
      appendLine("Current Slab: ${currentSlab.startPercent}%–${currentSlab.endPercent}%")
      appendLine("Status: ${activeWaveStepLabel(plan, currentSlab)}")
      append("Waves: ${plan.subtitle}")
    }
}
