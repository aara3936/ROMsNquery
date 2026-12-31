package com.example.domain

import com.example.data.model.BootloaderRequirement
import com.example.data.model.DeviceQueryContext
import com.example.data.model.NetworkPolicy
import com.example.data.model.OtaRelease
import com.example.data.model.PackageType
import com.example.data.model.ReleaseChannel
import com.example.data.model.ScheduleMode
import com.example.util.Formatters

data class EligibilityCheck(
  val label: String,
  val passed: Boolean,
  val detail: String,
)

data class OtaEligibilityReport(
  val eligible: Boolean,
  val verdict: String,
  val summary: String,
  val checks: List<EligibilityCheck>,
)

/**
 * Lightweight, side-effect-free evaluator explaining why a specific device
 * gets or skips a given OTA release.
 */
object OtaEligibilityEvaluator {

  fun evaluate(
    release: OtaRelease,
    device: String,
    region: String,
    currentIncremental: String,
    clientBucket: Int,
    channelFilter: ReleaseChannel? = null,
    deviceContext: DeviceQueryContext = DeviceQueryContext(),
    evaluationTimeMillis: Long = System.currentTimeMillis(),
    deviceAliases: Set<String> = emptySet(),
  ): OtaEligibilityReport {
    val cleanDevice = device.trim().lowercase()
    val cleanRegion = region.trim().lowercase()
    val cleanCurrent = currentIncremental.trim()
    val normalizedAliases = (deviceAliases + cleanDevice).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

    val checks = mutableListOf<EligibilityCheck>()

    val deviceOk =
      cleanDevice.isNotEmpty() &&
        (release.device.trim().lowercase() in normalizedAliases || release.device.isBlank())
    checks += EligibilityCheck(
      label = "Device",
      passed = deviceOk,
      detail =
        if (deviceOk) "Matches '${release.device.ifBlank { cleanDevice }}'"
        else "Release targets '${release.device}', device is '$cleanDevice'",
    )

    val regionOk =
      cleanRegion.isNotEmpty() && release.region.trim().equals(cleanRegion, ignoreCase = true)
    checks += EligibilityCheck(
      label = "Region",
      passed = regionOk,
      detail =
        if (regionOk) "Matches '${release.region.uppercase()}'"
        else "Release targets '${release.region.uppercase()}', device is '${cleanRegion.uppercase()}'",
    )

    val pipelineState = PromotionPipelineEngine.resolveEffectiveState(release, evaluationTimeMillis)
    val effectiveChannel = pipelineState.effectiveChannel
    val effectiveSlab = pipelineState.effectiveSlab

    val channelOk =
      channelFilter == null ||
        PromotionPipelineEngine.isChannelCompatible(
          releaseChannel = effectiveChannel,
          deviceChannel = channelFilter,
          pipelineEnabled = pipelineState.isPipelineActive,
        )
    checks += EligibilityCheck(
      label = "Channel",
      passed = channelOk,
      detail =
        when {
          channelOk && pipelineState.isPipelineActive ->
            "Auto-Pipeline at '${effectiveChannel.label}' (${pipelineState.summary})"
          channelOk -> "Track '${effectiveChannel.label}' accepted"
          pipelineState.isPipelineActive ->
            "Auto-Pipeline at '${effectiveChannel.label}', device requires '${channelFilter?.label}'"
          else -> "Release is '${release.channel.label}', device is on '${channelFilter?.label}'"
        },
    )

    val publishedOk = release.status.isPublished && !release.halted
    checks += EligibilityCheck(
      label = "Status",
      passed = publishedOk,
      detail =
        when {
          release.halted -> "Halted: ${release.haltReason.ifBlank { "stopped by admin" }}"
          !release.status.isPublished -> "Status is '${release.status.wireValue}' (must be published/active)"
          else -> "Published & active"
        },
    )

    val urlOk = Formatters.isValidHttpsUrl(release.url.trim())
    val shaOk = Formatters.isValidSha256(release.sha256.trim()) && !Formatters.isEmptyFileSha256(release.sha256.trim())
    val sizeOk = release.sizeBytes > 0L
    val artifactOk = urlOk && shaOk && sizeOk
    checks += EligibilityCheck(
      label = "Package",
      passed = artifactOk,
      detail =
        when {
          !urlOk -> "Download URL missing or not HTTPS"
          !sizeOk -> "Package size must be > 0 bytes"
          !shaOk -> "SHA-256 missing, invalid, or empty-file placeholder"
          else -> "HTTPS URL, size, and SHA-256 valid"
        },
    )

    val isFullWildcard = release.packageType == PackageType.FULL && release.fromIncremental.trim() == "*"
    val alreadyOnTarget =
      cleanCurrent.isNotEmpty() && release.toIncremental.trim().equals(cleanCurrent, ignoreCase = true)
    val baseOk =
      !alreadyOnTarget &&
        (isFullWildcard ||
          release.fromIncremental.trim().equals(cleanCurrent, ignoreCase = true) ||
          (release.packageType == PackageType.FULL && cleanCurrent.isEmpty()))
    checks += EligibilityCheck(
      label = "Build Path",
      passed = baseOk,
      detail =
        when {
          alreadyOnTarget -> "Device is already on ${release.toIncremental}"
          isFullWildcard -> "Full ROM (*) applies to any base build -> ${release.toIncremental}"
          baseOk -> "Matches ${release.fromIncremental} -> ${release.toIncremental}"
          else -> "Requires base '${release.fromIncremental}', device is on '${cleanCurrent.ifBlank { "unset" }}'"
        },
    )

    val safeBucket = clientBucket.coerceIn(0, 99)
    val batchOk = effectiveSlab.containsBucket(safeBucket)
    checks += EligibilityCheck(
      label = "Batch Rollout",
      passed = batchOk,
      detail =
        if (batchOk) "Bucket $safeBucket% is inside batch ${effectiveSlab.formattedWindow()}"
        else "Bucket $safeBucket% is outside batch ${effectiveSlab.formattedWindow()}",
    )

    val publishMillis =
      if (release.scheduleMode == ScheduleMode.SCHEDULED) OtaResolver.parseIsoMillis(release.publishAt)
      else null
    val expiresMillis = OtaResolver.parseIsoMillis(release.expiresAt)
    val notYetLive =
      pipelineState.isWaitingForFirstStep ||
        (publishMillis != null && evaluationTimeMillis < publishMillis)
    val expired = expiresMillis != null && evaluationTimeMillis >= expiresMillis
    val scheduleOk = !notYetLive && !expired
    checks += EligibilityCheck(
      label = "Schedule",
      passed = scheduleOk,
      detail =
        when {
          pipelineState.isWaitingForFirstStep ->
            "Auto-Pipeline starts at ${pipelineState.nextStep?.activatesAtIso ?: release.publishAt}"
          notYetLive -> "Scheduled to open at ${release.publishAt}"
          expired -> "Expired at ${release.expiresAt}"
          pipelineState.isPipelineActive -> pipelineState.summary
          else -> "Within active release window"
        },
    )

    val batteryPct = deviceContext.batteryPercent
    val batteryOk = batteryPct == null || batteryPct >= release.batteryMinPercent
    val wifiOk = release.networkPolicy != NetworkPolicy.WIFI_ONLY || deviceContext.isWifiConnected != false
    val bootloaderOk =
      when (release.bootloaderStatus) {
        BootloaderRequirement.ANY -> true
        BootloaderRequirement.LOCKED -> deviceContext.isBootloaderLocked != false
        BootloaderRequirement.UNLOCKED -> deviceContext.isBootloaderLocked != true
      }
    val carrierOk =
      release.carrierSku.isBlank() ||
        deviceContext.carrierSku.isBlank() ||
        release.carrierSku.equals(deviceContext.carrierSku, ignoreCase = true)
    val deviceGateOk = batteryOk && wifiOk && bootloaderOk && carrierOk
    val gateFailDetail =
      when {
        !batteryOk -> "Battery ${batteryPct ?: 0}% < min ${release.batteryMinPercent}%"
        !wifiOk -> "Wi-Fi required for this OTA"
        !bootloaderOk -> "Bootloader must be ${release.bootloaderStatus.label.lowercase()}"
        !carrierOk -> "Requires carrier SKU '${release.carrierSku}'"
        else -> "Battery, network, bootloader, and carrier OK"
      }
    checks += EligibilityCheck(
      label = "Device Gates",
      passed = deviceGateOk,
      detail = gateFailDetail,
    )

    val failed = checks.filterNot { it.passed }
    return if (failed.isEmpty()) {
      OtaEligibilityReport(
        eligible = true,
        verdict = "ELIGIBLE",
        summary = "Device gets ${release.toIncremental} (batch ${release.rolloutSlab.formattedWindow()}).",
        checks = checks,
      )
    } else {
      val first = failed.first()
      OtaEligibilityReport(
        eligible = false,
        verdict = "SKIPPED",
        summary = "Skipped (${first.label}): ${first.detail}",
        checks = checks,
      )
    }
  }
}
