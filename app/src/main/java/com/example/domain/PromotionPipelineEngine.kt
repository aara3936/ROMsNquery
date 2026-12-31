package com.example.domain

import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.PromotionPipeline
import com.example.data.model.PromotionPipelineMode
import com.example.data.model.PromotionStageStep
import com.example.data.model.ReleaseChannel
import com.example.data.model.ReleaseStatus
import com.example.data.model.RolloutSlab
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ResolvedPipelineStep(
  val step: PromotionStageStep,
  val index: Int,
  val activatesAtMillis: Long?,
  val activatesAtIso: String,
  val isCompleted: Boolean,
  val isActive: Boolean,
)

data class EffectivePipelineState(
  val isPipelineActive: Boolean,
  val isWaitingForFirstStep: Boolean,
  val effectiveChannel: ReleaseChannel,
  val effectiveSlab: RolloutSlab,
  val currentStepIndex: Int,
  val currentStep: ResolvedPipelineStep?,
  val nextStep: ResolvedPipelineStep?,
  val resolvedSteps: List<ResolvedPipelineStep>,
  val summary: String,
  val countdownLabel: String?,
)

enum class ReadinessGrade(val label: String) {
  READY("READY"),
  CAUTION("CAUTION"),
  BLOCKED("BLOCKED"),
}

data class ReadinessCheckItem(
  val label: String,
  val points: Int,
  val maxPoints: Int,
  val passed: Boolean,
  val detail: String,
)

data class ReleaseReadinessReport(
  val score: Int,
  val grade: ReadinessGrade,
  val summary: String,
  val checks: List<ReadinessCheckItem>,
)

/**
 * Intelligent single-release promotion engine.
 * Lets release engineers author ONE build and automatically progress it across
 * Closed Beta -> Early Access -> Stable (or Direct-to-Stable / custom order)
 * with scheduled batch expansions—eliminating manual delete/re-create cycles.
 */
object PromotionPipelineEngine {

  private const val MS_PER_HOUR = 3_600_000L

  fun buildPresetSteps(
    mode: PromotionPipelineMode,
    soakDaysPerWave: Int = 2,
  ): List<PromotionStageStep> {
    val safeSoakHours = (soakDaysPerWave.coerceIn(1, 14)) * 24
    return when (mode) {
      PromotionPipelineMode.FULL_THREE_TRACK ->
        listOf(
          PromotionStageStep(
            id = "step_beta_canary",
            channel = ReleaseChannel.BETA,
            slab = RolloutSlab(0, 10),
            offsetHours = 0,
            label = "Closed Beta (0–10%)",
          ),
          PromotionStageStep(
            id = "step_early_access",
            channel = ReleaseChannel.STAGED,
            slab = RolloutSlab(0, 25),
            offsetHours = safeSoakHours,
            label = "Early Access (0–25%)",
          ),
          PromotionStageStep(
            id = "step_stable_canary",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab(0, 5),
            offsetHours = safeSoakHours * 2,
            label = "Stable Canary (0–5%)",
          ),
          PromotionStageStep(
            id = "step_stable_w1",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab(0, 25),
            offsetHours = safeSoakHours * 3,
            label = "Stable Wave 1 (0–25%)",
          ),
          PromotionStageStep(
            id = "step_stable_w2",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab(0, 50),
            offsetHours = safeSoakHours * 4,
            label = "Stable Wave 2 (0–50%)",
          ),
          PromotionStageStep(
            id = "step_stable_full",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab.FULL_0_100,
            offsetHours = safeSoakHours * 5,
            label = "Stable Full (0–100%)",
          ),
        )

      PromotionPipelineMode.EA_TO_STABLE ->
        listOf(
          PromotionStageStep(
            id = "step_early_access",
            channel = ReleaseChannel.STAGED,
            slab = RolloutSlab(0, 25),
            offsetHours = 0,
            label = "Early Access (0–25%)",
          ),
          PromotionStageStep(
            id = "step_stable_w1",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab(0, 25),
            offsetHours = safeSoakHours,
            label = "Stable Wave 1 (0–25%)",
          ),
          PromotionStageStep(
            id = "step_stable_w2",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab(0, 50),
            offsetHours = safeSoakHours * 2,
            label = "Stable Wave 2 (0–50%)",
          ),
          PromotionStageStep(
            id = "step_stable_full",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab.FULL_0_100,
            offsetHours = safeSoakHours * 3,
            label = "Stable Full (0–100%)",
          ),
        )

      PromotionPipelineMode.BETA_TO_STABLE ->
        listOf(
          PromotionStageStep(
            id = "step_beta_canary",
            channel = ReleaseChannel.BETA,
            slab = RolloutSlab(0, 10),
            offsetHours = 0,
            label = "Closed Beta (0–10%)",
          ),
          PromotionStageStep(
            id = "step_stable_w1",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab(0, 25),
            offsetHours = safeSoakHours,
            label = "Stable Wave 1 (0–25%)",
          ),
          PromotionStageStep(
            id = "step_stable_full",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab.FULL_0_100,
            offsetHours = safeSoakHours * 2,
            label = "Stable Full (0–100%)",
          ),
        )

      PromotionPipelineMode.DIRECT_STABLE ->
        listOf(
          PromotionStageStep(
            id = "step_stable_canary",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab(0, 5),
            offsetHours = 0,
            label = "Stable Canary (0–5%)",
          ),
          PromotionStageStep(
            id = "step_stable_w1",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab(0, 25),
            offsetHours = safeSoakHours.coerceAtLeast(24),
            label = "Stable Wave 1 (0–25%)",
          ),
          PromotionStageStep(
            id = "step_stable_w2",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab(0, 50),
            offsetHours = safeSoakHours * 2,
            label = "Stable Wave 2 (0–50%)",
          ),
          PromotionStageStep(
            id = "step_stable_full",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab.FULL_0_100,
            offsetHours = safeSoakHours * 3,
            label = "Stable Full (0–100%)",
          ),
        )

      PromotionPipelineMode.CUSTOM ->
        listOf(
          PromotionStageStep(
            id = "step_custom_1",
            channel = ReleaseChannel.BETA,
            slab = RolloutSlab(0, 10),
            offsetHours = 0,
            label = "Closed Beta (0–10%)",
          ),
          PromotionStageStep(
            id = "step_custom_2",
            channel = ReleaseChannel.STAGED,
            slab = RolloutSlab(0, 25),
            offsetHours = safeSoakHours,
            label = "Early Access (0–25%)",
          ),
          PromotionStageStep(
            id = "step_custom_3",
            channel = ReleaseChannel.STABLE,
            slab = RolloutSlab.FULL_0_100,
            offsetHours = safeSoakHours * 2,
            label = "Stable Full (0–100%)",
          ),
        )
    }
  }

  /**
   * Determines whether a device subscribed to [deviceChannel] is allowed to receive
   * an update currently promoted to [releaseChannel].
   * Testers on earlier tracks (Canary/Beta) can seamlessly receive higher-stability
   * builds (Early Access / Stable), whereas Stable devices wait until the pipeline
   * graduates to Stable.
   */
  fun isChannelCompatible(
    releaseChannel: ReleaseChannel,
    deviceChannel: ReleaseChannel,
    pipelineEnabled: Boolean,
  ): Boolean {
    if (!pipelineEnabled) return releaseChannel == deviceChannel
    if (releaseChannel == deviceChannel) return true
    if (releaseChannel == ReleaseChannel.HOTFIX) return true
    return stabilityRank(releaseChannel) >= stabilityRank(deviceChannel)
  }

  private fun stabilityRank(channel: ReleaseChannel): Int =
    when (channel) {
      ReleaseChannel.CANARY -> 0
      ReleaseChannel.CB, ReleaseChannel.BETA -> 1
      ReleaseChannel.STAGED -> 2
      ReleaseChannel.STABLE -> 3
      ReleaseChannel.HOTFIX -> 4
    }

  fun resolveEffectiveState(
    release: OtaRelease,
    evaluationTimeMillis: Long = System.currentTimeMillis(),
  ): EffectivePipelineState {
    val pipeline = release.promotionPipeline
    if (pipeline == null || !pipeline.enabled || pipeline.steps.isEmpty()) {
      return EffectivePipelineState(
        isPipelineActive = false,
        isWaitingForFirstStep = false,
        effectiveChannel = release.channel,
        effectiveSlab = release.rolloutSlab,
        currentStepIndex = -1,
        currentStep = null,
        nextStep = null,
        resolvedSteps = emptyList(),
        summary = "${release.channel.label} • ${release.rolloutSlab.formattedWindow()}",
        countdownLabel = null,
      )
    }

    val anchorMillis =
      OtaResolver.parseIsoMillis(pipeline.startAtIso)
        ?: OtaResolver.parseIsoMillis(release.publishAt)

    val orderedSteps = pipeline.steps
    val timedSteps =
      orderedSteps.mapIndexed { idx, step ->
        val explicitMs = OtaResolver.parseIsoMillis(step.activateAtIso)
        val computedMs =
          explicitMs
            ?: anchorMillis?.plus(step.offsetHours.coerceAtLeast(0).toLong() * MS_PER_HOUR)
        val iso =
          step.activateAtIso.trim().ifBlank {
            computedMs?.let { formatUtcIso(it) }.orEmpty()
          }
        Triple(idx, step, computedMs to iso)
      }

    val isHealthBlocked = release.halted || release.status == ReleaseStatus.HALTED || release.status == ReleaseStatus.PAUSED

    val activeIndex =
      if (pipeline.autoAdvanceByTime && !isHealthBlocked && anchorMillis != null) {
        timedSteps.lastOrNull { (_, _, timePair) ->
          val ms = timePair.first
          ms != null && evaluationTimeMillis >= ms
        }?.first ?: -1
      } else {
        // Fallback to manual matching against the release's current channel & slab
        val matchIdx =
          orderedSteps.indexOfLast {
            it.channel == release.channel &&
              it.slab.startPercent == release.rolloutSlab.startPercent &&
              it.slab.endPercent == release.rolloutSlab.endPercent
          }
        if (matchIdx >= 0) matchIdx else 0
      }

    val waitingForFirst = activeIndex < 0 && pipeline.autoAdvanceByTime && anchorMillis != null

    val resolved =
      timedSteps.map { (idx, step, timePair) ->
        ResolvedPipelineStep(
          step = step,
          index = idx,
          activatesAtMillis = timePair.first,
          activatesAtIso = timePair.second,
          isCompleted = activeIndex >= 0 && idx < activeIndex,
          isActive = idx == activeIndex,
        )
      }

    val currentResolved = if (activeIndex in resolved.indices) resolved[activeIndex] else null
    val nextResolved =
      when {
        waitingForFirst -> resolved.firstOrNull()
        activeIndex >= 0 && activeIndex + 1 < resolved.size -> resolved[activeIndex + 1]
        else -> null
      }

    val effectiveChannel = currentResolved?.step?.channel ?: release.channel
    val effectiveSlab = currentResolved?.step?.slab ?: release.rolloutSlab
    val countdown =
      nextResolved?.activatesAtMillis?.let { targetMs ->
        formatCountdown(targetMs - evaluationTimeMillis)
      }

    val summary =
      when {
        isHealthBlocked -> "Paused by safety hold (${currentResolved?.step?.displayLabel() ?: release.channel.label})"
        waitingForFirst && nextResolved != null ->
          "Scheduled: starts at ${nextResolved.step.displayLabel()}${countdown?.let { " in $it" } ?: ""}"
        currentResolved != null && nextResolved != null ->
          "Live: ${currentResolved.step.displayLabel()} → Next: ${nextResolved.step.displayLabel()}${countdown?.let { " in $it" } ?: ""}"
        currentResolved != null ->
          "Completed: ${currentResolved.step.displayLabel()} (Final stage)"
        else -> "${effectiveChannel.label} • ${effectiveSlab.formattedWindow()}"
      }

    return EffectivePipelineState(
      isPipelineActive = true,
      isWaitingForFirstStep = waitingForFirst,
      effectiveChannel = effectiveChannel,
      effectiveSlab = effectiveSlab,
      currentStepIndex = activeIndex,
      currentStep = currentResolved,
      nextStep = nextResolved,
      resolvedSteps = resolved,
      summary = summary,
      countdownLabel = countdown,
    )
  }

  /**
   * Immediately promotes a release to the next step in its pipeline (or next rollout
   * slab if no pipeline is configured), updating the channel, batch slab, and step
   * timestamp cleanly on the SAME release entry.
   */
  fun advanceToNextStep(
    release: OtaRelease,
    nowMillis: Long = System.currentTimeMillis(),
  ): OtaRelease {
    val pipeline = release.promotionPipeline
    if (pipeline == null || !pipeline.enabled || pipeline.steps.isEmpty()) {
      return release.copy(
        rolloutSlab = release.rolloutSlab.nextPromotedSlab(),
        status = ReleaseStatus.ACTIVE,
        halted = false,
        haltReason = "",
      )
    }

    val state = resolveEffectiveState(release, nowMillis)
    val next = state.nextStep ?: return release.copy(status = ReleaseStatus.ACTIVE, halted = false, haltReason = "")
    val nextIso = formatUtcIso(nowMillis)
    val updatedSteps =
      pipeline.steps.mapIndexed { idx, step ->
        when {
          idx < next.index ->
            if (step.activateAtIso.isBlank()) {
              step.copy(activateAtIso = formatUtcIso(nowMillis - (next.index - idx) * MS_PER_HOUR))
            } else {
              step
            }
          idx == next.index -> step.copy(activateAtIso = nextIso)
          else -> {
            // Re-anchor remaining steps relative to now while keeping spacing
            val prevOffset = next.step.offsetHours
            val deltaHours = (step.offsetHours - prevOffset).coerceAtLeast(1)
            step.copy(activateAtIso = formatUtcIso(nowMillis + deltaHours * MS_PER_HOUR))
          }
        }
      }

    val newStartIso =
      pipeline.startAtIso.ifBlank {
        updatedSteps.firstOrNull()?.activateAtIso.orEmpty().ifBlank { nextIso }
      }

    return release.copy(
      channel = next.step.channel,
      rolloutSlab = next.step.slab,
      status = ReleaseStatus.ACTIVE,
      halted = false,
      haltReason = "",
      promotionPipeline =
        pipeline.copy(
          startAtIso = newStartIso,
          steps = updatedSteps,
        ),
    )
  }

  /**
   * Computes a 0–100% automated release readiness score before promoting across
   * Beta -> Early Access -> Stable.
   */
  fun evaluateReadinessScore(
    release: OtaRelease,
    allReleases: List<OtaRelease> = emptyList(),
  ): ReleaseReadinessReport {
    val checks = mutableListOf<ReadinessCheckItem>()

    val urlOk = Formatters.isValidHttpsUrl(release.url.trim())
    checks +=
      ReadinessCheckItem(
        label = "HTTPS Download URL",
        points = if (urlOk) 20 else 0,
        maxPoints = 20,
        passed = urlOk,
        detail = if (urlOk) "Valid HTTPS artifact endpoint" else "Missing or non-HTTPS download URL",
      )

    val shaOk =
      Formatters.isValidSha256(release.sha256.trim()) &&
        !Formatters.isEmptyFileSha256(release.sha256.trim())
    checks +=
      ReadinessCheckItem(
        label = "SHA-256 Digest",
        points = if (shaOk) 20 else 0,
        maxPoints = 20,
        passed = shaOk,
        detail = if (shaOk) "Verified 64-char SHA-256" else "Missing, invalid, or empty-file SHA-256",
      )

    val sizeOk = release.sizeBytes > 0L
    checks +=
      ReadinessCheckItem(
        label = "Package Size",
        points = if (sizeOk) 10 else 0,
        maxPoints = 10,
        passed = sizeOk,
        detail = if (sizeOk) Formatters.formatBytes(release.sizeBytes) else "Size must be greater than 0 bytes",
      )

    val hasFullFallback =
      release.packageType == PackageType.FULL ||
        allReleases.any {
          it.device.equals(release.device, ignoreCase = true) &&
            it.region.equals(release.region, ignoreCase = true) &&
            it.toIncremental.equals(release.toIncremental, ignoreCase = true) &&
            it.packageType == PackageType.FULL &&
            it.fromIncremental.trim() == "*" &&
            !it.halted
        }
    checks +=
      ReadinessCheckItem(
        label = "Full ROM (*) Fallback",
        points = if (hasFullFallback) 15 else 0,
        maxPoints = 15,
        passed = hasFullFallback,
        detail =
          if (hasFullFallback) "Full recovery package available"
          else "No Full ROM (*) fallback staged for build ${release.toIncremental}",
      )

    val notHalted = !release.halted && release.status != ReleaseStatus.HALTED && release.status != ReleaseStatus.ROLLED_BACK
    checks +=
      ReadinessCheckItem(
        label = "Safety Hold Clear",
        points = if (notHalted) 15 else 0,
        maxPoints = 15,
        passed = notHalted,
        detail = if (notHalted) "No active halt or rollback" else release.haltReason.ifBlank { "Status is ${release.status.label}" },
      )

    val hasChangelog =
      release.changelog.isNotBlank() || release.changelogSections.hasStructuredEntries()
    checks +=
      ReadinessCheckItem(
        label = "Release Notes",
        points = if (hasChangelog) 10 else 0,
        maxPoints = 10,
        passed = hasChangelog,
        detail = if (hasChangelog) "Changelog provided for users" else "Add changelog notes before widening rollout",
      )

    val pipeline = release.promotionPipeline
    val stagedSafely =
      (pipeline != null && pipeline.enabled && pipeline.steps.isNotEmpty()) ||
        release.rolloutSlab.endPercent < 100 ||
        release.channel != ReleaseChannel.STABLE
    checks +=
      ReadinessCheckItem(
        label = "Rollout Guardrails",
        points = if (stagedSafely) 10 else 5,
        maxPoints = 10,
        passed = stagedSafely,
        detail =
          when {
            pipeline != null && pipeline.enabled && pipeline.steps.isNotEmpty() ->
              "Auto-pipeline configured (${pipeline.steps.size} steps)"
            release.rolloutSlab.endPercent < 100 ->
              "Staged rollout (${release.rolloutSlab.formattedWindow()})"
            release.channel != ReleaseChannel.STABLE ->
              "Pre-release track (${release.channel.label})"
            else -> "Direct 100% Stable release (higher blast radius)"
          },
      )

    val total = checks.sumOf { it.points }.coerceIn(0, 100)
    val hardBlocked = !urlOk || !shaOk || !sizeOk || !notHalted
    val grade =
      when {
        hardBlocked || total < 55 -> ReadinessGrade.BLOCKED
        total < 85 -> ReadinessGrade.CAUTION
        else -> ReadinessGrade.READY
      }
    val firstIssue = checks.firstOrNull { !it.passed }
    val summary =
      when (grade) {
        ReadinessGrade.READY -> "Ready for automated promotion ($total/100)."
        ReadinessGrade.CAUTION -> "Proceed with care ($total/100): ${firstIssue?.detail ?: "review notes"}."
        ReadinessGrade.BLOCKED -> "Blocked ($total/100): ${firstIssue?.detail ?: "fix artifact checks"}."
      }
    return ReleaseReadinessReport(score = total, grade = grade, summary = summary, checks = checks)
  }

  fun formatUtcIso(millis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date(millis))
  }

  fun formatOffsetLabel(hours: Int): String =
    when {
      hours <= 0 -> "Start (0h)"
      hours % 24 == 0 -> "+${hours / 24}d"
      hours > 24 -> "+${hours / 24}d ${hours % 24}h"
      else -> "+${hours}h"
    }

  private fun formatCountdown(remainingMs: Long): String {
    if (remainingMs <= 0L) return "now"
    val totalMinutes = (remainingMs / 60_000L).coerceAtLeast(1L)
    val days = totalMinutes / (60L * 24L)
    val hours = (totalMinutes % (60L * 24L)) / 60L
    val mins = totalMinutes % 60L
    return when {
      days > 0L && hours > 0L -> "${days}d ${hours}h"
      days > 0L -> "${days}d"
      hours > 0L -> "${hours}h ${mins}m"
      else -> "${mins}m"
    }
  }
}
