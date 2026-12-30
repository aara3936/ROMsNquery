package com.example

import com.example.data.model.RolloutSlab
import com.example.domain.RolloutWavePlan
import com.example.domain.RolloutWavePlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RolloutWavePlannerTest {

  @Test
  fun nextWaveSlab_advancesThroughCanarySteps() {
    assertEquals(RolloutSlab(0, 5), RolloutWavePlanner.nextWaveSlab(RolloutWavePlan.CANARY, RolloutSlab(0, 0)))
    assertEquals(RolloutSlab(0, 25), RolloutWavePlanner.nextWaveSlab(RolloutWavePlan.CANARY, RolloutSlab(0, 5)))
    assertEquals(RolloutSlab(0, 50), RolloutWavePlanner.nextWaveSlab(RolloutWavePlan.CANARY, RolloutSlab(0, 25)))
    assertEquals(RolloutSlab(0, 100), RolloutWavePlanner.nextWaveSlab(RolloutWavePlan.CANARY, RolloutSlab(0, 50)))
    assertNull(RolloutWavePlanner.nextWaveSlab(RolloutWavePlan.CANARY, RolloutSlab(0, 100)))
  }

  @Test
  fun holdPlan_alwaysReturnsZeroPercentSlab() {
    assertEquals(RolloutSlab(0, 0), RolloutWavePlanner.nextWaveSlab(RolloutWavePlan.HOLD, RolloutSlab(0, 50)))
    assertEquals("Held at 0%", RolloutWavePlanner.activeWaveStepLabel(RolloutWavePlan.HOLD, RolloutSlab(0, 50)))
  }

  @Test
  fun waveLabelsAndSchedule_formatClearly() {
    assertEquals("Wave 2/4 (25%)", RolloutWavePlanner.activeWaveStepLabel(RolloutWavePlan.CANARY, RolloutSlab(0, 25)))
    val schedule = RolloutWavePlanner.formatWaveSchedule(
      plan = RolloutWavePlan.STANDARD,
      releaseLabel = "device1/GLOBAL",
      currentSlab = RolloutSlab(0, 10),
    )
    assertTrue(schedule.contains("NextOS Rollout Wave Plan — Standard"))
    assertTrue(schedule.contains("device1/GLOBAL"))
    assertTrue(schedule.contains("10% → 25% → 50% → 100%"))
  }

  @Test
  fun waveProgressFraction_clampsSafely() {
    assertEquals(0f, RolloutWavePlanner.waveProgressFraction(RolloutSlab(0, -10)), 0.001f)
    assertEquals(1f, RolloutWavePlanner.waveProgressFraction(RolloutSlab(0, 150)), 0.001f)
    assertEquals(0.25f, RolloutWavePlanner.waveProgressFraction(RolloutSlab(0, 25)), 0.001f)
  }
}
